package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.Context;
import ch.endte.syncmatica.litematica.LitematicManager;
import ch.endte.syncmatica.litematica.gui.ButtonListenerChangeMenu;
import ch.endte.syncmatica.litematica.gui.MainMenuButtonType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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

    @Shadow(remap = false)
    private int getButtonWidth() { return 0; }

    @Inject(method = "initGui", at = @At("RETURN"), remap = false)
    public void initGui(final CallbackInfo ci) {
        final int litematicaWidth = getButtonWidth();
        final int width = wavematica$columnWidth();
        // Syncmatica's own column, right of Litematica's two. With a big GUI scale it falls off the
        // screen (Hugo never saw it): then it goes into the gap of Litematica's second column, between
        // "Configuration menu" (y 30) and "Schematic Manager" (y 118).
        int x = 52 + 2 * width;
        int y = 30;
        if (x + width > this.width) {
            x = 12 + litematicaWidth + 20;
            y = 30 + 22;
        }
        createChangeMenuButton(x, y, width, MainMenuButtonType.VIEW_SYNCMATICS);
        y += 22;
        // WaveMatica: upstream this was always disabled; now it opens the shared material checklist
        final ButtonGeneric materials = createChangeMenuButton(x, y, width, MainMenuButtonType.MATERIAL_GATHERINGS);
        final boolean available = ch.endte.syncmatica.wavematica.WaveMatica.materialListsAvailable();
        materials.setEnabled(available);
        materials.setHoverStrings(StringUtils.translate(available ? "wavematica.gui.hover.material_lists"
                : ch.endte.syncmatica.wavematica.WaveMatica.olderMankeListTookOver()
                        ? "wavematica.gui.hover.material_lists_old" : "wavematica.gui.hover.material_lists_off"));
        // WaveMatica: the schematics folder, with the other WaveMatica buttons. In the own column it
        // sits right of "Schematic Manager" (y 118, Hugo); in the fallback, under "Material Lists"
        // (y 96, still above "Schematic Manager").
        final int folderY = y == 30 + 22 ? 118 : y + 22;
        final ButtonGeneric folder = new ButtonGeneric(x, folderY, width, 20,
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
    private int wavematica$columnWidth() {
        int width = 0;

        for (final MainMenuButtonType type : MainMenuButtonType.values()) {
            width = Math.max(width, getStringWidth(type.getTranslatedKey()) + 30);
        }

        width = Math.max(width, getStringWidth(StringUtils.translate("wavematica.gui.button.open_folder")) + 10);

        for (final SelectionMode mode : SelectionMode.values()) {
            final String label = StringUtils.translate("litematica.gui.button.area_selection_mode", mode.getDisplayName());
            width = Math.max(width, getStringWidth(label) + 10);
        }

        return width;
    }
}
