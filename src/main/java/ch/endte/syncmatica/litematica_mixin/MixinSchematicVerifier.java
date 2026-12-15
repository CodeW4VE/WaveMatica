package ch.endte.syncmatica.litematica_mixin;

import java.util.ArrayList;
import java.util.List;
import ch.endte.syncmatica.wavematica.items.ItemVerifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;

import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.verifier.SchematicVerifier;
import fi.dy.masa.litematica.schematic.verifier.SchematicVerifier.MismatchRenderPos;
import fi.dy.masa.litematica.world.WorldSchematic;
import fi.dy.masa.malilib.interfaces.ICompletionListener;

/** WaveMatica: the item check starts, runs and resets with the block verifier, and draws through it. */
@Mixin(value = SchematicVerifier.class, remap = false)
public abstract class MixinSchematicVerifier
{
    @Inject(method = "startVerification", at = @At("TAIL"))
    private void wavematica$start(final ClientWorld worldClient, final WorldSchematic worldSchematic, final SchematicPlacement placement,
                                  final ICompletionListener listener, final CallbackInfo ci)
    {
        ItemVerifier.start(this.wavematica$self(), worldClient, worldSchematic, placement);
    }

    @Inject(method = "reset", at = @At("TAIL"))
    private void wavematica$reset(final CallbackInfo ci)
    {
        ItemVerifier.stop(this.wavematica$self());
    }

    @Inject(method = "clearActiveVerifiers", at = @At("TAIL"))
    private static void wavematica$clear(final CallbackInfo ci)
    {
        ItemVerifier.stopAll();
    }

    @Inject(method = "execute", at = @At("RETURN"))
    private void wavematica$execute(final CallbackInfoReturnable<Boolean> cir)
    {
        final ItemVerifier items = ItemVerifier.get(this.wavematica$self());

        if (items != null && !this.wavematica$self().isPaused())
        {
            items.tick();
        }
    }

    @Inject(method = "getSelectedMismatchPositionsForRender", at = @At("RETURN"), cancellable = true)
    private void wavematica$addMarkers(final CallbackInfoReturnable<List<MismatchRenderPos>> cir)
    {
        final ItemVerifier items = ItemVerifier.get(this.wavematica$self());

        if (items != null && !items.markers().isEmpty())
        {
            final List<MismatchRenderPos> all = new ArrayList<>(cir.getReturnValue());
            all.addAll(items.markers());
            cir.setReturnValue(all);
        }
    }

    @Inject(method = "getSelectedMismatchBlockPositionsForRender", at = @At("RETURN"), cancellable = true)
    private void wavematica$addMarkerPositions(final CallbackInfoReturnable<List<BlockPos>> cir)
    {
        final ItemVerifier items = ItemVerifier.get(this.wavematica$self());

        if (items != null && !items.markerPositions().isEmpty())
        {
            final List<BlockPos> all = new ArrayList<>(cir.getReturnValue());
            all.addAll(items.markerPositions());
            cir.setReturnValue(all);
        }
    }

    @Unique
    private SchematicVerifier wavematica$self()
    {
        return (SchematicVerifier) (Object) this;
    }
}
