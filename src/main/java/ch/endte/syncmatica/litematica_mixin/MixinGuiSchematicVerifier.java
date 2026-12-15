package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.litematica.gui.IGuiBase;
import ch.endte.syncmatica.wavematica.items.ItemsButton;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.litematica.gui.GuiSchematicVerifier;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;

/** WaveMatica: "Items" next to Litematica's own categories (Wrong blocks, Missing...). */
@Mixin(value = GuiSchematicVerifier.class, remap = false)
public abstract class MixinGuiSchematicVerifier
{
    @Shadow @Final private SchematicPlacement placement;

    @Inject(method = "initGui", at = @At("RETURN"))
    private void wavematica$addItemsButton(final CallbackInfo ci)
    {
        ItemsButton.addTo((GuiSchematicVerifier) (Object) this, ((IGuiBase) this).getButtons(), this.placement);
    }
}
