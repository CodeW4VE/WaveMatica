package ch.endte.syncmatica.wavematica.config;

import java.lang.reflect.Field;
import ch.endte.syncmatica.Syncmatica;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import fi.dy.masa.malilib.config.options.ConfigBoolean;

/**
 * MankeList's HUD switch, shown among WaveMatica's options. It keeps no value of its own: it reads and
 * writes MankeList's "hudEnabled" (config/mankelist.json), the one its J key flips, so the two never disagree.
 * Through reflection, like the checklist: WaveMatica builds without MankeList.
 */
public final class MaterialListHud extends ConfigBoolean
{
    private static final String CONFIG = "xyz.w4ve.mankelist.client.MankeListConfig";

    public MaterialListHud(final String name) { super(name, true); }

    /** False when there is no MankeList to switch: then the option is not shown. */
    public static boolean available()
    {
        try
        {
            Class.forName(CONFIG).getField("hudEnabled");
            return true;
        }
        catch (final ReflectiveOperationException | LinkageError e)
        {
            return false;
        }
    }

    private static Object config() throws ReflectiveOperationException
    {
        return Class.forName(CONFIG).getMethod("get").invoke(null);
    }

    @Override
    public boolean getBooleanValue()
    {
        try
        {
            final Object config = config();
            return config.getClass().getField("hudEnabled").getBoolean(config);
        }
        catch (final ReflectiveOperationException e)
        {
            return getDefaultBooleanValue();
        }
    }

    @Override
    public void setBooleanValue(final boolean value)
    {
        try
        {
            final Object config = config();
            final Field hud = config.getClass().getField("hudEnabled");
            if (hud.getBoolean(config) == value)
            {
                return;
            }
            hud.setBoolean(config, value);
            config.getClass().getMethod("save").invoke(config);
            onValueChanged();
        }
        catch (final ReflectiveOperationException e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not switch the material list HUD", e);
        }
    }

    // ConfigBoolean's own versions of these go straight to its private field

    @Override
    public boolean isModified() { return getBooleanValue() != getDefaultBooleanValue(); }

    @Override
    public String getStringValue() { return String.valueOf(getBooleanValue()); }

    @Override
    public void setValueFromString(final String value) { setBooleanValue(Boolean.parseBoolean(value)); }

    @Override
    public void setValueFromJsonElement(final JsonElement element)
    {
        if (element.isJsonPrimitive())
        {
            setBooleanValue(element.getAsBoolean());
        }
    }

    @Override
    public JsonElement getAsJsonElement() { return new JsonPrimitive(getBooleanValue()); }
}
