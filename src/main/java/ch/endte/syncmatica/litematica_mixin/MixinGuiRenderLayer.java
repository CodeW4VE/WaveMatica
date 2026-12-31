package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.litematica.gui.IGuiBase;
import ch.endte.syncmatica.wavematica.config.ConfigTabs;
import ch.endte.syncmatica.wavematica.config.ConfigTabs.Tab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.gui.GuiConfigs;
import fi.dy.masa.litematica.gui.GuiRenderLayer;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiRenderLayerEditBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;

/** WaveMatica: "Render Layers" is a screen of its own that draws its own row of tabs; ours go there too. */
@Mixin(value = GuiRenderLayer.class, remap = false)
public abstract class MixinGuiRenderLayer extends GuiRenderLayerEditBase
{
    /** The layer controls start one row lower when the tabs take two rows. Not worth a crash if a Litematica moves them. */
    @ModifyConstant(method = "initGui", constant = @Constant(intValue = 60), require = 0)
    private int wavematica$makeRoom(final int y)
    {
        return y + (ConfigTabs.rows(this.width) - 1) * ConfigTabs.ROW;
    }

    @Inject(method = "initGui", at = @At("RETURN"))
    private void wavematica$addTabs(final CallbackInfo ci)
    {
        wavematica$addTab(0, Tab.ALL, "all");
        wavematica$addTab(Integer.MAX_VALUE, Tab.WAVEMATICA, "wavematica");
        ConfigTabs.layOut(((IGuiBase) this).getButtons(), this.width);
    }

    /** x only says which end of the row it goes to: layOut puts it in its place. */
    @Unique
    private void wavematica$addTab(final int x, final Tab tab, final String name)
    {
        final ButtonGeneric button = ConfigTabs.button(name);
        button.setPosition(x, ConfigTabs.TABS_Y);
        this.addButton(button, (b, mouse) -> {
            // GuiConfigs sends you back here while Litematica's own tab is still this one
            DataManager.setConfigGuiTab(GuiConfigs.ConfigGuiTab.GENERIC);
            ConfigTabs.current = tab;
            GuiBase.openGui(new GuiConfigs());
        });
    }
}
