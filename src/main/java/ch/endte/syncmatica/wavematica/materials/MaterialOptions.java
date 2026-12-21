package ch.endte.syncmatica.wavematica.materials;

import ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs;

/**
 * The two switches of the material list. Since 1.4 they are options of the "WaveMatica" config
 * tab (config/wavematica/wavematica.json); the old materials.json is read once and removed.
 */
public final class MaterialOptions
{
    private MaterialOptions() { }

    public static boolean containers() { return WaveMaticaConfigs.MATERIAL_LIST_CONTAINER_ITEMS.getBooleanValue(); }

    public static boolean entities() { return WaveMaticaConfigs.MATERIAL_LIST_ENTITIES.getBooleanValue(); }

    public static void toggleContainers()
    {
        WaveMaticaConfigs.MATERIAL_LIST_CONTAINER_ITEMS.toggleBooleanValue();
        WaveMaticaConfigs.saveFile();
    }

    public static void toggleEntities()
    {
        WaveMaticaConfigs.MATERIAL_LIST_ENTITIES.toggleBooleanValue();
        WaveMaticaConfigs.saveFile();
    }
}
