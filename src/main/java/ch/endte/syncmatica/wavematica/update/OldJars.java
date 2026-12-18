package ch.endte.syncmatica.wavematica.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.FabricLoader;
import ch.endte.syncmatica.Reference;
import ch.endte.syncmatica.Syncmatica;

/**
 * Old WaveMatica jars out of {@code mods/}, so updating does not leave a pile behind.
 *
 * <p>Same file as WaveChat's and WaveMap's {@code client/update/OldJars}: the running jar is deleted
 * once the new one is in place, and on start any {@code wavematica*.jar.disabled} an earlier hand
 * update left (this version or older) is swept. The mod id is still {@code syncmatica}, so the sweep
 * opens only files named {@code wavematica*}: a plain Syncmatica someone parked is never touched.
 */
final class OldJars {
	private OldJars() {}

	/** File name prefixes worth opening: the sweep never reads the other mods' jars. */
	private static final List<String> PREFIXES = List.of("wavematica");
	/** Mod ids that count as "an old me". */
	private static final Set<String> IDS = Set.of(Reference.MOD_ID);

	/**
	 * Deletes the jar that is running, now that {@code installed} is in {@code mods/}. On Linux and
	 * macOS it goes at once (the game keeps reading it through the open file). On Windows the game
	 * holds it locked: a hidden PowerShell waits for this game to close and deletes it then.
	 *
	 * @return true when it is gone or will be once the game closes; false means the player has to
	 *         delete it by hand
	 */
	static boolean removeRunning(Path installed) {
		Path current = FabricLoader.getInstance().getModContainer(Reference.MOD_ID)
				.flatMap(c -> c.getOrigin().getPaths().stream().findFirst())
				.orElse(null);
		if (current == null || !Files.isRegularFile(current)
				|| current.toAbsolutePath().equals(installed.toAbsolutePath())) {
			return true;
		}
		try {
			Files.delete(current);
			Syncmatica.LOGGER.info("[WaveMatica] old jar deleted: {}", current.getFileName());
			return true;
		} catch (Exception e) {
			Syncmatica.LOGGER.info("[WaveMatica] old jar locked ({}), deleting it when the game closes", e.toString());
		}
		return deleteAfterExit(current);
	}

	/**
	 * Windows only: deletes {@code file} once this process is gone. Tries for 30 s after that in case
	 * the antivirus or the launcher still hold it for a moment.
	 */
	private static boolean deleteAfterExit(Path file) {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
			return false;
		}
		String path = file.toAbsolutePath().toString().replace("'", "''");
		String script = "Wait-Process -Id " + ProcessHandle.current().pid() + " -ErrorAction SilentlyContinue; "
				+ "for ($i = 0; $i -lt 30; $i++) { try { Remove-Item -LiteralPath '" + path
				+ "' -Force -ErrorAction Stop; break } catch { Start-Sleep -Seconds 1 } }";
		try {
			new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
					"-WindowStyle", "Hidden", "-Command", script)
					.redirectOutput(ProcessBuilder.Redirect.DISCARD)
					.redirectError(ProcessBuilder.Redirect.DISCARD)
					.start();
			return true;
		} catch (Exception e) {
			Syncmatica.LOGGER.warn("[WaveMatica] could not schedule deleting {}: {}", file.getFileName(), e.toString());
			return false;
		}
	}

	/**
	 * Deletes the {@code *.jar.disabled} in {@code mods/} that are this mod at the running version or
	 * older. A newer one is left alone (someone went back on purpose), and so is anything that is not
	 * this mod, or is named another way ({@code .disabled-por-x} and such are hand-made backups).
	 *
	 * @return how many it deleted
	 */
	static int sweep() {
		Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
		if (!Files.isDirectory(mods)) {
			return 0;
		}
		String running = VersionCheck.installed();
		int deleted = 0;
		try (Stream<Path> files = Files.list(mods)) {
			for (Path file : files.toList()) {
				String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
				if (!name.endsWith(".jar.disabled") || PREFIXES.stream().noneMatch(name::startsWith)
						|| !Files.isRegularFile(file)) {
					continue;
				}
				String[] mod = readMod(file);
				if (mod == null || !IDS.contains(mod[0]) || VersionCheck.compare(mod[1], running) > 0) {
					continue;
				}
				try {
					Files.delete(file);
					deleted++;
					Syncmatica.LOGGER.info("[WaveMatica] deleted a jar left by an earlier update: {}", file.getFileName());
				} catch (Exception e) {
					Syncmatica.LOGGER.warn("[WaveMatica] could not delete {}: {}", file.getFileName(), e.toString());
				}
			}
		} catch (Exception e) {
			Syncmatica.LOGGER.warn("[WaveMatica] could not look for old jars: {}", e.toString());
		}
		return deleted;
	}

	/** {id, version} from the jar's fabric.mod.json, or null if it is not a Fabric mod. */
	private static String[] readMod(Path jar) {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry entry = zip.getEntry("fabric.mod.json");
			if (entry == null) {
				return null;
			}
			try (var reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
				JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
				return new String[] {json.get("id").getAsString(), json.get("version").getAsString()};
			}
		} catch (Exception e) {
			return null;
		}
	}
}
