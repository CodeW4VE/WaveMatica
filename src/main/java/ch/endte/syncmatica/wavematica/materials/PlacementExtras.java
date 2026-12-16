package ch.endte.syncmatica.wavematica.materials;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import ch.endte.syncmatica.wavematica.items.ItemVerifier;
import com.mojang.datafixers.util.Either;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.VehicleInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.network.ServuxLitematicaHandler;
import fi.dy.masa.litematica.network.ServuxLitematicaPacket;
import fi.dy.masa.litematica.world.WorldSchematic;
import fi.dy.masa.malilib.util.IntBoundingBox;

/**
 * The extras of a placement: counted chunk by chunk along with Litematica's own block count, against what is already
 * in the world. The client does not know what a container holds, so it asks the server (Servux); the items of one it
 * gets no answer for stay in the list as missing.
 */
public final class PlacementExtras
{
    // The count runs once per second
    private static final int REQUESTS_PER_RUN = 80;
    private static final long ANSWER_TIMEOUT_MS = 5000;

    private static final Set<PlacementExtras> ACTIVE = Collections.newSetFromMap(new WeakHashMap<>());

    private final ClientWorld world;
    private final WorldSchematic schematicWorld;

    private final Extras extras = new Extras();
    private final Map<BlockPos, Extras.Bag> containers = new HashMap<>(); // what each should have, until it is compared
    private final Extras.Bag wantCargo = new Extras.Bag();
    private final Extras.Bag haveCargo = new Extras.Bag();
    private final Extras.Bag wantEntities = new Extras.Bag();
    private final Extras.Bag haveEntities = new Extras.Bag();
    private final Set<Entity> seen = Collections.newSetFromMap(new IdentityHashMap<>()); // one can touch two chunks

    // a container block, or the id of a vehicle with a chest
    private final ArrayDeque<Either<BlockPos, Integer>> queue = new ArrayDeque<>();
    private final Set<Either<BlockPos, Integer>> waiting = new HashSet<>();
    private final Set<Integer> vehicles = new HashSet<>();
    private long lastSent;

    public PlacementExtras(final ClientWorld world, final WorldSchematic schematicWorld)
    {
        this.world = world;
        this.schematicWorld = schematicWorld;
        ACTIVE.add(this);
    }

    public void countChunk(final ChunkPos chunk, final Collection<IntBoundingBox> boxes)
    {
        if (MaterialOptions.containers())
        {
            for (final BlockPos blockPos : this.schematicWorld.getChunk(chunk.x, chunk.z).getBlockEntityPositions())
            {
                final BlockPos pos = blockPos.toImmutable();

                if (boxes.stream().anyMatch(box -> box.containsPos(pos)))
                {
                    this.countContainer(pos);
                }
            }
        }

        for (final IntBoundingBox box : boxes)
        {
            final Box area = new Box(box.minX, box.minY, box.minZ, box.maxX + 1, box.maxY + 1, box.maxZ + 1);

            for (final Entity entity : this.schematicWorld.getOtherEntities(null, area, this.seen::add))
            {
                this.wantEntities.addAll(Extras.itemsOf(entity));
                this.wantCargo.addAll(Extras.cargo(entity));
            }
            for (final Entity entity : this.world.getOtherEntities(null, area, this.seen::add))
            {
                this.haveEntities.addAll(Extras.itemsOf(entity));

                if (entity instanceof VehicleInventory)
                {
                    this.vehicles.add(entity.getId());
                }
            }
        }
    }

    private void countContainer(final BlockPos pos)
    {
        if (this.schematicWorld.getBlockEntity(pos) instanceof Inventory inv)
        {
            final Extras.Bag want = new Extras.Bag();
            want.addAll(Extras.contents(inv));

            if (!want.isEmpty())
            {
                this.containers.put(pos, want);

                if (this.world.getBlockState(pos).isOf(this.schematicWorld.getBlockState(pos).getBlock()))
                {
                    this.queue.add(Either.left(pos));
                }
            }
        }
    }

    /** Called every run after the last chunk: true once there is nothing left to ask or to wait for. */
    public boolean isDone()
    {
        if (!ItemVerifier.source().isReady())
        {
            return true;
        }
        if (MaterialOptions.containers() && !this.wantCargo.isEmpty())
        {
            this.vehicles.forEach(id -> this.queue.add(Either.right(id)));
            this.vehicles.clear();
        }

        for (int i = 0; i < REQUESTS_PER_RUN && !this.queue.isEmpty(); i++)
        {
            final Either<BlockPos, Integer> target = this.queue.poll();
            this.waiting.add(target);
            this.request(target);
            this.lastSent = System.currentTimeMillis();
        }

        return this.queue.isEmpty() && (this.waiting.isEmpty() || System.currentTimeMillis() - this.lastSent > ANSWER_TIMEOUT_MS);
    }

    private void request(final Either<BlockPos, Integer> target)
    {
        final MinecraftClient mc = MinecraftClient.getInstance();
        final IntegratedServer server = mc.getServer();

        if (server == null || !DataManager.getInstance().hasIntegratedServer())
        {
            ServuxLitematicaHandler.getInstance().encodeClientData(
                    target.map(ServuxLitematicaPacket::BlockEntityRequest, ServuxLitematicaPacket::EntityRequest));
            return;
        }

        server.execute(() -> {
            final ServerWorld serverWorld = server.getWorld(this.world.getRegistryKey());

            if (serverWorld != null)
            {
                final NbtCompound nbt = target.map(pos -> {
                    final BlockEntity be = serverWorld.getBlockEntity(pos);
                    return be != null ? be.createNbtWithIdentifyingData(serverWorld.getRegistryManager()) : new NbtCompound();
                }, id -> {
                    final Entity entity = serverWorld.getEntityById(id);
                    return entity != null ? entity.writeNbt(new NbtCompound()) : new NbtCompound();
                });
                mc.execute(() -> this.receive(target, nbt));
            }
        });
    }

    public static void onBlockEntityData(final BlockPos pos, @Nullable final NbtCompound nbt) { onData(Either.left(pos.toImmutable()), nbt); }

    public static void onEntityData(final int id, @Nullable final NbtCompound nbt) { onData(Either.right(id), nbt); }

    private static void onData(final Either<BlockPos, Integer> target, @Nullable final NbtCompound nbt)
    {
        if (nbt != null)
        {
            ACTIVE.forEach(active -> active.receive(target, nbt));
        }
    }

    private void receive(final Either<BlockPos, Integer> target, final NbtCompound nbt)
    {
        if (!this.waiting.remove(target))
        {
            return; // asked by somebody else
        }

        final Extras.Bag have = new Extras.Bag();

        target.ifLeft(pos -> {
            have.addAll(Extras.readContainer(pos, this.world.getBlockState(pos), nbt, this.world.getRegistryManager()));
            this.extras.containers(this.containers.remove(pos), have);
        }).ifRight(id -> {
            final DefaultedList<ItemStack> items = DefaultedList.ofSize(27, ItemStack.EMPTY);
            Inventories.readNbt(nbt, items, this.world.getRegistryManager());
            this.haveCargo.addAll(items);
        });
    }

    /** Call once, at the end. */
    public Extras result()
    {
        // The ones left are not built, or nobody answered for them
        this.containers.values().forEach(want -> this.extras.containers(want, new Extras.Bag()));
        this.extras.addEnabled(this.wantCargo, this.haveCargo, this.wantEntities, this.haveEntities);
        return this.extras;
    }

    public void stop() { ACTIVE.remove(this); }
}
