package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.wavematica.easyplace.EmptyBuckets;
import ch.endte.syncmatica.wavematica.easyplace.WaterBucket;
import ch.endte.syncmatica.wavematica.easyplace.WaterBucket.Decision;
import ch.endte.syncmatica.wavematica.easyplace.WaterBucket.Verdict;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.tool.ToolMode;
import fi.dy.masa.litematica.util.WorldUtils;
import fi.dy.masa.malilib.util.StringUtils;

/** WaveMatica: Easy Place, Placement Restriction and pick block with water, see {@link WaterBucket}. */
@Mixin(value = WorldUtils.class, remap = false)
public abstract class MixinWorldUtils
{
    /** The click. Returning true = Litematica keeps it, false = vanilla gets it. */
    @Inject(method = "handleEasyPlace", at = @At("HEAD"), cancellable = true)
    private static void wavematica$waterBucket(final MinecraftClient mc, final CallbackInfoReturnable<Boolean> cir)
    {
        if (!Configs.Generic.EASY_PLACE_MODE.getBooleanValue() || DataManager.getToolMode() == ToolMode.REBUILD)
        {
            return;
        }
        if (WaterBucket.holding(mc))
        {
            wavematica$act(mc, WaterBucket.decide(mc), cir);
            return;
        }
        // Something else in hand on a block that only lacks its water: a bucket into the hand, and pour.
        final Decision decision = WaterBucket.judge(mc);
        if (decision.verdict() != Verdict.POUR)
        {
            return; // Easy Place as always
        }
        if (WaterBucket.pickBucket(mc, decision))
        {
            wavematica$act(mc, decision, cir);
            return;
        }
        final boolean shulker = mc.player != null && mc.player.getMainHandStack().getItem().getTranslationKey().contains("shulker_box");
        WaterBucket.warn(StringUtils.translate(shulker ? "wavematica.water.reason.in_shulker" : "wavematica.water.reason.no_bucket_to_pick"));
        cir.setReturnValue(true);
    }

    @Inject(method = "handlePlacementRestriction", at = @At("HEAD"), cancellable = true)
    private static void wavematica$waterBucketRestriction(final MinecraftClient mc, final CallbackInfoReturnable<Boolean> cir)
    {
        if (WaterBucket.holding(mc))
        {
            wavematica$act(mc, WaterBucket.decide(mc), cir);
        }
    }

    /** Holding the use key: Litematica would pick the schematic's block and swap the bucket away. */
    @Inject(method = "easyPlaceOnUseTick", at = @At("HEAD"), cancellable = true)
    private static void wavematica$waterBucketHold(final MinecraftClient mc, final CallbackInfo ci)
    {
        if (WaterBucket.holding(mc))
        {
            ci.cancel();
        }
    }

    /** Litematica's pick block on a block that only lacks its water: the bucket, not the block that is already there. */
    @Inject(method = "doSchematicWorldPickBlock", at = @At("HEAD"), cancellable = true)
    private static void wavematica$pickBucket(final boolean closest, final MinecraftClient mc, final CallbackInfoReturnable<Boolean> cir)
    {
        final Decision decision = WaterBucket.judge(mc);
        if (decision.verdict() == Verdict.POUR)
        {
            if (!WaterBucket.holding(mc))
            {
                WaterBucket.pickBucket(mc, decision);
            }
            cir.setReturnValue(true);
        }
    }

    /**
     * Pours with the bucket itself (the item's use, like vanilla does after the block's): a
     * waterloggable trapdoor or door gets the water instead of opening. Every click is kept.
     */
    private static void wavematica$act(final MinecraftClient mc, final Decision decision, final CallbackInfoReturnable<Boolean> cir)
    {
        switch (decision.verdict())
        {
            case NOT_OURS -> { }
            case REFUSE -> {
                WaterBucket.warn(decision);
                cir.setReturnValue(true);
            }
            case POUR -> {
                final Hand hand = WaterBucket.bucketHand(mc);
                if (hand != null && mc.interactionManager != null)
                {
                    final ActionResult result = mc.interactionManager.interactItem(mc.player, hand);
                    if (result.shouldSwingHand())
                    {
                        mc.player.swingHand(hand);
                    }
                    if (result.isAccepted() && !mc.player.isCreative())
                    {
                        EmptyBuckets.afterPour();
                    }
                }
                cir.setReturnValue(true);
            }
        }
    }
}
