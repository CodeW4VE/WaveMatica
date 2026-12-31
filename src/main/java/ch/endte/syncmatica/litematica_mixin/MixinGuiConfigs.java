package ch.endte.syncmatica.litematica_mixin;

import java.util.List;
import ch.endte.syncmatica.Reference;
import ch.endte.syncmatica.litematica.gui.IGuiBase;
import ch.endte.syncmatica.wavematica.config.ConfigTabs;
import ch.endte.syncmatica.wavematica.config.ConfigTabs.Tab;
import ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.gui.GuiConfigs;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * WaveMatica: two more tabs in Litematica's config screen, "All" first (every option, with the
 * search bar: Hugo's favourite from MaSa Gadget and TweakerMore) and "WaveMatica" last.
 */
@Mixin(value = GuiConfigs.class, remap = false)
public abstract class MixinGuiConfigs extends GuiConfigsBase
{
    @Unique
    private static final int LIST_Y = 50;

    @Unique
    private int wavematica$tabsEnd;

    private MixinGuiConfigs()
    {
        super(0, 0, "", null, "");
    }

    /** Litematica's first tab starts at x = 10: leave room for "All" before it. */
    @ModifyConstant(method = "initGui", constant = @Constant(intValue = 10))
    private int wavematica$roomForAll(final int x)
    {
        return x + ConfigTabs.button("all").getWidth() + 2;
    }

    @Inject(method = "createButton", at = @At("RETURN"))
    private void wavematica$trackEnd(final int x, final int y, final int width, final GuiConfigs.ConfigGuiTab tab,
                                     final CallbackInfoReturnable<Integer> cir)
    {
        this.wavematica$tabsEnd = x + cir.getReturnValue();
    }

    /** While one of ours is open, none of Litematica's tabs is the open one. */
    @Redirect(method = "createButton", at = @At(value = "INVOKE", target = "Lfi/dy/masa/malilib/gui/button/ButtonGeneric;setEnabled(Z)V"))
    private void wavematica$enableTab(final ButtonGeneric button, final boolean enabled)
    {
        button.setEnabled(enabled || ConfigTabs.current != Tab.NONE);
    }

    /**
     * With our two tabs the row no longer fits a big GUI scale (480 px wide at scale 4 on 1080p):
     * then the tabs take two rows and the list starts one row lower.
     */
    @Inject(method = "initGui", at = @At("HEAD"))
    private void wavematica$makeRoom(final CallbackInfo ci)
    {
        final int listY = ConfigTabs.rows(this.width) > 1 ? LIST_Y + ConfigTabs.ROW : LIST_Y;
        if (listY != this.getListY())
        {
            this.setListPosition(this.getListX(), listY);
            this.reCreateListWidget();
        }
    }

    @Inject(method = "initGui", at = @At("RETURN"))
    private void wavematica$addTabs(final CallbackInfo ci)
    {
        if (DataManager.getConfigGuiTab() == GuiConfigs.ConfigGuiTab.RENDER_LAYERS && ConfigTabs.current == Tab.NONE)
        {
            return; // Litematica just opened its Render Layers screen instead
        }
        wavematica$addTab(10, Tab.ALL, "all");
        wavematica$addTab(this.wavematica$tabsEnd, Tab.WAVEMATICA, "wavematica");

        ConfigTabs.layOut(((IGuiBase) this).getButtons(), this.width);
    }

    /** The list is one row shorter when it starts one row lower. */
    @Override
    protected int getBrowserHeight()
    {
        return this.height - 80 - (this.getListY() - LIST_Y);
    }

    @Unique
    private void wavematica$addTab(final int x, final Tab tab, final String name)
    {
        final ButtonGeneric button = ConfigTabs.button(name);
        button.setPosition(x, ConfigTabs.TABS_Y);
        button.setEnabled(ConfigTabs.current != tab);
        this.addButton(button, (b, mouse) -> {
            ConfigTabs.current = tab;
            this.reCreateListWidget();
            this.getListWidget().resetScrollbarPosition();
            this.initGui();
        });
    }

    /** Our own tab shows WaveMatica's version, not Litematica's. */
    @Override
    public String getTitleString()
    {
        return ConfigTabs.current == Tab.WAVEMATICA
                ? StringUtils.translate("wavematica.gui.title.configs", Reference.MOD_VERSION)
                : super.getTitleString();
    }

    @Inject(method = "getConfigs", at = @At("HEAD"), cancellable = true)
    private void wavematica$configs(final CallbackInfoReturnable<List<ConfigOptionWrapper>> cir)
    {
        switch (ConfigTabs.current)
        {
            case ALL -> cir.setReturnValue(ConfigOptionWrapper.createFor(ConfigTabs.all()));
            case WAVEMATICA -> cir.setReturnValue(ConfigOptionWrapper.createFor(WaveMaticaConfigs.OPTIONS));
            default -> { }
        }
    }

    @Inject(method = "getConfigWidth", at = @At("HEAD"), cancellable = true)
    private void wavematica$configWidth(final CallbackInfoReturnable<Integer> cir)
    {
        if (ConfigTabs.current == Tab.WAVEMATICA)
        {
            cir.setReturnValue(140);
        }
        else if (ConfigTabs.current == Tab.ALL)
        {
            cir.setReturnValue(204); // the hotkeys need the wide one
        }
    }

    /** The search that also finds hotkeys by the keys pressed, as in Litematica's Hotkeys tab. */
    @Inject(method = "useKeybindSearch", at = @At("HEAD"), cancellable = true)
    private void wavematica$keybindSearch(final CallbackInfoReturnable<Boolean> cir)
    {
        if (ConfigTabs.current != Tab.NONE)
        {
            cir.setReturnValue(ConfigTabs.current == Tab.ALL);
        }
    }

    /** Closing the screen saves Litematica's file; WaveMatica's options are in its own. */
    @Inject(method = "onSettingsChanged", at = @At("TAIL"))
    private void wavematica$save(final CallbackInfo ci)
    {
        WaveMaticaConfigs.saveFile();
    }
}
