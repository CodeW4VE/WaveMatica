package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.litematica.gui.IGuiBase;
import ch.endte.syncmatica.wavematica.materials.MaterialButtons;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.litematica.gui.GuiMaterialList;

/** WaveMatica: the "Container items" and "Entities" switches. */
@Mixin(value = GuiMaterialList.class, remap = false)
public abstract class MixinGuiMaterialList
{
    @Inject(method = "initGui", at = @At("RETURN"))
    private void wavematica$addButtons(final CallbackInfo ci)
    {
        MaterialButtons.addTo((GuiMaterialList) (Object) this, ((IGuiBase) this).getButtons());
    }
}
