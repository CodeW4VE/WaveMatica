package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.Context;
import ch.endte.syncmatica.litematica.LitematicManager;
import ch.endte.syncmatica.litematica.gui.ButtonListenerChangeMenu;
import ch.endte.syncmatica.litematica.gui.MainMenuButtonType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.litematica.gui.GuiMainMenu;
import fi.dy.masa.litematica.selection.SelectionMode;

@Mixin(GuiMainMenu.class)
public class MixinGuiMainMenu extends GuiBase {

    @Inject(method = "initGui", at = @At("RETURN"), remap = false)
    public void initGui(final CallbackInfo ci) {
        final int width = getButtonWidth();
        final int x = 52 + 2 * width;
        int y = 30;
        createChangeMenuButton(x, y, width, MainMenuButtonType.VIEW_SYNCMATICS);
        y += 22;
        // WaveMatica: upstream this was always disabled; now it opens the shared material checklist
        final ButtonGeneric materials = createChangeMenuButton(x, y, width, MainMenuButtonType.MATERIAL_GATHERINGS);
        final boolean available = ch.endte.syncmatica.wavematica.WaveMatica.materialListsAvailable();
        materials.setEnabled(available);
        materials.setHoverStrings(StringUtils.translate(available ? "wavematica.gui.hover.material_lists"
                : ch.endte.syncmatica.wavematica.WaveMatica.olderMankeListTookOver()
                        ? "wavematica.gui.hover.material_lists_old" : "wavematica.gui.hover.material_lists_off"));
        y += 22;
        // WaveMatica: the schematics folder, from where people look for it (Hugo did not find it in
        // the server placements screen). Works with or without a server.
        final ButtonGeneric folder = new ButtonGeneric(x, y, width, 20,
                StringUtils.translate("wavematica.gui.button.open_folder"));
        folder.setHoverStrings(StringUtils.translate("wavematica.gui.hover.open_folder"));
        addButton(folder, (b, mouse) -> ch.endte.syncmatica.wavematica.WaveMatica.openSchematicsFolder());
    }

    @Unique
    private ButtonGeneric createChangeMenuButton(final int x, final int y, final int width, final MainMenuButtonType type) {
        final ButtonGeneric button = new ButtonGeneric(x, y, width, 20, type.getTranslatedKey(), type.getIcon());
        final Context con = LitematicManager.getInstance().getActiveContext();
        button.setEnabled(con != null && con.isStarted());
        addButton(button, new ButtonListenerChangeMenu(type, this));
        return button;
    }

    @Unique
    private int getButtonWidth() {
        int width = 0;

        for (final MainMenuButtonType type : MainMenuButtonType.values()) {
            width = Math.max(width, getStringWidth(type.getTranslatedKey()) + 30);
        }

        for (final SelectionMode mode : SelectionMode.values()) {
            final String label = StringUtils.translate("litematica.gui.button.area_selection_mode", mode.getDisplayName());
            width = Math.max(width, getStringWidth(label) + 10);
        }

        return width;
    }
}
