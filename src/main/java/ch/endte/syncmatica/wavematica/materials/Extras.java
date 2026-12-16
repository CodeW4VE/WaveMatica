package ch.endte.syncmatica.wavematica.materials;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import ch.endte.syncmatica.Syncmatica;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BundleContentsComponent;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.GlowItemFrameEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.vehicle.VehicleInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.math.BlockPos;

import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListUtils;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.util.EntityUtils;

/**
 * What Litematica's material list leaves out: the items inside the containers of a schematic, and its entities
 * (minecarts, boats, armor stands, item frames, paintings... with what they hold or wear). Mobs and dropped items
 * are not materials, so they are not counted.
 */
public final class Extras
{
    /** Per item: how many, and how many of those are still missing. Split by where they go. */
    public static final class Count
    {
        private ItemStack stack;
        private int inContainers;
        private int asEntities;
        private int missing;

        private Count(final ItemStack stack) { this.stack = stack; }

        public int inContainers() { return this.inContainers; }

        public int asEntities() { return this.asEntities; }
    }

    /** On every MaterialListEntry, through a mixin. */
    public interface Holder
    {
        Count wavematica$getExtras();

        void wavematica$setExtras(Count count);
    }

    /** Items with their amounts. Litematica tells rows apart by item alone, so different potions share one. */
    public static final class Bag
    {
        private final Map<Item, ItemStack> samples = new LinkedHashMap<>();
        private final Map<Item, Integer> counts = new LinkedHashMap<>();

        /** The stack itself, and whatever is inside it if it is a shulker box or a bundle. */
        public void add(final ItemStack stack) { this.add(stack, 1); }

        private void add(final ItemStack stack, final int times)
        {
            if (stack.isEmpty())
            {
                return;
            }

            final int count = stack.getCount() * times;
            this.counts.merge(stack.getItem(), count, Integer::sum);
            this.samples.merge(stack.getItem(), sample(stack), Extras::common);

            stack.getOrDefault(DataComponentTypes.CONTAINER, ContainerComponent.DEFAULT).streamNonEmpty().forEach(s -> this.add(s, count));
            stack.getOrDefault(DataComponentTypes.BUNDLE_CONTENTS, BundleContentsComponent.DEFAULT).stream().forEach(s -> this.add(s, count));
        }

        public void addAll(final Iterable<ItemStack> stacks) { stacks.forEach(this::add); }

        public boolean isEmpty() { return this.counts.isEmpty(); }

        /** Custom names and contents do not matter here, but which potion it is does. */
        private static ItemStack sample(final ItemStack stack)
        {
            final ItemStack sample = new ItemStack(stack.getItem());

            if (stack.contains(DataComponentTypes.POTION_CONTENTS))
            {
                sample.set(DataComponentTypes.POTION_CONTENTS, stack.get(DataComponentTypes.POTION_CONTENTS));
            }

            return sample;
        }
    }

    private final Map<Item, Count> counts = new LinkedHashMap<>();

    /** The stack two of the same item can share: the plain item, unless they are identical. */
    private static ItemStack common(final ItemStack a, final ItemStack b)
    {
        return ItemStack.areItemsAndComponentsEqual(a, b) ? a : new ItemStack(a.getItem());
    }

    /** One container at a time: what one has in excess does not make up for what another lacks. */
    public void containers(final Bag want, final Bag have) { this.add(want, have, (count, n) -> count.inContainers += n); }

    public void entities(final Bag want, final Bag have) { this.add(want, have, (count, n) -> count.asEntities += n); }

    private void add(final Bag want, final Bag have, final BiConsumer<Count, Integer> where)
    {
        want.counts.forEach((item, n) -> {
            final ItemStack sample = want.samples.get(item);
            final Count count = this.counts.computeIfAbsent(item, i -> new Count(sample));
            count.stack = common(count.stack, sample);
            where.accept(count, n);
            count.missing += Math.max(0, n - have.counts.getOrDefault(item, 0));
        });
    }

    /** Litematica's own list plus this, one row per item. */
    public List<MaterialListEntry> addTo(final List<MaterialListEntry> blocks)
    {
        final List<MaterialListEntry> list = new ArrayList<>();
        final Map<Item, Count> left = new LinkedHashMap<>(this.counts);

        for (final MaterialListEntry entry : blocks)
        {
            final Count count = left.remove(entry.getStack().getItem());
            list.add(count == null ? entry : row(entry.getStack(), count, entry.getCountTotal(), entry.getCountMissing(), entry.getCountMismatched()));
        }

        left.values().forEach(count -> list.add(row(count.stack, count, 0, 0, 0)));
        MaterialListUtils.updateAvailableCounts(list, MinecraftClient.getInstance().player);
        return list;
    }

    private static MaterialListEntry row(final ItemStack stack, final Count count, final int total, final int missing, final int mismatched)
    {
        final MaterialListEntry entry = new MaterialListEntry(stack, total + count.inContainers + count.asEntities, missing + count.missing, mismatched, 0);
        ((Holder) entry).wavematica$setExtras(count);
        return entry;
    }

    /** Leaves out whatever is switched off. */
    void addEnabled(final Bag wantContainers, final Bag haveContainers, final Bag wantEntities, final Bag haveEntities)
    {
        if (MaterialOptions.containers())
        {
            this.containers(wantContainers, haveContainers);
        }
        if (MaterialOptions.entities())
        {
            this.entities(wantEntities, haveEntities);
        }
    }

    /** For a schematic that is not placed anywhere: everything is missing, like its blocks. */
    public static Extras of(final LitematicaSchematic schematic, final Iterable<String> regions)
    {
        final MinecraftClient mc = MinecraftClient.getInstance();
        final Bag inContainers = new Bag();
        final Bag asEntities = new Bag();

        for (final String region : regions)
        {
            final LitematicaBlockStateContainer blocks = schematic.getSubRegionContainer(region);
            final Map<BlockPos, NbtCompound> blockEntities = schematic.getBlockEntityMapForRegion(region);
            final List<LitematicaSchematic.EntityInfo> entities = schematic.getEntityListForRegion(region);

            if (blocks != null && blockEntities != null)
            {
                blockEntities.forEach((pos, nbt) -> inContainers.addAll(
                        readContainer(pos, blocks.get(pos.getX(), pos.getY(), pos.getZ()), nbt, mc.world.getRegistryManager())));
            }
            if (entities != null)
            {
                for (final LitematicaSchematic.EntityInfo info : entities)
                {
                    final Entity entity = EntityUtils.createEntityAndPassengersFromNBT(info.nbt.copy(), mc.world);

                    if (entity != null)
                    {
                        entity.streamSelfAndPassengers().forEach(e -> {
                            asEntities.addAll(itemsOf(e));
                            inContainers.addAll(cargo(e));
                        });
                    }
                }
            }
        }

        final Extras extras = new Extras();
        extras.addEnabled(inContainers, new Bag(), asEntities, new Bag());
        return extras;
    }

    // ---------------------------------------------------------------- reading things

    /** Lets the block entity itself read the tag, so furnaces, jukeboxes, pots... need no special cases. */
    static List<ItemStack> readContainer(final BlockPos pos, final BlockState state, final NbtCompound nbt, final RegistryWrapper.WrapperLookup registries)
    {
        try
        {
            if (state.getBlock() instanceof BlockEntityProvider provider)
            {
                final var be = provider.createBlockEntity(pos, state);

                if (be instanceof Inventory inv)
                {
                    be.read(nbt, registries);
                    return contents(inv);
                }
            }
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not read the items at {}: {}", pos.toShortString(), e.toString());
        }

        return List.of();
    }

    static List<ItemStack> contents(final Inventory inv)
    {
        final List<ItemStack> list = new ArrayList<>(inv.size());

        for (int slot = 0; slot < inv.size(); slot++)
        {
            list.add(inv.getStack(slot));
        }

        return list;
    }

    /** What is inside a chest or hopper minecart, or a chest boat. The ones in the world look empty: the server does not say. */
    static List<ItemStack> cargo(final Entity entity)
    {
        return entity instanceof VehicleInventory vehicle ? vehicle.getInventory() : List.of();
    }

    /** The item an entity is placed with, plus what it shows or wears. Nothing for mobs, dropped items, projectiles... */
    static List<ItemStack> itemsOf(final Entity entity)
    {
        final List<ItemStack> list = new ArrayList<>();

        if (entity instanceof ItemFrameEntity frame) // its pick stack is whatever it shows
        {
            list.add(new ItemStack(entity instanceof GlowItemFrameEntity ? Items.GLOW_ITEM_FRAME : Items.ITEM_FRAME));
            list.add(frame.getHeldItemStack());
        }
        else if (entity instanceof ArmorStandEntity stand)
        {
            list.add(new ItemStack(Items.ARMOR_STAND));
            stand.getEquippedItems().forEach(list::add);
        }
        else if (!(entity instanceof LivingEntity))
        {
            final ItemStack stack = entity.getPickBlockStack();

            if (stack != null)
            {
                list.add(stack);
            }
        }

        return list;
    }
}
