package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.wavematica.config.ConfigTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.malilib.gui.button.ButtonBase;

/** WaveMatica: clicking one of Litematica's own config tabs leaves "All" / "WaveMatica". */
@Mixin(targets = "fi.dy.masa.litematica.gui.GuiConfigs$ButtonListener", remap = false)
public abstract class MixinGuiConfigsButtonListener
{
    @Inject(method = "actionPerformedWithButton", at = @At("HEAD"))
    private void wavematica$leaveOurTabs(final ButtonBase button, final int mouseButton, final CallbackInfo ci)
    {
        ConfigTabs.current = ConfigTabs.Tab.NONE;
    }
}
