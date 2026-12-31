package ch.endte.syncmatica.wavematica.config;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.config.Hotkeys;
import fi.dy.masa.litematica.gui.GuiConfigs;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;

/**
 * The two tabs WaveMatica adds to Litematica's config screen. Litematica's tabs are an enum that
 * cannot grow, so which of ours is open lives here; NONE means one of Litematica's own.
 */
public final class ConfigTabs
{
    public enum Tab { NONE, ALL, WAVEMATICA }

    public static final int TABS_Y = 26;
    public static final int ROW = 22;
    private static final int LEFT = 10;

    public static Tab current = Tab.NONE;

    private ConfigTabs() { }

    /** Every option of every Litematica list tab plus WaveMatica's ("Render Layers" is its own screen, not a list). */
    public static List<IConfigBase> all()
    {
        final List<IConfigBase> list = new ArrayList<>();
        list.addAll(Configs.Generic.OPTIONS);
        list.addAll(Configs.InfoOverlays.OPTIONS);
        list.addAll(Configs.Visuals.OPTIONS);
        list.addAll(Configs.Colors.OPTIONS);
        list.addAll(Hotkeys.HOTKEY_LIST);
        list.addAll(WaveMaticaConfigs.OPTIONS);
        return list;
    }

    public static ButtonGeneric button(final String name)
    {
        final ButtonGeneric button = new ButtonGeneric(LEFT, TABS_Y, -1, 20, StringUtils.translate("wavematica.gui.button.config_tab." + name));
        button.setHoverStrings(StringUtils.translate("wavematica.gui.hover.config_tab." + name));
        return button;
    }

    /** How many rows Litematica's tabs plus our two need on a screen this wide. */
    public static int rows(final int screenWidth)
    {
        final List<String> labels = new ArrayList<>();
        labels.add(StringUtils.translate("wavematica.gui.button.config_tab.all"));
        for (final GuiConfigs.ConfigGuiTab tab : GuiConfigs.ConfigGuiTab.values())
        {
            labels.add(tab.getDisplayName());
        }
        labels.add(StringUtils.translate("wavematica.gui.button.config_tab.wavematica"));
        int x = LEFT;
        int rows = 1;
        for (final String label : labels)
        {
            final int w = StringUtils.getStringWidth(label) + 10;
            if (x > LEFT && x + w > screenWidth - 10)
            {
                x = LEFT;
                rows++;
            }
            x += w + 2;
        }
        return rows;
    }

    /** Lays the tabs (every button at TABS_Y) out again by x, wrapping into a second row where the first one ends. */
    public static void layOut(final List<ButtonBase> buttons, final int screenWidth)
    {
        final List<ButtonBase> tabs = new ArrayList<>();
        for (final ButtonBase b : buttons)
        {
            if (b.getY() == TABS_Y)
            {
                tabs.add(b);
            }
        }
        tabs.sort(Comparator.comparingInt(ButtonBase::getX));
        int x = LEFT;
        int y = TABS_Y;
        for (final ButtonBase b : tabs)
        {
            if (x > LEFT && x + b.getWidth() > screenWidth - 10)
            {
                x = LEFT;
                y += ROW;
            }
            b.setPosition(x, y);
            x += b.getWidth() + 2;
        }
    }
}
