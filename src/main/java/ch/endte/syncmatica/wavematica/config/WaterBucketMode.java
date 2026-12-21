package ch.endte.syncmatica.wavematica.config;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

/** Where Easy Place lets a water bucket go, inside a schematic. Outside of every placement the bucket is never touched. */
public enum WaterBucketMode implements IConfigOptionListEntry
{
    WATERLOGGED("waterlogged", true, false),
    WATER_SOURCE("water_source", false, true),
    BOTH("both", true, true),
    NONE("none", false, false);

    private final String name;
    private final boolean waterlogged;
    private final boolean sources;

    WaterBucketMode(final String name, final boolean waterlogged, final boolean sources)
    {
        this.name = name;
        this.waterlogged = waterlogged;
        this.sources = sources;
    }

    /** Into blocks the schematic has waterlogged and the world does not yet. */
    public boolean waterlogged() { return this.waterlogged; }

    /** Where the schematic has a water source and the world does not yet. */
    public boolean sources() { return this.sources; }

    @Override
    public String getStringValue() { return this.name; }

    @Override
    public String getDisplayName() { return StringUtils.translate("wavematica.config.water_bucket." + this.name); }

    @Override
    public IConfigOptionListEntry cycle(final boolean forward)
    {
        final WaterBucketMode[] all = values();
        return all[(this.ordinal() + (forward ? 1 : all.length - 1)) % all.length];
    }

    @Override
    public IConfigOptionListEntry fromString(final String value)
    {
        for (final WaterBucketMode mode : values())
        {
            if (mode.name.equalsIgnoreCase(value))
            {
                return mode;
            }
        }
        return WATERLOGGED;
    }
}
