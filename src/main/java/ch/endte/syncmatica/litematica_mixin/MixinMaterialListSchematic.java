package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.wavematica.materials.Extras;
import com.google.common.collect.ImmutableList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.litematica.materials.MaterialListBase;
import fi.dy.masa.litematica.materials.MaterialListSchematic;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;

/** WaveMatica: container items and entities in the material list of a schematic that is not placed. */
@Mixin(value = MaterialListSchematic.class, remap = false)
public abstract class MixinMaterialListSchematic extends MaterialListBase
{
    @Shadow @Final private LitematicaSchematic schematic;
    @Shadow @Final private ImmutableList<String> regions;

    @Inject(method = "reCreateMaterialList", at = @At("TAIL"))
    private void wavematica$addExtras(final CallbackInfo ci)
    {
        this.materialListAll = ImmutableList.copyOf(Extras.of(this.schematic, this.regions).addTo(this.materialListAll));
        this.refreshPreFilteredList();
        this.updateCounts();
    }
}
