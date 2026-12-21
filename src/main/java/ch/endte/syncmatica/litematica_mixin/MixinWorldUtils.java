package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.wavematica.easyplace.WaterBucket;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.tool.ToolMode;
import fi.dy.masa.litematica.util.WorldUtils;

/** WaveMatica: Easy Place and Placement Restriction with a water bucket in hand, see {@link WaterBucket}. */
@Mixin(value = WorldUtils.class, remap = false)
public abstract class MixinWorldUtils
{
    /** The click: true = Litematica eats it, false = vanilla uses the bucket. */
    @Inject(method = "handleEasyPlace", at = @At("HEAD"), cancellable = true)
    private static void wavematica$waterBucket(final MinecraftClient mc, final CallbackInfoReturnable<Boolean> cir)
    {
        if (!Configs.Generic.EASY_PLACE_MODE.getBooleanValue() || DataManager.getToolMode() == ToolMode.REBUILD)
        {
            return;
        }
        wavematica$decide(mc, cir);
    }

    @Inject(method = "handlePlacementRestriction", at = @At("HEAD"), cancellable = true)
    private static void wavematica$waterBucketRestriction(final MinecraftClient mc, final CallbackInfoReturnable<Boolean> cir)
    {
        wavematica$decide(mc, cir);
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

    private static void wavematica$decide(final MinecraftClient mc, final CallbackInfoReturnable<Boolean> cir)
    {
        final Boolean allow = WaterBucket.decide(mc);
        if (allow == null)
        {
            return;
        }
        if (!allow)
        {
            WaterBucket.warn();
        }
        cir.setReturnValue(!allow);
    }
}
