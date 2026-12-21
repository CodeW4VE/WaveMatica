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
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.util.WorldUtils;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.MessageOutputType;

/**
 * Easy Place with a water bucket (Hugo's request). Litematica refuses the bucket everywhere: the
 * block under it never matches the schematic because it is missing the water. This decides it
 * instead, with the option easyPlaceWaterBucketBehaviour: the water may go only where the schematic has it
 * (a waterlogged block that is still dry, a water source), never anywhere else inside a placement.
 * Outside of every placement it stays out of the way, so a bucket clutch still works.
 */
public final class WaterBucket
{
    private WaterBucket() { }

    public static boolean holding(final MinecraftClient mc)
    {
        return mc.player != null && mc.player.getMainHandStack().isOf(Items.WATER_BUCKET);
    }

    /**
     * @return null when it is not WaveMatica's business (no water bucket, or outside of every
     *         placement): Litematica goes on as always. TRUE lets the vanilla bucket do it, FALSE stops it.
     */
    @Nullable
    public static Boolean decide(final MinecraftClient mc)
    {
        if (!holding(mc) || mc.world == null)
        {
            return null;
        }
        final World schematic = SchematicWorldHandler.getSchematicWorld();
        if (schematic == null)
        {
            return null;
        }
        // The same ray the bucket itself uses: blocks only, fluids are looked through.
        final HitResult hit = mc.player.raycast(mc.player.getBlockInteractionRange(), 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit))
        {
            return null;
        }

        // Where the water lands, like BucketItem: into the clicked block if it takes water, else next to it.
        final BlockPos clicked = blockHit.getBlockPos();
        final BlockPos target = takesWater(mc.world, clicked) ? clicked : clicked.offset(blockHit.getSide());

        // Clicking a block of the build counts even when the water would land just outside of its box
        // (on top of an already wet slab of the top layer): that one must be refused too.
        if (!WorldUtils.isPositionWithinRangeOfSchematicRegions(target, 0) && !WorldUtils.isPositionWithinRangeOfSchematicRegions(clicked, 0))
        {
            return null;
        }
        if (!DataManager.getRenderLayerRange().isPositionWithinRange(target))
        {
            return false; // a layer you are not shown: same as Litematica's placement restriction
        }

        final WaterBucketMode mode = WaveMaticaConfigs.waterBucket();
        final BlockState wanted = schematic.getBlockState(target);
        final BlockState now = mc.world.getBlockState(target);

        if (mode.waterlogged() && isWaterlogged(wanted) && now.getBlock() == wanted.getBlock() && takesWater(mc.world, target))
        {
            return true;
        }
        if (mode.sources() && wanted.isOf(Blocks.WATER) && wanted.getFluidState().isStill() && !takesWater(mc.world, target)
                && (now.isAir() || now.canBucketPlace(Fluids.WATER)) && !isWaterSource(now.getFluidState()))
        {
            return true;
        }
        return false;
    }

    public static void warn()
    {
        final String key = "wavematica.message.water_bucket_fail";
        final String mode = WaveMaticaConfigs.waterBucket().getDisplayName();
        final MessageOutputType type = (MessageOutputType) Configs.Generic.PLACEMENT_RESTRICTION_WARN.getOptionListValue();
        if (type == MessageOutputType.MESSAGE)
        {
            InfoUtils.showGuiOrInGameMessage(Message.MessageType.WARNING, key, mode);
        }
        else if (type == MessageOutputType.ACTIONBAR)
        {
            InfoUtils.printActionbarMessage(key, mode);
        }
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
