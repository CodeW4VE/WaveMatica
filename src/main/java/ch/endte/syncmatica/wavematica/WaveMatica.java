package ch.endte.syncmatica.wavematica;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import ch.endte.syncmatica.Context;
import ch.endte.syncmatica.Reference;
import ch.endte.syncmatica.Syncmatica;
import ch.endte.syncmatica.communication.ClientCommunicationManager;
import ch.endte.syncmatica.communication.ExchangeTarget;
import ch.endte.syncmatica.data.LocalLitematicState;
import ch.endte.syncmatica.data.RedirectFileStorage;
import ch.endte.syncmatica.data.ServerPlacement;
import ch.endte.syncmatica.litematica.LitematicManager;
import ch.endte.syncmatica.litematica.ScreenHelper;
import ch.endte.syncmatica.util.SyncmaticaUtil;
import net.minecraft.util.Util;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.litematica.data.DataManager;

/**
 * What WaveMatica adds on top of Syncmatica, client side:
 * shared placements never land in schematics/sync, files the player already has are used as they are,
 * anything else is fetched into a hidden cache, and "Download" puts a real copy in schematics/.
 */
public final class WaveMatica
{
    /**
     * The version string sent in the Syncmatica handshake. It is not a plain number on purpose:
     * the server then asks for our feature list, exactly as it does with sakura.5
     * ("0.3.14-sakura.5"). A plain "0.1.0" would be read as Syncmatica 0.1 and lose features.
     */
    public static final String PROTOCOL_VERSION = "0.3.14-wavematica.1.5.0";

    // hashes waiting for a download to finish, and what to do then
    private static final Set<UUID> PENDING_LOAD = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> PENDING_COPY = ConcurrentHashMap.newKeySet();

    private WaveMatica() { }

    public static Path schematicsDir()
    {
        try
        {
            final File dir = DataManager.getSchematicsBaseDirectory();
            if (dir != null)
            {
                return dir.toPath().toAbsolutePath().normalize();
            }
        }
        catch (Throwable ignored) { }
        return Reference.GAME_ROOT.resolve("schematics").toAbsolutePath().normalize();
    }

    public static Path configDir()
    {
        return Reference.CONFIG_ROOT.resolve("wavematica");
    }

    public static Path cacheDir()
    {
        return configDir().resolve("cache");
    }

    public static Path cachePath(final ServerPlacement placement)
    {
        return cacheDir().resolve(placement.getHash().toString() + ".litematic");
    }

    @Nullable
    private static Context context()
    {
        final Context con = LitematicManager.getInstance().getActiveContext();
        return con != null && con.isStarted() ? con : null;
    }

    /** True if schematics/ (outside sync/) already holds this exact file. */
    public static boolean hasOwnCopy(final ServerPlacement placement)
    {
        if (SchematicIndex.get().find(placement.getHash()) != null)
        {
            return true;
        }
        final Context con = context();
        if (con != null && con.getFileStorage() instanceof RedirectFileStorage storage)
        {
            final Path p = storage.getLocalLitematic(placement);
            return p != null && isOwnFile(p);
        }
        return false;
    }

    static boolean isOwnFile(final Path file)
    {
        final Path abs = file.toAbsolutePath().normalize();
        final Path root = schematicsDir();
        return abs.startsWith(root) && !abs.startsWith(root.resolve("sync"));
    }

    public static boolean isFetching(final ServerPlacement placement)
    {
        final Context con = context();
        return con != null && con.getCommunicationManager().getDownloadState(placement);
    }

    /** "Load": show it now if we have the file anywhere, otherwise fetch it into the cache first. */
    public static void load(final ServerPlacement placement)
    {
        final Context con = context();
        if (con == null)
        {
            return;
        }
        final LocalLitematicState state = con.getFileStorage().getLocalState(placement);
        if (state.isLocalFileReady())
        {
            LitematicManager.getInstance().renderSyncmatic(placement);
            return;
        }
        PENDING_LOAD.add(placement.getHash());
        fetch(con, placement);
    }

    /** "Download": a real copy in schematics/, under the name it was shared with. */
    public static void saveCopy(final ServerPlacement placement)
    {
        final Context con = context();
        if (con == null || hasOwnCopy(placement))
        {
            return;
        }
        final Path local = con.getFileStorage().getLocalLitematic(placement);
        if (local != null)
        {
            copyToSchematics(local, placement);
            return;
        }
        PENDING_COPY.add(placement.getHash());
        fetch(con, placement);
    }

    private static void fetch(final Context con, final ServerPlacement placement)
    {
        if (con.getCommunicationManager().getDownloadState(placement))
        {
            return; // already on its way
        }
        if (!con.getFileStorage().getLocalState(placement).isReadyForDownload())
        {
            return;
        }
        try
        {
            final ExchangeTarget server = ((ClientCommunicationManager) con.getCommunicationManager()).getServer();
            con.getCommunicationManager().download(placement, server);
        }
        catch (Exception e)
        {
            PENDING_LOAD.remove(placement.getHash());
            PENDING_COPY.remove(placement.getHash());
            Syncmatica.LOGGER.error("WaveMatica: could not start the download of {}: {}", placement.getName(), e.toString());
        }
    }

    /**
     * Called when a download finished well. Returns true if the placement should be shown now.
     * A download nobody asked for through WaveMatica (old code path) still shows it, like Syncmatica did.
     */
    public static boolean onDownloaded(final ServerPlacement placement)
    {
        final boolean load = PENDING_LOAD.remove(placement.getHash());
        final boolean copy = PENDING_COPY.remove(placement.getHash());
        if (copy)
        {
            final Context con = context();
            final Path local = con != null ? con.getFileStorage().getLocalLitematic(placement) : null;
            if (local != null)
            {
                copyToSchematics(local, placement);
            }
        }
        return load || !copy;
    }

    public static void forgetPending()
    {
        PENDING_LOAD.clear();
        PENDING_COPY.clear();
    }

    private static void copyToSchematics(final Path source, final ServerPlacement placement)
    {
        try
        {
            final Path dir = schematicsDir();
            Files.createDirectories(dir);
            String base = SyncmaticaUtil.sanitizeFileName(ServerPlacement.normalizeFileName(placement.getFileName()));
            if (base.endsWith(".litematic"))
            {
                base = base.substring(0, base.length() - ".litematic".length());
            }
            if (base.isBlank())
            {
                base = placement.getHash().toString();
            }
            Path target = dir.resolve(base + ".litematic");
            for (int n = 2; Files.exists(target); n++)
            {
                if (sameHash(target, placement.getHash()))
                {
                    SchematicIndex.get().scanNow();
                    return; // that exact file is already there under this name
                }
                target = dir.resolve(base + " (" + n + ").litematic");
            }
            Files.copy(source, target);
            SchematicIndex.get().scanNow();
            final Context con = context();
            if (con != null) {
                con.getSyncmaticManager().updateServerPlacement(placement);
            }
            final String shown = dir.relativize(target).toString();
            Syncmatica.LOGGER.info("WaveMatica: saved {} to schematics/{}", placement.getName(), shown);
            ScreenHelper.ifPresent(s -> s.addMessage(Message.MessageType.SUCCESS, "wavematica.message.saved", shown));
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.error("WaveMatica: could not save {} to schematics/: {}", placement.getName(), e.toString());
            ScreenHelper.ifPresent(s -> s.addMessage(Message.MessageType.ERROR, "wavematica.error.save_failed", e.getMessage()));
        }
    }

    static boolean sameHash(final Path file, final UUID hash)
    {
        try (InputStream in = Files.newInputStream(file))
        {
            return hash.equals(SyncmaticaUtil.createChecksum(in));
        }
        catch (Exception e)
        {
            return false;
        }
    }

    /**
     * The material list lives in MankeList (server side). Its /ml command tree reaches the client
     * with the rest of the commands, so "the server has /ml open" is the whole check: no packet,
     * no dependency on MankeList.
     */
    public static boolean serverHasMaterialLists()
    {
        final net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null)
        {
            return false;
        }
        final com.mojang.brigadier.tree.CommandNode<?> ml = mc.getNetworkHandler().getCommandDispatcher().getRoot().getChild("ml");
        return ml != null && ml.getChild("open") != null;
    }

    /** The material list half (MankeList, bundled in the jar) is there, has the checklist, and the server runs it too. */
    public static boolean materialListsAvailable()
    {
        return hasChecklist() && serverHasMaterialLists();
    }

    /**
     * A separate MankeList jar in mods/ wins over the bundled one even when it is older (Fabric prefers the top-level
     * jar), and MankeList before 1.0.2 has no checklist screen.
     */
    public static boolean olderMankeListTookOver()
    {
        return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("mankelist") && !hasChecklist();
    }

    private static boolean hasChecklist()
    {
        try
        {
            Class.forName("xyz.w4ve.mankelist.client.ChecklistScreen");
            return true;
        }
        catch (final ClassNotFoundException e)
        {
            return false;
        }
    }

    /**
     * Opens MankeList's menu on whatever lists the server is sharing. Through reflection: MankeList is a separate
     * module bundled in the jar, and WaveMatica builds without it.
     */
    public static void openChecklist(final net.minecraft.client.gui.screen.Screen parent)
    {
        try
        {
            Class<?> screen;
            try
            {
                screen = Class.forName("xyz.w4ve.mankelist.client.MenuScreen");
            }
            catch (final ClassNotFoundException e)
            {
                screen = Class.forName("xyz.w4ve.mankelist.client.ChecklistScreen"); // a separate MankeList older than 1.1
            }
            final Object gui = screen.getConstructor(net.minecraft.client.gui.screen.Screen.class).newInstance(parent);
            net.minecraft.client.MinecraftClient.getInstance().setScreen((net.minecraft.client.gui.screen.Screen) gui);
        }
        catch (final Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not open the material checklist", e);
        }
    }

    /**
     * "Materials": asks MankeList for the list of this shared schematic (made on the spot the first
     * time) by its hash, the name the server stores the file under. MankeList answers by opening
     * its checklist screen; without MankeList on this client it answers in chat.
     */
    public static void openMaterials(final ServerPlacement placement)
    {
        final net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null)
        {
            mc.getNetworkHandler().sendChatCommand("ml open " + placement.getHash());
        }
    }

    public static void openSchematicsFolder()
    {
        final Path dir = schematicsDir();
        try
        {
            Files.createDirectories(dir);
            Util.getOperatingSystem().open(dir.toFile());
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not open {}: {}", dir, e.toString());
        }
    }
}
