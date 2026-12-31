package ch.endte.syncmatica.wavematica;

import java.util.UUID;
import javax.annotation.Nullable;
import ch.endte.syncmatica.litematica.IIDContainer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager;
import fi.dy.masa.malilib.util.JsonUtils;

/**
 * Litematica saves which placement was selected as an index into its list. Shared placements are held back
 * until the server confirms them, so on joining that index pointed at nothing (or at another placement) and
 * the first one to come back got selected. This keeps the selected one's id until it is back in the list.
 */
public final class SavedSelection
{
    @Nullable
    private static UUID wanted;
    /** What Litematica had selected when it finished loading: anything else later on is the player's choice. */
    @Nullable
    private static SchematicPlacement fallback;

    private SavedSelection() { }

    public static void forget()
    {
        wanted = null;
        fallback = null;
    }

    /** Litematica just read its file. */
    public static void loaded(final SchematicPlacementManager manager, final JsonObject saved)
    {
        forget();
        if (!JsonUtils.hasArray(saved, "placements") || !JsonUtils.hasInteger(saved, "selected"))
        {
            return;
        }
        final JsonArray entries = saved.getAsJsonArray("placements");
        final int index = saved.get("selected").getAsInt();
        if (index < 0 || index >= entries.size())
        {
            return;
        }
        wanted = sharedId(entries.get(index));
        if (wanted == null)
        {
            // one of the player's own: the shared ones held back before it moved it up the list
            int now = index;
            for (int i = 0; i < index; i++)
            {
                final UUID id = sharedId(entries.get(i));
                if (id != null && find(manager, id) == null)
                {
                    now--;
                }
            }
            if (now != index && now < manager.getAllSchematicsPlacements().size())
            {
                manager.setSelectedSchematicPlacement(manager.getAllSchematicsPlacements().get(now));
            }
            return;
        }
        fallback = manager.getSelectedSchematicPlacement();
        restore(manager); // already back when the server had confirmed them before (dimension change)
    }

    /** True while the selection is still the one Litematica made by itself. */
    public static boolean untouched(final SchematicPlacementManager manager)
    {
        return manager.getSelectedSchematicPlacement() == fallback;
    }

    public static void restore(final SchematicPlacementManager manager)
    {
        if (wanted == null)
        {
            return;
        }
        final SchematicPlacement p = find(manager, wanted);
        if (p != null)
        {
            manager.setSelectedSchematicPlacement(p);
            forget();
        }
    }

    @Nullable
    private static SchematicPlacement find(final SchematicPlacementManager manager, final UUID id)
    {
        for (final SchematicPlacement p : manager.getAllSchematicsPlacements())
        {
            if (id.equals(((IIDContainer) p).syncmatica$getServerId()))
            {
                return p;
            }
        }
        return null;
    }

    /** The id of a shared placement in Litematica's file, null for the player's own ones. */
    @Nullable
    private static UUID sharedId(final JsonElement entry)
    {
        if (!entry.isJsonObject() || !JsonUtils.hasString(entry.getAsJsonObject(), "syncmatica_uuid"))
        {
            return null;
        }
        try
        {
            return UUID.fromString(entry.getAsJsonObject().get("syncmatica_uuid").getAsString());
        }
        catch (final IllegalArgumentException e)
        {
            return null;
        }
    }
}
