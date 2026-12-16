package ch.endte.syncmatica.wavematica.materials;

import java.nio.file.Files;
import java.nio.file.Path;
import ch.endte.syncmatica.Syncmatica;
import ch.endte.syncmatica.wavematica.WaveMatica;
import com.google.gson.Gson;

/** The two switches of the material list, kept in config/wavematica/materials.json. Both start on. */
public final class MaterialOptions
{
    private static final class Values
    {
        boolean containers = true;
        boolean entities = true;
    }

    private static final Values VALUES = load();

    private MaterialOptions() { }

    public static boolean containers() { return VALUES.containers; }

    public static boolean entities() { return VALUES.entities; }

    public static void toggleContainers()
    {
        VALUES.containers = !VALUES.containers;
        save();
    }

    public static void toggleEntities()
    {
        VALUES.entities = !VALUES.entities;
        save();
    }

    private static Path file() { return WaveMatica.configDir().resolve("materials.json"); }

    private static Values load()
    {
        try
        {
            final Values values = Files.isRegularFile(file()) ? new Gson().fromJson(Files.readString(file()), Values.class) : null;
            return values != null ? values : new Values();
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not read {}: {}", file(), e.toString());
            return new Values();
        }
    }

    private static void save()
    {
        try
        {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new Gson().toJson(VALUES));
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not save {}: {}", file(), e.toString());
        }
    }
}
