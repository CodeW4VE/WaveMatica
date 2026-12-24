package ch.endte.syncmatica.wavematica.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import ch.endte.syncmatica.Syncmatica;
import ch.endte.syncmatica.wavematica.WaveMatica;
import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.util.JsonUtils;

/**
 * WaveMatica's own options: the "WaveMatica" tab of Litematica's config screen (also in "All").
 * Kept in config/wavematica/wavematica.json. Client only: it needs malilib.
 */
public final class WaveMaticaConfigs implements IConfigHandler
{
    private static final String PREFIX = "wavematica.config";
    private static final String CATEGORY = "WaveMatica";

    public static final ConfigOptionList EASY_PLACE_WATER_BUCKET =
            (ConfigOptionList) new ConfigOptionList("easyPlaceWaterBucketBehaviour", WaterBucketMode.WATERLOGGED).apply(PREFIX);
    public static final ConfigBoolean EASY_PLACE_STACK_EMPTY_BUCKETS =
            (ConfigBoolean) new ConfigBoolean("easyPlaceStackEmptyBuckets", true).apply(PREFIX);
    public static final ConfigBoolean MATERIAL_LIST_CONTAINER_ITEMS =
            (ConfigBoolean) new ConfigBoolean("materialListContainerItems", true).apply(PREFIX);
    public static final ConfigBoolean MATERIAL_LIST_ENTITIES =
            (ConfigBoolean) new ConfigBoolean("materialListEntities", true).apply(PREFIX);

    /** Lives in MankeList's config, not in wavematica.json: see {@link MaterialListHud}. */
    public static final ConfigBoolean MATERIAL_LIST_HUD =
            (ConfigBoolean) new MaterialListHud("materialListHud").apply(PREFIX);

    /** What wavematica.json keeps. */
    private static final List<IConfigBase> SAVED = ImmutableList.of(
            EASY_PLACE_WATER_BUCKET,
            EASY_PLACE_STACK_EMPTY_BUCKETS,
            MATERIAL_LIST_CONTAINER_ITEMS,
            MATERIAL_LIST_ENTITIES);

    /** What the tabs show. */
    public static final List<IConfigBase> OPTIONS = MaterialListHud.available()
            ? ImmutableList.<IConfigBase>builder().addAll(SAVED).add(MATERIAL_LIST_HUD).build() : SAVED;

    /** Not shown in any tab: the version whose update notice the player turned off ("Don't show again"). */
    public static final ConfigString SKIPPED_UPDATE = new ConfigString("skippedUpdate", "");
    private static final List<IConfigBase> STATE = ImmutableList.of(SKIPPED_UPDATE);
    private static final String STATE_CATEGORY = "State";

    private static boolean loaded;

    public static void init()
    {
        loadFile();
        ConfigManager.getInstance().registerConfigHandler("wavematica", new WaveMaticaConfigs());
    }

    public static WaterBucketMode waterBucket()
    {
        return (WaterBucketMode) EASY_PLACE_WATER_BUCKET.getOptionListValue();
    }

    private static Path file() { return WaveMatica.configDir().resolve("wavematica.json"); }

    public static void loadFile()
    {
        loaded = true;
        final Path file = file();
        if (Files.isReadable(file))
        {
            final JsonElement element = JsonUtils.parseJsonFileAsPath(file);
            if (element != null && element.isJsonObject())
            {
                ConfigUtils.readConfigBase(element.getAsJsonObject(), CATEGORY, SAVED);
                ConfigUtils.readConfigBase(element.getAsJsonObject(), STATE_CATEGORY, STATE);
            }
            return;
        }
        migrateMaterialsJson();
    }

    /** Up to 1.3 the two material list switches lived alone in materials.json. */
    private static void migrateMaterialsJson()
    {
        final Path old = WaveMatica.configDir().resolve("materials.json");
        if (!Files.isRegularFile(old))
        {
            return;
        }
        try
        {
            final JsonObject o = JsonParser.parseString(Files.readString(old)).getAsJsonObject();
            if (o.has("containers"))
            {
                MATERIAL_LIST_CONTAINER_ITEMS.setBooleanValue(o.get("containers").getAsBoolean());
            }
            if (o.has("entities"))
            {
                MATERIAL_LIST_ENTITIES.setBooleanValue(o.get("entities").getAsBoolean());
            }
            saveFile();
            Files.deleteIfExists(old);
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not read {}: {}", old, e.toString());
        }
    }

    public static void saveFile()
    {
        if (!loaded)
        {
            return; // never write the defaults over a file that was not read
        }
        try
        {
            Files.createDirectories(file().getParent());
            final JsonObject root = new JsonObject();
            ConfigUtils.writeConfigBase(root, CATEGORY, SAVED);
            ConfigUtils.writeConfigBase(root, STATE_CATEGORY, STATE);
            JsonUtils.writeJsonToFileAsPath(root, file());
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not save {}: {}", file(), e.toString());
        }
    }

    @Override
    public void load() { loadFile(); }

    @Override
    public void save() { saveFile(); }
}
