package ch.endte.syncmatica.wavematica.items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.annotation.Nullable;
import ch.endte.syncmatica.Syncmatica;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.data.EntitiesDataStorage;
import fi.dy.masa.litematica.network.ServuxLitematicaHandler;
import fi.dy.masa.litematica.network.ServuxLitematicaPacket;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.verifier.SchematicVerifier;
import fi.dy.masa.litematica.schematic.verifier.SchematicVerifier.MismatchRenderPos;
import fi.dy.masa.litematica.schematic.verifier.SchematicVerifier.MismatchType;
import fi.dy.masa.litematica.util.BlockInfoListType;
import fi.dy.masa.litematica.util.WorldUtils;
import fi.dy.masa.litematica.world.WorldSchematic;
import fi.dy.masa.malilib.util.IntBoundingBox;
import fi.dy.masa.malilib.util.LayerRange;

/**
 * The "Items" half of Litematica's Schematic Verifier: checks that every container the schematic has items in
 * holds the same items in the world. It runs along with the block verifier (same start, same reset).
 * <p>
 * Slot by slot: a different amount is red, the right amount of another item is yellow. Containers that are empty
 * in the schematic are not looked at. The client does not know what is inside a container, so it asks Servux for
 * each one; a container nobody answered for is "not checked", never "empty".
 */
public final class ItemVerifier
{
    /** Ordered from worst to best: the status of a container is the lowest of its slots. */
    public enum Status
    {
        WRONG_AMOUNT,
        WRONG_ITEM,
        NO_ANSWER,
        NOT_BUILT,
        WAITING,
        OK
    }

    /** Where the contents come from, or why they can not be read. */
    public enum Source
    {
        LOCAL,
        SERVUX,
        SYNC_OFF,
        NO_SERVUX;

        public boolean isReady()
        {
            return this == LOCAL || this == SERVUX;
        }
    }

    public record SlotDiff(int slot, ItemStack expected, ItemStack found, Status status) { }

    public static final class Entry
    {
        public final BlockPos pos;
        public final BlockState state;
        private final List<ItemStack> expected;
        private Status status = Status.WAITING;
        private List<SlotDiff> diffs = List.of();
        private boolean queued;
        private long sentAt; // 0 = nothing on its way
        private int tries;

        private Entry(final BlockPos pos, final BlockState state, final List<ItemStack> expected)
        {
            this.pos = pos;
            this.state = state;
            this.expected = expected;
        }

        public Status status() { return this.status; }

        public List<SlotDiff> diffs() { return this.diffs; }
    }

    // The verifier task runs every 10 ticks, so this is at most 80 containers per second
    private static final int REQUESTS_PER_RUN = 40;
    private static final long ANSWER_TIMEOUT_MS = 5000;
    private static final int MAX_TRIES = 2;
    private static final long REFRESH_MS = 1000;
    private static final double REFRESH_RANGE_SQ = 8 * 8;

    private static final Map<SchematicVerifier, ItemVerifier> ACTIVE = new IdentityHashMap<>();
    private static boolean showInWorld = true;

    private final ClientWorld world;
    private final WorldSchematic schematicWorld;
    private final SchematicPlacement placement;
    private final Set<ChunkPos> chunksLeft;
    private final Map<BlockPos, Entry> entries = new LinkedHashMap<>();
    private final ArrayDeque<Entry> queue = new ArrayDeque<>();
    private final Set<BlockPos> selected = new HashSet<>();
    private final int[] counts = new int[Status.values().length];
    private List<MismatchRenderPos> markers = List.of();
    private List<BlockPos> markerPositions = List.of();
    private long lastRefresh;
    private int revision;

    private ItemVerifier(final ClientWorld world, final WorldSchematic schematicWorld, final SchematicPlacement placement)
    {
        this.world = world;
        this.schematicWorld = schematicWorld;
        this.placement = placement;
        this.chunksLeft = new HashSet<>(placement.getTouchedChunks());
    }

    // ---------------------------------------------------------------- life cycle (called from the mixins)

    @Nullable
    public static ItemVerifier get(final SchematicVerifier verifier)
    {
        return ACTIVE.get(verifier);
    }

    public static void start(final SchematicVerifier verifier, final ClientWorld world, final WorldSchematic schematicWorld, final SchematicPlacement placement)
    {
        ACTIVE.put(verifier, new ItemVerifier(world, schematicWorld, placement));
    }

    public static void stop(final SchematicVerifier verifier)
    {
        ACTIVE.remove(verifier);
    }

    public static void stopAll()
    {
        ACTIVE.clear();
    }

    /** Contents of a block entity, as the server sent them. An empty tag means there is no block entity there. */
    public static void onBlockEntityData(final BlockPos pos, @Nullable final NbtCompound nbt)
    {
        if (nbt != null)
        {
            for (final ItemVerifier verifier : ACTIVE.values())
            {
                verifier.receive(pos, nbt);
            }
        }
    }

    public static Source source()
    {
        if (DataManager.getInstance().hasIntegratedServer())
        {
            return Source.LOCAL;
        }
        if (!Configs.Generic.ENTITY_DATA_SYNC.getBooleanValue())
        {
            return Source.SYNC_OFF;
        }
        return EntitiesDataStorage.getInstance().hasServuxServer() ? Source.SERVUX : Source.NO_SERVUX;
    }

    /** With this Litematica option on, the schematic itself is loaded without items: there is nothing to compare. */
    public static boolean schematicLoadsWithoutItems()
    {
        return Configs.Generic.PASTE_IGNORE_INVENTORY.getBooleanValue();
    }

    /** Runs with the verifier task, every 10 ticks. */
    public void tick()
    {
        final MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world != this.world || mc.player == null)
        {
            return;
        }

        this.scanChunks();

        final long now = System.currentTimeMillis();
        this.expireRequests(now);

        if (now - this.lastRefresh >= REFRESH_MS)
        {
            this.lastRefresh = now;
            this.refresh(mc);
        }
        if (source().isReady())
        {
            this.sendRequests(mc, now);
        }

        this.updateMarkers(mc);
    }

    // ---------------------------------------------------------------- what the schematic asks for

    private void scanChunks()
    {
        final Iterator<ChunkPos> iter = this.chunksLeft.iterator();

        while (iter.hasNext())
        {
            final ChunkPos chunk = iter.next();

            if (WorldUtils.isClientChunkLoaded(this.world, chunk.x, chunk.z) &&
                this.schematicWorld.getChunkProvider().isChunkLoaded(chunk.x, chunk.z))
            {
                this.scanChunk(chunk);
                iter.remove();
                this.revision++;
            }
        }
    }

    private void scanChunk(final ChunkPos chunk)
    {
        final Collection<IntBoundingBox> boxes = this.placement.getBoxesWithinChunk(chunk.x, chunk.z).values();
        final boolean ranged = this.placement.getSchematicVerifierType() == BlockInfoListType.RENDER_LAYERS;

        for (final BlockPos blockPos : new ArrayList<>(this.schematicWorld.getChunk(chunk.x, chunk.z).getBlockEntityPositions()))
        {
            final BlockPos pos = blockPos.toImmutable();

            if (boxes.stream().noneMatch(box -> box.containsPos(pos)) || (ranged && !isInRenderLayers(pos)))
            {
                continue;
            }
            if (this.schematicWorld.getBlockEntity(pos) instanceof Inventory inv)
            {
                final List<ItemStack> expected = copyItems(inv);

                if (expected.stream().anyMatch(stack -> !stack.isEmpty()))
                {
                    final Entry entry = new Entry(pos, this.schematicWorld.getBlockState(pos), expected);

                    if (this.entries.putIfAbsent(pos, entry) == null)
                    {
                        this.counts[entry.status.ordinal()]++;
                        this.enqueue(entry);
                    }
                }
            }
        }
    }

    private static boolean isInRenderLayers(final BlockPos pos)
    {
        final LayerRange range = DataManager.getRenderLayerRange();
        final Direction.Axis axis = range.getAxis();
        final int value = axis.choose(pos.getX(), pos.getY(), pos.getZ());
        return value >= range.getLayerMin() && value <= range.getLayerMax();
    }

    private static List<ItemStack> copyItems(final Inventory inv)
    {
        final List<ItemStack> list = new ArrayList<>(inv.size());

        for (int slot = 0; slot < inv.size(); slot++)
        {
            list.add(inv.getStack(slot).copy());
        }

        return list;
    }

    // ---------------------------------------------------------------- what the world has

    private void enqueue(final Entry entry)
    {
        if (!entry.queued && entry.sentAt == 0)
        {
            entry.queued = true;
            this.queue.add(entry);
        }
    }

    private void sendRequests(final MinecraftClient mc, final long now)
    {
        int sent = 0;

        for (int i = this.queue.size(); i > 0 && sent < REQUESTS_PER_RUN; i--)
        {
            final Entry entry = this.queue.poll();

            if (!WorldUtils.isClientChunkLoaded(this.world, entry.pos.getX() >> 4, entry.pos.getZ() >> 4))
            {
                this.queue.add(entry); // too far away for now
                continue;
            }

            entry.queued = false;

            if (!this.isBuilt(entry))
            {
                this.update(entry, Status.NOT_BUILT, List.of());
                continue;
            }

            entry.sentAt = now;
            request(mc, entry.pos);
            sent++;
        }
    }

    private static void request(final MinecraftClient mc, final BlockPos pos)
    {
        final IntegratedServer server = mc.getServer();

        if (server == null || !DataManager.getInstance().hasIntegratedServer())
        {
            ServuxLitematicaHandler.getInstance().encodeClientData(ServuxLitematicaPacket.BlockEntityRequest(pos));
            return;
        }

        final var dimension = mc.world.getRegistryKey();
        server.execute(() -> {
            final ServerWorld serverWorld = server.getWorld(dimension);
            final BlockEntity be = serverWorld != null ? serverWorld.getBlockEntity(pos) : null;
            final NbtCompound nbt = be != null ? be.createNbtWithIdentifyingData(serverWorld.getRegistryManager()) : new NbtCompound();
            mc.execute(() -> onBlockEntityData(pos, nbt));
        });
    }

    private void expireRequests(final long now)
    {
        for (final Entry entry : this.entries.values())
        {
            if (entry.sentAt != 0 && now - entry.sentAt > ANSWER_TIMEOUT_MS)
            {
                entry.sentAt = 0;

                if (++entry.tries < MAX_TRIES)
                {
                    this.enqueue(entry);
                }
                else
                {
                    this.update(entry, Status.NO_ANSWER, List.of());
                }
            }
        }
    }

    /** Asks again about the containers with errors next to the player, so they clear up while being fixed. */
    private void refresh(final MinecraftClient mc)
    {
        for (final Entry entry : this.entries.values())
        {
            if (entry.status == Status.NOT_BUILT)
            {
                if (WorldUtils.isClientChunkLoaded(this.world, entry.pos.getX() >> 4, entry.pos.getZ() >> 4) && this.isBuilt(entry))
                {
                    entry.tries = 0;
                    this.enqueue(entry);
                }
            }
            else if (entry.status != Status.OK && entry.status != Status.WAITING &&
                     entry.pos.getSquaredDistance(mc.player.getPos()) <= REFRESH_RANGE_SQ)
            {
                entry.tries = 0;
                this.enqueue(entry);
            }
        }
    }

    private boolean isBuilt(final Entry entry)
    {
        return this.world.getBlockState(entry.pos).isOf(entry.state.getBlock());
    }

    private void receive(final BlockPos pos, final NbtCompound nbt)
    {
        final Entry entry = this.entries.get(pos);

        if (entry == null || MinecraftClient.getInstance().world != this.world)
        {
            return;
        }

        entry.sentAt = 0;
        entry.tries = 0;

        if (nbt.isEmpty() || !this.isBuilt(entry))
        {
            this.update(entry, Status.NOT_BUILT, List.of());
            return;
        }

        final List<ItemStack> found = this.readItems(pos, nbt);

        if (found == null)
        {
            this.update(entry, Status.NO_ANSWER, List.of());
            return;
        }

        final List<SlotDiff> diffs = compare(entry.expected, found);
        this.update(entry, worst(diffs), diffs);
    }

    /** Lets the block entity itself read the tag, so furnaces, jukeboxes, pots... need no special cases. */
    @Nullable
    private List<ItemStack> readItems(final BlockPos pos, final NbtCompound nbt)
    {
        try
        {
            final BlockState state = this.world.getBlockState(pos);

            if (state.getBlock() instanceof BlockEntityProvider provider && provider.createBlockEntity(pos, state) instanceof BlockEntity be)
            {
                be.read(nbt, this.world.getRegistryManager());
                return be instanceof Inventory inv ? copyItems(inv) : null;
            }
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not read the items at {}: {}", pos.toShortString(), e.toString());
        }

        return null;
    }

    // ---------------------------------------------------------------- comparing

    static List<SlotDiff> compare(final List<ItemStack> expected, final List<ItemStack> found)
    {
        final List<SlotDiff> diffs = new ArrayList<>();

        for (int slot = 0; slot < Math.max(expected.size(), found.size()); slot++)
        {
            final ItemStack want = slot < expected.size() ? expected.get(slot) : ItemStack.EMPTY;
            final ItemStack have = slot < found.size() ? found.get(slot) : ItemStack.EMPTY;
            final Status status = compare(want, have);

            if (status != Status.OK)
            {
                diffs.add(new SlotDiff(slot, want, have, status));
            }
        }

        return diffs;
    }

    static Status compare(final ItemStack want, final ItemStack have)
    {
        if (want.getCount() != have.getCount())
        {
            return Status.WRONG_AMOUNT;
        }
        if (want.isEmpty())
        {
            return Status.OK;
        }
        // Names do not count: everybody renames filter items their own way
        if (!want.isOf(have.getItem()) ||
            !Objects.equals(want.get(DataComponentTypes.POTION_CONTENTS), have.get(DataComponentTypes.POTION_CONTENTS)))
        {
            return Status.WRONG_ITEM;
        }
        // Shulker boxes: what is inside counts too
        return worst(compare(contents(want), contents(have)));
    }

    private static List<ItemStack> contents(final ItemStack stack)
    {
        return stack.getOrDefault(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT).stream().toList();
    }

    private static Status worst(final List<SlotDiff> diffs)
    {
        return diffs.stream().map(SlotDiff::status).min(Comparator.naturalOrder()).orElse(Status.OK);
    }

    private void update(final Entry entry, final Status status, final List<SlotDiff> diffs)
    {
        this.counts[entry.status.ordinal()]--;
        this.counts[status.ordinal()]++;
        entry.status = status;
        entry.diffs = diffs;
        this.revision++;
    }

    // ---------------------------------------------------------------- for the screen

    /** Goes up every time there is something new to show. */
    public int revision() { return this.revision; }

    public int count(final Status status) { return this.counts[status.ordinal()]; }

    public int total() { return this.entries.size(); }

    public int chunksLeft() { return this.chunksLeft.size(); }

    public Collection<Entry> entries() { return this.entries.values(); }

    public void recheck()
    {
        for (final Entry entry : this.entries.values())
        {
            entry.tries = 0;
            this.enqueue(entry);
        }
    }

    public boolean isSelected(final Entry entry) { return this.selected.contains(entry.pos); }

    public void toggleSelected(final Entry entry)
    {
        if (!this.selected.remove(entry.pos))
        {
            this.selected.add(entry.pos);
        }
        this.updateMarkers(MinecraftClient.getInstance());
    }

    // ---------------------------------------------------------------- boxes in the world

    public static boolean isShownInWorld() { return showInWorld; }

    public static void toggleShownInWorld()
    {
        showInWorld = !showInWorld;
        ACTIVE.values().forEach(verifier -> verifier.updateMarkers(MinecraftClient.getInstance()));
    }

    /** All the errors, or only the containers picked in the list. Drawn by Litematica with its own colors. */
    private void updateMarkers(final MinecraftClient mc)
    {
        if (!showInWorld || mc.player == null)
        {
            this.markers = List.of();
            this.markerPositions = List.of();
            return;
        }

        this.selected.removeIf(pos -> this.entries.get(pos).status == Status.OK);

        this.markers = this.entries.values().stream()
                .filter(entry -> this.selected.isEmpty()
                        ? entry.status == Status.WRONG_AMOUNT || entry.status == Status.WRONG_ITEM
                        : this.selected.contains(entry.pos))
                .sorted(Comparator.comparingDouble(entry -> entry.pos.getSquaredDistance(mc.player.getPos())))
                .limit(Configs.InfoOverlays.VERIFIER_ERROR_HILIGHT_MAX_POSITIONS.getIntegerValue())
                .map(entry -> new MismatchRenderPos(markerType(entry.status), entry.pos))
                .toList();
        this.markerPositions = this.markers.stream().map(marker -> marker.pos).toList();
    }

    private static MismatchType markerType(final Status status)
    {
        return switch (status)
        {
            case WRONG_AMOUNT -> MismatchType.WRONG_BLOCK; // red
            case WRONG_ITEM -> MismatchType.DIFF_BLOCK;    // yellow
            default -> MismatchType.MISSING;               // light blue
        };
    }

    public List<MismatchRenderPos> markers() { return this.markers; }

    public List<BlockPos> markerPositions() { return this.markerPositions; }
}
