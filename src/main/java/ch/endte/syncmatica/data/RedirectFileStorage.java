package ch.endte.syncmatica.data;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import ch.endte.syncmatica.Context;
import ch.endte.syncmatica.Syncmatica;
import ch.endte.syncmatica.util.SyncmaticaUtil;
import ch.endte.syncmatica.wavematica.SchematicIndex;
import ch.endte.syncmatica.wavematica.WaveMatica;

/**
 * Client-side file storage (WaveMatica).
 *
 * Syncmatica kept every shared litematic as a copy in schematics/sync/. WaveMatica looks for the file,
 * by hash, in this order:
 *   1. a file this client pointed at itself (it shared it, or Litematica reloaded a placement from it);
 *   2. any file in the player's schematics/ folder, sync/ excluded (see SchematicIndex);
 *   3. the hidden cache, config/wavematica/cache/&lt;hash&gt;.litematic, where downloads go.
 * Nothing is ever written to schematics/ except through the "Download" button.
 *
 * The class keeps its old name because Syncmatica code casts the client storage to it.
 */
public class RedirectFileStorage implements IFileStorage {

    private Context context = null;

    // hash -> a specific file on the disk
    private final Map<UUID, RedirectData> redirect = new ConcurrentHashMap<>();
    // cache files already checked: hash -> mtime when checked
    private final Map<UUID, Long> verifiedCache = new ConcurrentHashMap<>();

    public RedirectFileStorage() {
        SchematicIndex.get().refresh();
    }

    public void addRedirect(final Path file) {
        final RedirectData red = new RedirectData(file);
        if (red.hash != null) {
            redirect.put(red.hash, red);
        }
    }

    @Override
    public LocalLitematicState getLocalState(final ServerPlacement placement) {
        if (context != null && context.getCommunicationManager().getDownloadState(placement)) {
            return LocalLitematicState.DOWNLOADING_LITEMATIC;
        }
        return find(placement) != null
                ? LocalLitematicState.LOCAL_LITEMATIC_PRESENT
                : LocalLitematicState.NO_LOCAL_LITEMATIC;
    }

    // where a download goes: always the hidden cache
    @Override
    public Path createLocalLitematic(final ServerPlacement placement) {
        final Path file = WaveMatica.cachePath(placement);
        try {
            Files.createDirectories(file.getParent());
            Files.deleteIfExists(file);
            Files.createFile(file);
        } catch (IOException e) {
            Syncmatica.LOGGER.error("WaveMatica: could not create cache file '{}': {}", file, e.getLocalizedMessage());
        }
        verifiedCache.remove(placement.getHash());
        return file;
    }

    @Override
    @Nullable
    public Path getLocalLitematic(final ServerPlacement placement) {
        return find(placement);
    }

    @Override
    public void setContext(final Context con) {
        if (context != null) {
            throw new Context.DuplicateContextAssignmentException("Duplicate Context assignment");
        }
        context = con;
    }

    @Nullable
    private Path find(final ServerPlacement placement) {
        final UUID hash = placement.getHash();

        final RedirectData red = redirect.get(hash);
        if (red != null) {
            if (red.exists() && hash.equals(red.getHash())) {
                return red.file;
            }
            redirect.remove(hash);
        }

        final Path own = SchematicIndex.get().find(hash);
        if (own != null) {
            return own;
        }

        final Path cached = WaveMatica.cachePath(placement);
        if (Files.isRegularFile(cached)) {
            if (context != null && context.getCommunicationManager().getDownloadState(placement)) {
                return null; // still being written
            }
            final long mtime = modifiedTime(cached);
            final Long checked = verifiedCache.get(hash);
            if (checked != null && checked == mtime) {
                return cached;
            }
            if (hash.equals(hashOf(cached))) {
                verifiedCache.put(hash, mtime);
                return cached;
            }
        }
        return null;
    }

    @Nullable
    private static UUID hashOf(final Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return SyncmaticaUtil.createChecksum(in);
        } catch (Exception e) {
            return null;
        }
    }

    private static long modifiedTime(final Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return -1;
        }
    }

    private static class RedirectData {
        final Path file;
        UUID hash;
        long hashTimeStamp = Long.MIN_VALUE;

        RedirectData(final Path file) {
            this.file = file;
            getHash();
        }

        @Nullable
        UUID getHash() {
            final long now = modifiedTime(file);
            if (hash != null && hashTimeStamp == now) {
                return hash;
            }
            hash = hashOf(file);
            hashTimeStamp = now;
            return hash;
        }

        boolean exists() {
            return Files.isRegularFile(file) && Files.isReadable(file);
        }
    }
}
