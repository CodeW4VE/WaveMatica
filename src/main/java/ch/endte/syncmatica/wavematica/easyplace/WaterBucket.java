package ch.endte.syncmatica.wavematica.easyplace;

import org.jetbrains.annotations.Nullable;
import ch.endte.syncmatica.wavematica.config.WaterBucketMode;
import ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FluidFillable;
import net.minecraft.client.MinecraftClient;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.util.InventoryUtils;
import fi.dy.masa.litematica.util.WorldUtils;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.MessageOutputType;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * Easy Place with a water bucket (Hugo's request). Litematica refuses the bucket everywhere: the
 * block under it never matches the schematic because it is missing the water. This decides it
 * instead, with the option easyPlaceWaterBucketBehaviour: the water may go only where the schematic
 * has it (a waterlogged block that is still dry, a water source), never anywhere else inside a
 * placement. Outside of every placement it stays out of the way, so a bucket clutch still works.
 * With anything else in hand, a block that only lacks its water makes Easy Place pick a water
 * bucket first (from the hotbar, the inventory or, like Litematica, a shulker box).
 */
public final class WaterBucket
{
    public enum Verdict { NOT_OURS, POUR, REFUSE }

    /** What WaveMatica makes of the block you look at, and why ({@code /wavematica why} prints it). */
    public record Decision(Verdict verdict, String reason, @Nullable BlockPos clicked, @Nullable BlockPos target,
                           @Nullable BlockState wanted, @Nullable BlockState now)
    {
        private static Decision notOurs(final String reason)
        {
            return new Decision(Verdict.NOT_OURS, reason, null, null, null, null);
        }

        /** null = Litematica decides, TRUE = the vanilla bucket pours, FALSE = refused. */
        @Nullable
        public Boolean allow()
        {
            return switch (this.verdict)
            {
                case NOT_OURS -> null;
                case POUR -> true;
                case REFUSE -> false;
            };
        }

        public String reasonText()
        {
            return StringUtils.translate("wavematica.water.reason." + this.reason, WaveMaticaConfigs.waterBucket().getDisplayName());
        }
    }

    private WaterBucket() { }

    /** The hand vanilla would use the water bucket from: the main one, or the off hand when the main one is empty. */
    @Nullable
    public static Hand bucketHand(final MinecraftClient mc)
    {
        if (mc.player == null)
        {
            return null;
        }
        if (mc.player.getMainHandStack().isOf(Items.WATER_BUCKET))
        {
            return Hand.MAIN_HAND;
        }
        if (mc.player.getMainHandStack().isEmpty() && mc.player.getOffHandStack().isOf(Items.WATER_BUCKET))
        {
            return Hand.OFF_HAND;
        }
        return null;
    }

    public static boolean holding(final MinecraftClient mc)
    {
        return bucketHand(mc) != null;
    }

    /** With a water bucket in hand. */
    public static Decision decide(final MinecraftClient mc)
    {
        if (!holding(mc))
        {
            return Decision.notOurs("no_bucket");
        }
        return judge(mc);
    }

    /** The judgement as if a water bucket were in hand, whatever is in it. */
    public static Decision judge(final MinecraftClient mc)
    {
        if (mc.player == null || mc.world == null)
        {
            return Decision.notOurs("no_world");
        }
        final World schematic = SchematicWorldHandler.getSchematicWorld();
        if (schematic == null)
        {
            return Decision.notOurs("no_schematic");
        }
        // Blocks only, fluids are looked through, like the bucket. As far as Easy Place reaches (one
        // block more than the bucket by default): there the refusal must be ours, not Litematica's.
        final HitResult hit = mc.player.raycast(WorldUtils.getValidBlockRange(mc), 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit))
        {
            return Decision.notOurs("no_block");
        }

        // Where the water lands, like BucketItem: into the clicked block if it takes water, else next to it.
        final BlockPos clicked = blockHit.getBlockPos();
        final BlockPos target = takesWater(mc.world, clicked) ? clicked : clicked.offset(blockHit.getSide());
        final BlockState wanted = schematic.getBlockState(target);
        final BlockState now = mc.world.getBlockState(target);

        // Clicking a block of the build counts even when the water would land just outside of its box
        // (on top of an already wet slab of the top layer): that one must be refused too.
        if (!WorldUtils.isPositionWithinRangeOfSchematicRegions(target, 0) && !WorldUtils.isPositionWithinRangeOfSchematicRegions(clicked, 0))
        {
            return new Decision(Verdict.NOT_OURS, "outside", clicked, target, wanted, now);
        }
        final double reach = mc.player.getBlockInteractionRange();
        if (mc.player.getEyePos().squaredDistanceTo(hit.getPos()) > reach * reach)
        {
            return new Decision(Verdict.REFUSE, "too_far", clicked, target, wanted, now);
        }

        final WaterBucketMode mode = WaveMaticaConfigs.waterBucket();
        final boolean wantsWaterlogged = isWaterlogged(wanted);
        final boolean wantsSource = wanted.isOf(Blocks.WATER) && wanted.getFluidState().isStill();

        // The hidden layer only matters where the water would really go: clicking a wet block or one
        // that takes no water sends it to the neighbour, usually outside of the shown layers, and
        // then the real reason is "already wet" or "no water here" (Hugo got "hidden" for those).
        final boolean wouldPour = wantsWaterlogged && now.getBlock() == wanted.getBlock() && takesWater(mc.world, target)
                || wantsSource && !takesWater(mc.world, target) && (now.isAir() || now.canBucketPlace(Fluids.WATER)) && !isWaterSource(now.getFluidState());
        if (wouldPour && !DataManager.getRenderLayerRange().isPositionWithinRange(target))
        {
            return new Decision(Verdict.REFUSE, "hidden_layer", clicked, target, wanted, now);
        }
        if (wantsWaterlogged && now.getBlock() == wanted.getBlock() && takesWater(mc.world, target))
        {
            return new Decision(mode.waterlogged() ? Verdict.POUR : Verdict.REFUSE,
                    mode.waterlogged() ? "waterlog" : "mode_no_waterlogged", clicked, target, wanted, now);
        }
        if (wantsSource && !takesWater(mc.world, target) && (now.isAir() || now.canBucketPlace(Fluids.WATER)) && !isWaterSource(now.getFluidState()))
        {
            return new Decision(mode.sources() ? Verdict.POUR : Verdict.REFUSE,
                    mode.sources() ? "source" : "mode_no_sources", clicked, target, wanted, now);
        }

        final String why;
        // clicking a block that is already wet sends the water on top of it: say what the player sees
        if (wantsWaterlogged && isWaterlogged(now) || wantsSource && isWaterSource(now.getFluidState())
                || !target.equals(clicked) && isWaterlogged(mc.world.getBlockState(clicked)))
        {
            why = "already_wet";
        }
        else if (wantsWaterlogged && now.getBlock() != wanted.getBlock())
        {
            why = "not_built";
        }
        else
        {
            why = "no_water_here";
        }
        return new Decision(Verdict.REFUSE, why, clicked, target, wanted, now);
    }

    /**
     * Easy Place with something else in hand, on a block that only lacks its water: a water bucket
     * into the hand (Litematica's own pick: hotbar, inventory, or the shulker box that holds one).
     *
     * @return true when the main hand holds a water bucket now
     */
    public static boolean pickBucket(final MinecraftClient mc, final Decision decision)
    {
        final World schematic = SchematicWorldHandler.getSchematicWorld();
        if (mc.player == null || schematic == null || decision.target() == null)
        {
            return false;
        }
        InventoryUtils.schematicWorldPickBlock(new ItemStack(Items.WATER_BUCKET), decision.target(), schematic, mc);
        return mc.player.getMainHandStack().isOf(Items.WATER_BUCKET);
    }

    /** The refusal, where Litematica puts its own (placementRestrictionWarn): message, action bar or nothing. */
    public static void warn(final String text)
    {
        final MessageOutputType type = (MessageOutputType) Configs.Generic.PLACEMENT_RESTRICTION_WARN.getOptionListValue();
        if (type == MessageOutputType.MESSAGE)
        {
            InfoUtils.showGuiOrInGameMessage(Message.MessageType.WARNING, "wavematica.message.water_bucket_fail", text);
        }
        else if (type == MessageOutputType.ACTIONBAR)
        {
            InfoUtils.printActionbarMessage("wavematica.message.water_bucket_fail", text);
        }
    }

    public static void warn(final Decision decision)
    {
        warn(decision.reasonText());
    }

    private static boolean isWaterlogged(final BlockState state)
    {
        return state.contains(Properties.WATERLOGGED) && state.get(Properties.WATERLOGGED);
    }

    /**
     * A dry block the bucket fills instead of placing water next to it: a slab, stairs, a fence...
     * Waterloggable#canFillWithFluid only looks at the fluid, not at WATERLOGGED, so an already wet
     * slab says yes too: checked here (Hugo: no bucket on a block that already has water).
     */
    private static boolean takesWater(final World world, final BlockPos pos)
    {
        final BlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof FluidFillable fillable
                && fillable.canFillWithFluid(null, world, pos, state, Fluids.WATER)
                && !isWaterlogged(state);
    }

    private static boolean isWaterSource(final FluidState fluid)
    {
        return fluid.isOf(Fluids.WATER) && fluid.isStill();
    }
}
