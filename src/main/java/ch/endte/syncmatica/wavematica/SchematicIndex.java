package ch.endte.syncmatica.wavematica;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.annotation.Nullable;
import ch.endte.syncmatica.Syncmatica;
import ch.endte.syncmatica.util.SyncmaticaUtil;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

/**
 * Knows which .litematic files the player already has in schematics/, by the
 * same hash Syncmatica uses (MD5 of the file turned into a v3 UUID).
 * Scans in the background; only files whose size or mtime changed get hashed
 * again, and the result is kept in config/wavematica/index.json between runs.
 */
public final class SchematicIndex
{
    private static final SchematicIndex INSTANCE = new SchematicIndex();

    private static final class Entry
    {
        long size;
        long mtime;
        String hash;
    }

    // path (relative to schematics/) -> what we know about it
    private final Map<String, Entry> files = new ConcurrentHashMap<>();
    // hash -> one path that has it (relative to schematics/)
    private volatile Map<UUID, String> byHash = Map.of();
    private final AtomicBoolean scanning = new AtomicBoolean(false);
    private volatile boolean rescanAgain = false;
    private boolean loaded = false;

    public static SchematicIndex get()
    {
        return INSTANCE;
    }

    private SchematicIndex() { }

    /** The file in schematics/ (never sync/) with this hash, or null. Cheap: safe to call every frame. */
    @Nullable
    public Path find(final UUID hash)
    {
        final String rel = byHash.get(hash);
        if (rel == null)
        {
            return null;
        }
        final Path p = WaveMatica.schematicsDir().resolve(rel);
        return Files.isRegularFile(p) ? p : null;
    }

    /** Starts a background rescan, if one is not running already. */
    public void refresh()
    {
        if (!scanning.compareAndSet(false, true))
        {
            rescanAgain = true;
            return;
        }
        final Thread t = new Thread(() -> {
            try
            {
                do
                {
                    rescanAgain = false;
                    scan();
                }
                while (rescanAgain);
            }
            catch (Exception e)
            {
                Syncmatica.LOGGER.warn("WaveMatica: could not scan the schematics folder: {}", e.toString());
            }
            finally
            {
                scanning.set(false);
            }
        }, "WaveMatica schematic index");
        t.setDaemon(true);
        t.start();
    }

    /** Same as refresh() but waits for it. Used right after we write a file ourselves. */
    public synchronized void scanNow()
    {
        try
        {
            scan();
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not scan the schematics folder: {}", e.toString());
        }
    }

    public boolean isScanning()
    {
        return scanning.get();
    }

    private synchronized void scan() throws IOException
    {
        loadOnce();
        final Path root = WaveMatica.schematicsDir();
        final Map<String, Entry> seen = new HashMap<>();
        if (Files.isDirectory(root))
        {
            final Path sync = root.resolve("sync");
            Files.walkFileTree(root, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult preVisitDirectory(final Path dir, final BasicFileAttributes attrs)
                {
                    // schematics/sync is where old Syncmatica copies lived: not the player's own files.
                    return dir.equals(sync) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(final Path file, final BasicFileAttributes attrs)
                {
                    if (!attrs.isRegularFile() || !file.getFileName().toString().endsWith(".litematic"))
                    {
                        return FileVisitResult.CONTINUE;
                    }
                    final String rel = root.relativize(file).toString();
                    Entry e = files.get(rel);
                    final long mtime = attrs.lastModifiedTime().toMillis();
                    if (e == null || e.size != attrs.size() || e.mtime != mtime || e.hash == null)
                    {
                        e = new Entry();
                        e.size = attrs.size();
                        e.mtime = mtime;
                        e.hash = hashOf(file);
                    }
                    if (e.hash != null)
                    {
                        seen.put(rel, e);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(final Path file, final IOException exc)
                {
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        files.keySet().retainAll(seen.keySet());
        files.putAll(seen);
        final Map<UUID, String> hashes = new HashMap<>();
        // shortest path wins, so a file at the top of schematics/ is preferred over a nested copy
        seen.entrySet().stream()
                .sorted((a, b) -> Integer.compare(a.getKey().length(), b.getKey().length()))
                .forEach(e -> hashes.putIfAbsent(UUID.fromString(e.getValue().hash), e.getKey()));
        byHash = Map.copyOf(hashes);
        save();
    }

    @Nullable
    private static String hashOf(final Path file)
    {
        try (InputStream in = Files.newInputStream(file))
        {
            return SyncmaticaUtil.createChecksum(in).toString();
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static Path indexFile()
    {
        return WaveMatica.configDir().resolve("index.json");
    }

    private void loadOnce()
    {
        if (loaded)
        {
            return;
        }
        loaded = true;
        final Path f = indexFile();
        if (!Files.isRegularFile(f))
        {
            return;
        }
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8))
        {
            final Map<String, Entry> old = new Gson().fromJson(r, new TypeToken<Map<String, Entry>>() { }.getType());
            if (old != null)
            {
                old.forEach((k, v) -> {
                    if (v != null && v.hash != null)
                    {
                        files.put(k, v);
                    }
                });
            }
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: ignoring a broken index.json ({})", e.toString());
        }
    }

    private void save()
    {
        try
        {
            Files.createDirectories(WaveMatica.configDir());
            final Path tmp = indexFile().resolveSibling("index.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8))
            {
                new GsonBuilder().create().toJson(new HashMap<>(files), w);
            }
            Files.move(tmp, indexFile(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException e)
        {
            Syncmatica.LOGGER.warn("WaveMatica: could not save index.json ({})", e.toString());
        }
    }
}
