package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.litematica.LitematicManager;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// WaveMatica: see LitematicManager#onLitematicaPlacementsCleared
@Mixin(SchematicPlacementManager.class)
public class MixinSchematicPlacementManagerClear {
    @Inject(method = "clear", at = @At("HEAD"), remap = false)
    private void wavematica$onClear(final CallbackInfo ci) {
        LitematicManager.getInstance().onLitematicaPlacementsCleared();
    }
}
