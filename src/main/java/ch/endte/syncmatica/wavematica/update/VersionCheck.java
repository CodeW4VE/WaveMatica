package ch.endte.syncmatica.wavematica.update;

import ch.endte.syncmatica.Reference;
import ch.endte.syncmatica.Syncmatica;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Tells the player there is a newer WaveMatica and installs it when they click, the same way
 * WaveChat and WaveMap do (their {@code client/update/VersionCheck}).
 *
 * <p><b>Why a click and not by itself:</b> Fabric loads the jars when the game starts and cannot swap
 * them hot, so the new jar is left in {@code mods/}, the running one is deleted and the change lands
 * on the next start. On Windows the running jar is locked: a hidden helper deletes it once the game
 * closes ({@link OldJars}), because two WaveMaticas in {@code mods/} stop the game from starting.
 *
 * <p><b>Where the truth comes from:</b> {@code https://mine.w4ve.xyz/dl/wavematica-latest.json}, one
 * entry per Minecraft version:
 *
 * <pre>{@code
 * { "1.21": { "version": "1.3.0", "url": "https://mine.w4ve.xyz/dl/wavematica-1.3.0-1.21.jar",
 *             "sha256": "…", "minimum": "1.0.0", "summary_es": "…", "summary_en": "…" } }
 * }</pre>
 *
 * <p>{@code /wavematica update} fetches the JSON again instead of trusting the check made on joining:
 * if that one failed, "nothing pending" would be a lie.
 */
public final class VersionCheck
{
    public static final String DEFAULT_URL = "https://mine.w4ve.xyz/dl/wavematica-latest.json";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final AtomicBoolean DOWNLOADING = new AtomicBoolean();
    /** One check per connection to the proxy (JOIN fires again on every /server). */
    private static volatile Object checkedFor;
    private static volatile String announced;
    private static volatile Release latest;
    /** Version already downloaded this session: pressing Update again only says to restart. */
    private static volatile String pending;
    /** What the last /wavematica update did, for the test bench. */
    private static volatile String lastOutcome = "";
    private static final boolean MALILIB = FabricLoader.getInstance().isModLoaded("malilib");
    /** Without malilib there is no config file: "Don't show again" lasts until the game closes. */
    private static volatile String skippedNoConfig = "";

    private VersionCheck()
    {
    }

    /** What the JSON says for this Minecraft version. */
    public record Release(String version, String url, String sha256, String minimum, String summary)
    {
    }

    public static boolean updateAvailable()
    {
        final Release release = latest;
        return release != null && compare(installed(), release.version()) < 0 && !silenced(release);
    }

    /** Below the JSON's "minimum": this one cannot be turned off, the server may not work with it. */
    private static boolean tooOld(final Release release)
    {
        return release.minimum() != null && compare(installed(), release.minimum()) < 0;
    }

    /** The player pressed "Don't show again" for this very version (the next one is announced again). */
    private static boolean silenced(final Release release)
    {
        return !tooOld(release) && release.version().equals(skipped());
    }

    private static String skipped()
    {
        return MALILIB ? ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.SKIPPED_UPDATE.getStringValue() : skippedNoConfig;
    }

    /** {@code /wavematica skip [version]}: no more notices or pause button for that version. */
    public static void skip(final String version)
    {
        final Release release = latest;
        final String v = version != null && !version.isBlank() ? version : release != null ? release.version() : null;
        if (v == null)
        {
            chatNow(Text.translatable("wavematica.update.skip_unknown").formatted(Formatting.GRAY));
            return;
        }
        if (MALILIB)
        {
            ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.SKIPPED_UPDATE.setValueFromString(v);
            ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.saveFile();
        }
        else
        {
            skippedNoConfig = v;
        }
        chatNow(Text.translatable("wavematica.update.skipped", v).formatted(Formatting.GRAY));
    }

    public static String lastOutcome()
    {
        return lastOutcome;
    }

    /** The version this jar carries, according to the Fabric metadata. */
    public static String installed()
    {
        return FabricLoader.getInstance().getModContainer(Reference.MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("0.0.0");
    }

    private static String minecraftVersion()
    {
        return FabricLoader.getInstance().getModContainer("minecraft")
                .map(c -> c.getMetadata().getVersion().getFriendlyString())
                .orElse("");
    }

    /** The published JSON, or another one for tests ({@code -Dwavematica.update_url=…}). */
    static String updateUrl()
    {
        String url = System.getProperty("wavematica.update_url");
        return url == null || url.isBlank() ? DEFAULT_URL : url;
    }

    /** On joining a server. Blocks nothing: everything runs on another thread. */
    public static void onJoin()
    {
        Object connection = MinecraftClient.getInstance().getNetworkHandler();
        if (connection == null || checkedFor == connection)
        {
            return;
        }
        checkedFor = connection;
        String url = updateUrl();
        CompletableFuture.runAsync(() -> {
            try
            {
                Release release = fetch(url);
                latest = release;
                String have = installed();
                if (compare(have, release.version()) >= 0)
                {
                    return;
                }
                boolean tooOld = tooOld(release);
                MinecraftClient.getInstance().execute(() -> {
                    if (!release.version().equals(announced) && !silenced(release))
                    {
                        announced = release.version();
                        announce(release, tooOld);
                    }
                });
            }
            catch (Exception e)
            {
                // No connection or JSON down: the mod works the same and it does not make a fuss, but
                // the next join tries again instead of taking a whole session of silence as good news.
                checkedFor = null;
                Syncmatica.LOGGER.warn("[WaveMatica] could not check the version: {}", e.toString());
            }
        });
    }

    private static void announce(Release release, boolean tooOld)
    {
        net.minecraft.text.MutableText line = Text.translatable(tooOld ? "wavematica.update.required" : "wavematica.update.available",
                        release.version())
                .formatted(tooOld ? Formatting.RED : Formatting.YELLOW)
                .append(Text.literal(" "))
                .append(Text.translatable("wavematica.update.click")
                        .setStyle(Style.EMPTY.withColor(Formatting.AQUA).withUnderline(true)
                                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wavematica update"))));
        if (!tooOld)
        {
            line.append(Text.literal(" ")).append(Text.translatable("wavematica.update.skip")
                    .setStyle(Style.EMPTY.withColor(Formatting.GRAY).withUnderline(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/wavematica skip " + release.version()))));
        }
        chatNow(line);
        if (release.summary() != null && !release.summary().isBlank())
        {
            chatNow(Text.literal(release.summary()).formatted(Formatting.GRAY));
        }
    }

    /** {@code /wavematica update}: asks for the JSON again and acts on what it says. */
    public static void run()
    {
        if (!DOWNLOADING.compareAndSet(false, true))
        {
            chat(Text.translatable("wavematica.update.busy"));
            return;
        }
        chat(Text.translatable("wavematica.update.checking"));
        String url = updateUrl();
        CompletableFuture.runAsync(() -> {
            Release release;
            try
            {
                release = fetch(url);
                latest = release;
            }
            catch (Exception e)
            {
                Syncmatica.LOGGER.warn("[WaveMatica] could not check the version: {}", e.toString());
                DOWNLOADING.set(false);
                lastOutcome = "check_failed: " + reason(e);
                chat(Text.translatable("wavematica.update.check_failed", reason(e)).formatted(Formatting.RED));
                return;
            }
            if (compare(installed(), release.version()) >= 0)
            {
                DOWNLOADING.set(false);
                lastOutcome = "current";
                chat(Text.translatable("wavematica.update.current", installed()).formatted(Formatting.GREEN));
                return;
            }
            if (release.version().equals(pending))
            {
                DOWNLOADING.set(false);
                lastOutcome = "pending";
                chat(Text.translatable("wavematica.update.pending", pending).formatted(Formatting.GREEN));
                return;
            }
            chat(Text.translatable("wavematica.update.downloading", release.version()));
            install(release);
        });
    }

    /**
     * Leaves the new jar in {@code mods/} and deletes the one running now. Nothing else of the player
     * is touched, and if the hash does not match nothing is installed.
     */
    private static void install(Release release)
    {
        try
        {
            byte[] jar = download(release.url());
            if (release.sha256() == null || !sha256(jar).equalsIgnoreCase(release.sha256().trim()))
            {
                throw new IllegalStateException("the jar's sha256 does not match");
            }
            Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
            Files.createDirectories(mods);
            String name = "wavematica-" + release.version() + "+" + minecraftVersion() + ".jar";
            Path target = mods.resolve(name);
            Path part = mods.resolve(name + ".part");
            Files.write(part, jar);
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            boolean oldGone = OldJars.removeRunning(target);
            if (!oldGone)
            {
                chat(Text.translatable("wavematica.update.remove_old", oldJarName()).formatted(Formatting.GOLD));
            }
            pending = release.version();
            lastOutcome = "installed " + name + (oldGone ? "" : " (old jar still there)");
            chat(Text.translatable("wavematica.update.installed", release.version()).formatted(Formatting.GREEN));
        }
        catch (Exception e)
        {
            Syncmatica.LOGGER.warn("[WaveMatica] could not install the update: {}", e.toString());
            lastOutcome = "failed: " + reason(e);
            chat(Text.translatable("wavematica.update.failed", reason(e)).formatted(Formatting.RED));
        }
        finally
        {
            DOWNLOADING.set(false);
        }
    }

    private static String oldJarName()
    {
        return FabricLoader.getInstance().getModContainer(Reference.MOD_ID)
                .flatMap(c -> c.getOrigin().getPaths().stream().findFirst())
                .map(p -> p.getFileName().toString())
                .orElse("wavematica");
    }

    /** Deletes the {@code wavematica-*.jar.disabled} left in {@code mods/}. Once on start, off the main thread. */
    public static int sweepOldJars()
    {
        return OldJars.sweep();
    }

    private static Release fetch(String url) throws Exception
    {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "WaveMatica/" + installed())
                .GET()
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200)
        {
            throw new IllegalStateException("HTTP " + response.statusCode() + " at " + url);
        }
        String lang = MinecraftClient.getInstance().options.language;
        return parse(response.body(), minecraftVersion(), lang != null && lang.startsWith("es"),
                !url.equals(DEFAULT_URL) && "127.0.0.1".equals(URI.create(url).getHost()));
    }

    private static byte[] download(String url) throws Exception
    {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(2))
                .header("User-Agent", "WaveMatica/" + installed())
                .GET()
                .build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200)
        {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
        return response.body();
    }

    /**
     * The downloaded JSON turned into a {@link Release}. Kept apart from the HTTP so it can be tested.
     *
     * @param localTest the JSON came from a test server on 127.0.0.1: its jar may be plain http there
     */
    public static Release parse(String body, String mcVersion, boolean spanish, boolean localTest)
    {
        JsonElement parsed;
        try
        {
            parsed = JsonParser.parseString(body);
        }
        catch (Exception e)
        {
            throw new IllegalStateException("the versions JSON does not parse");
        }
        if (parsed == null || !parsed.isJsonObject())
        {
            throw new IllegalStateException("the versions JSON does not parse");
        }
        JsonElement entry = parsed.getAsJsonObject().get(mcVersion);
        if (entry == null || !entry.isJsonObject())
        {
            throw new IllegalStateException("no build for Minecraft " + mcVersion);
        }
        JsonObject o = entry.getAsJsonObject();
        String version = str(o, "version");
        String jar = str(o, "url");
        boolean secure = jar != null && (jar.startsWith("https://") || localTest && jar.startsWith("http://127.0.0.1"));
        if (version == null || !secure || str(o, "sha256") == null)
        {
            throw new IllegalStateException("the entry for " + mcVersion + " is incomplete or not https");
        }
        String summary = str(o, spanish ? "summary_es" : "summary_en");
        return new Release(version, jar, str(o, "sha256"), str(o, "minimum"), summary);
    }

    private static String str(JsonObject o, String key)
    {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
    }

    private static String sha256(byte[] data) throws Exception
    {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static String reason(Throwable e)
    {
        Throwable cause = e.getCause() != null && e instanceof java.util.concurrent.CompletionException ? e.getCause() : e;
        String message = cause.getMessage();
        return message == null || message.isBlank() ? cause.getClass().getSimpleName() : message;
    }

    private static void chat(Text line)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> chatNow(line));
    }

    private static void chatNow(Text line)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.inGameHud != null)
        {
            mc.inGameHud.getChatHud().addMessage(line);
        }
    }

    /**
     * Compares "1.2.0" against "1.10.0" by numbers, not as text. What comes after '-' or '+' is
     * ignored, so every release has to move a number.
     */
    public static int compare(String a, String b)
    {
        String[] left = clean(a).split("\\.");
        String[] right = clean(b).split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++)
        {
            int l = part(left, i);
            int r = part(right, i);
            if (l != r)
            {
                return Integer.compare(l, r);
            }
        }
        return 0;
    }

    private static String clean(String version)
    {
        String v = version == null ? "" : version.toLowerCase(Locale.ROOT).trim();
        int cut = v.indexOf('+');
        if (cut >= 0)
        {
            v = v.substring(0, cut);
        }
        cut = v.indexOf('-');
        return cut >= 0 ? v.substring(0, cut) : v;
    }

    private static int part(String[] parts, int i)
    {
        if (i >= parts.length)
        {
            return 0;
        }
        String digits = parts[i].replaceAll("\\D", "");
        try
        {
            return digits.isEmpty() ? 0 : Integer.parseInt(digits);
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }
}
