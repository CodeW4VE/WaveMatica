package ch.endte.syncmatica.wavematica.config;

import java.util.ArrayList;
import java.util.List;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.config.Hotkeys;
import fi.dy.masa.malilib.config.IConfigBase;

/**
 * The two tabs WaveMatica adds to Litematica's config screen. Litematica's tabs are an enum that
 * cannot grow, so which of ours is open lives here; NONE means one of Litematica's own.
 */
public final class ConfigTabs
{
    public enum Tab { NONE, ALL, WAVEMATICA }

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
}
