package banco;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import ch.endte.syncmatica.Context;
import ch.endte.syncmatica.communication.ClientCommunicationManager;
import ch.endte.syncmatica.communication.ExchangeTarget;
import ch.endte.syncmatica.communication.exchange.ShareLitematicExchange;
import ch.endte.syncmatica.data.ServerPlacement;
import ch.endte.syncmatica.litematica.IIDContainer;
import ch.endte.syncmatica.litematica.LitematicManager;
import ch.endte.syncmatica.litematica.gui.GuiSyncmaticaServerPlacementList;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.data.SchematicHolder;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.util.math.BlockPos;

/**
 * Test driver: joins the local server and runs one script (BANCO_GUION), writing OK/FAIL lines to BANCO_OUT.
 * Works with the original Syncmatica and with WaveMatica (WaveMatica-only calls go through reflection).
 */
public class Banco implements ClientModInitializer
{
    private record Step(String name, int timeoutTicks, BooleanSupplier body) { }

    private static final String ADDRESS = "127.0.0.1:25599";
    private final List<Step> steps = new ArrayList<>();
    private int index = 0;
    private int ticksInStep = 0;
    private int sleep = 0;
    private Path out;
    private boolean finished = false;
    private BlockPos home;
    private Class<?> wave;

    @Override
    public void onInitializeClient()
    {
        final String script = System.getenv("BANCO_GUION");
        if (script == null)
        {
            return;
        }
        out = Path.of(System.getenv("BANCO_OUT"));
        try
        {
            wave = Class.forName("ch.endte.syncmatica.wavematica.WaveMatica");
        }
        catch (ClassNotFoundException e)
        {
            wave = null;
        }
        log("INFO start " + script + " wavematica=" + (wave != null));
        switch (script)
        {
            case "viejo1" -> viejo1();
            case "nuevo1" -> nuevo1();
            case "nuevo2" -> nuevo2();
            case "viejo2" -> viejo2();
            case "foto" -> foto();
            default -> log("FAIL unknown script " + script);
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    // ---------------------------------------------------------------- scripts

    private void viejo1()
    {
        joined();
        add("share bedbot", 600, () -> share("bedbot.litematic", "bedbot", 3));
        add("bedbot listed and shown", 600, () -> placement("bedbot") != null && lm().isRendered(placement("bedbot")));
        tripAndReconnect("bedbot");
    }

    private void nuevo1()
    {
        joined();
        add("bedbot listed", 600, () -> placement("bedbot") != null);
        check("bedbot not on disk yet", () -> !ctx().getFileStorage().getLocalState(placement("bedbot")).isLocalFileReady());
        add("load bedbot", 1, () -> { load(placement("bedbot")); return true; });
        add("bedbot shown after load", 600, () -> lm().isRendered(placement("bedbot")) && inLitematica(placement("bedbot")));
        check("no schematics/sync folder", () -> !Files.exists(schem().resolve("sync")));
        check("nothing new in schematics/", () -> listSchem().isEmpty());
        check("file sits in config/wavematica/cache", () -> Files.isRegularFile(gameDir().resolve("config/wavematica/cache/" + placement("bedbot").getHash() + ".litematic")));
        tripAndReconnect("bedbot");
        add("open the WaveMatica screen", 1, () -> { mc().setScreen(new GuiSyncmaticaServerPlacementList()); return true; });
        sleep(40);
        add("close the screen", 1, () -> { mc().setScreen(null); return true; });
        add("open folder button", 1, () -> { callWave("openSchematicsFolder"); return true; });
        check("download enabled (no own copy yet)", () -> !(boolean) callWave("hasOwnCopy", placement("bedbot")));
        add("press Download", 1, () -> { callWave("saveCopy", placement("bedbot")); return true; });
        add("schematics/bedbot.litematic appears", 200, () -> Files.isRegularFile(schem().resolve("bedbot.litematic")));
        check("download now disabled", () -> (boolean) callWave("hasOwnCopy", placement("bedbot")));
        add("press Download again", 1, () -> { callWave("saveCopy", placement("bedbot")); return true; });
        sleep(40);
        check("no duplicate copy", () -> listSchem().equals(List.of("bedbot.litematic")));
        add("share sweeper from WaveMatica", 600, () -> {
            copyIn("19x19C_Sweeper.litematic");
            return share("19x19C_Sweeper.litematic", "sweeper", 30);
        });
        add("sweeper listed and shown", 600, () -> placement("sweeper") != null && lm().isRendered(placement("sweeper")));
        check("still no schematics/sync", () -> !Files.exists(schem().resolve("sync")));
    }

    private void nuevo2()
    {
        // schematics/ already holds a copy of bedbot under another name: nothing must be downloaded
        joined();
        add("bedbot listed", 600, () -> placement("bedbot") != null);
        add("index finished", 400, () -> !isScanning());
        check("bedbot found locally before loading", () -> ctx().getFileStorage().getLocalState(placement("bedbot")).isLocalFileReady());
        add("load bedbot", 1, () -> { load(placement("bedbot")); return true; });
        add("bedbot shown", 200, () -> lm().isRendered(placement("bedbot")) && inLitematica(placement("bedbot")));
        check("shown from schematics/mi copia.litematic", () -> {
            final File f = lm().schematicFromSyncmatic(placement("bedbot")).getSchematicFile();
            log("INFO bedbot file = " + f);
            return f != null && f.getName().equals("mi copia.litematic");
        });
        check("nothing downloaded to the cache", () -> {
            final Path cache = gameDir().resolve("config/wavematica/cache");
            try (Stream<Path> s = Files.exists(cache) ? Files.list(cache) : Stream.empty())
            {
                return s.findAny().isEmpty();
            }
            catch (Exception e)
            {
                return false;
            }
        });
        check("no schematics/sync folder", () -> !Files.exists(schem().resolve("sync")));
    }

    private void viejo2()
    {
        // the original Syncmatica must see and load what WaveMatica shared
        joined();
        add("sweeper listed", 600, () -> placement("sweeper") != null);
        add("load sweeper (original client)", 1, () -> { load(placement("sweeper")); return true; });
        add("sweeper shown", 600, () -> lm().isRendered(placement("sweeper")) && inLitematica(placement("sweeper")));
    }

    private void foto()
    {
        joined();
        add("open the WaveMatica screen", 1, () -> { mc().setScreen(new GuiSyncmaticaServerPlacementList()); return true; });
        sleep(60);
        add("screenshot", 1, () -> {
            net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(mc().runDirectory, "wavematica.png", mc().getFramebuffer(), t -> log("INFO " + t.getString()));
            return true;
        });
        sleep(20);
    }

    // ---------------------------------------------------------------- shared pieces

    private void joined()
    {
        add("join server + syncmatica handshake", 2400, () -> mc().world != null && mc().player != null && ctx() != null);
        add("remember position", 1, () -> { home = mc().player.getBlockPos(); log("INFO home " + home.toShortString()); return true; });
    }

    private void tripAndReconnect(final String name)
    {
        add("go to the nether", 1, () -> { cmd("execute in minecraft:the_nether run tp @s 0 100 0"); return true; });
        add("in the nether", 400, () -> dim().equals("minecraft:the_nether"));
        sleep(60);
        add("back to the overworld", 1, () -> { cmd("execute in minecraft:overworld run tp @s " + home.getX() + " " + home.getY() + " " + home.getZ()); return true; });
        add("in the overworld", 400, () -> dim().equals("minecraft:overworld"));
        sleep(100);
        check(name + " still shown after the nether trip", () -> lm().isRendered(placement(name)) && inLitematica(placement(name)));
        check(name + " shown exactly once in Litematica", () -> countInLitematica(placement(name)) == 1);
        add("disconnect", 1, () -> { mc().world.disconnect(); mc().disconnect(); return true; });
        sleep(40);
        add("reconnect", 1, () -> {
            ConnectScreen.connect(new TitleScreen(), mc(), ServerAddress.parse(ADDRESS),
                    new ServerInfo("banco", ADDRESS, ServerInfo.ServerType.OTHER), false, null);
            return true;
        });
        add("joined again", 2400, () -> mc().world != null && mc().player != null && ctx() != null && placement(name) != null);
        sleep(100);
        check(name + " shown again after reconnecting", () -> lm().isRendered(placement(name)) && inLitematica(placement(name)));
        check(name + " shown exactly once after reconnecting", () -> countInLitematica(placement(name)) == 1);
    }

    private boolean share(final String file, final String name, final int offset)
    {
        final LitematicaSchematic s = SchematicHolder.getInstance().getOrLoad(schem().resolve(file).toFile());
        if (s == null)
        {
            log("INFO could not load " + file);
            return false;
        }
        final SchematicPlacement sp = SchematicPlacement.createFor(s, home.add(offset, 0, 0), name, true, true);
        DataManager.getSchematicPlacementManager().addSchematicPlacement(sp, false);
        final Context con = ctx();
        final ExchangeTarget server = ((ClientCommunicationManager) con.getCommunicationManager()).getServer();
        con.getCommunicationManager().startExchange(new ShareLitematicExchange(sp, server, con));
        return true;
    }

    private void load(final ServerPlacement p)
    {
        if (wave != null)
        {
            callWave("load", p);
            return;
        }
        // what the original "Download" / "Load" buttons do
        final Context con = ctx();
        if (con.getFileStorage().getLocalState(p).isLocalFileReady())
        {
            lm().renderSyncmatic(p);
        }
        else
        {
            try
            {
                con.getCommunicationManager().download(p, ((ClientCommunicationManager) con.getCommunicationManager()).getServer());
            }
            catch (Exception e)
            {
                log("INFO download failed to start: " + e);
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private static MinecraftClient mc()
    {
        return MinecraftClient.getInstance();
    }

    private static LitematicManager lm()
    {
        return LitematicManager.getInstance();
    }

    private static Context ctx()
    {
        final Context c = lm().getActiveContext();
        return c != null && c.isStarted() ? c : null;
    }

    private static ServerPlacement placement(final String name)
    {
        final Context c = ctx();
        if (c == null)
        {
            return null;
        }
        return c.getSyncmaticManager().getAll().stream().filter(p -> p.getName().equals(name)).findFirst().orElse(null);
    }

    private static int countInLitematica(final ServerPlacement p)
    {
        if (p == null)
        {
            return 0;
        }
        final UUID id = p.getId();
        return (int) DataManager.getSchematicPlacementManager().getAllSchematicsPlacements().stream()
                .filter(sp -> id.equals(((IIDContainer) sp).syncmatica$getServerId())).count();
    }

    private static boolean inLitematica(final ServerPlacement p)
    {
        if (p == null)
        {
            return false;
        }
        final SchematicPlacement sp = lm().schematicFromSyncmatic(p);
        return sp != null && DataManager.getSchematicPlacementManager().getAllSchematicsPlacements().contains(sp);
    }

    private static String dim()
    {
        return mc().world == null ? "" : mc().world.getRegistryKey().getValue().toString();
    }

    private static void cmd(final String c)
    {
        mc().player.networkHandler.sendChatCommand(c);
    }

    private static Path gameDir()
    {
        return mc().runDirectory.toPath().toAbsolutePath().normalize();
    }

    private static Path schem()
    {
        return gameDir().resolve("schematics");
    }

    private static List<String> listSchem()
    {
        try (Stream<Path> s = Files.exists(schem()) ? Files.list(schem()) : Stream.empty())
        {
            return s.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).sorted().toList();
        }
        catch (Exception e)
        {
            return List.of("?");
        }
    }

    private static void copyIn(final String file)
    {
        try
        {
            final Path src = Path.of(System.getenv("BANCO_SCHEMS")).resolve(file);
            Files.copy(src, schem().resolve(file), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private boolean isScanning()
    {
        if (wave == null)
        {
            return false;
        }
        try
        {
            final Class<?> idx = Class.forName("ch.endte.syncmatica.wavematica.SchematicIndex");
            final Object inst = idx.getMethod("get").invoke(null);
            return (boolean) idx.getMethod("isScanning").invoke(inst);
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private Object callWave(final String method, final Object... args)
    {
        if (wave == null)
        {
            throw new IllegalStateException("not WaveMatica");
        }
        try
        {
            for (final Method m : wave.getMethods())
            {
                if (m.getName().equals(method) && m.getParameterCount() == args.length)
                {
                    return m.invoke(null, args);
                }
            }
            throw new NoSuchMethodException(method);
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private void add(final String name, final int timeout, final BooleanSupplier body)
    {
        steps.add(new Step(name, timeout, body));
    }

    private void check(final String name, final BooleanSupplier body)
    {
        steps.add(new Step("CHECK " + name, -1, body));
    }

    private void sleep(final int ticks)
    {
        steps.add(new Step("SLEEP " + ticks, -2, () -> true));
    }

    private void tick(final MinecraftClient client)
    {
        if (finished)
        {
            return;
        }
        if (sleep > 0)
        {
            sleep--;
            return;
        }
        if (index >= steps.size())
        {
            finish();
            return;
        }
        final Step step = steps.get(index);
        if (step.timeoutTicks == -2)
        {
            sleep = Integer.parseInt(step.name.substring(6));
            index++;
            return;
        }
        boolean ok;
        try
        {
            ok = step.body.getAsBoolean();
        }
        catch (Throwable t)
        {
            ok = false;
            if (step.timeoutTicks == -1 || ticksInStep + 1 >= Math.max(step.timeoutTicks, 1))
            {
                log("INFO " + step.name + " threw " + t);
            }
        }
        ticksInStep++;
        if (ok)
        {
            log("OK   " + step.name + (step.timeoutTicks > 1 ? " (" + ticksInStep + " ticks)" : ""));
            index++;
            ticksInStep = 0;
        }
        else if (step.timeoutTicks == -1)
        {
            log("FAIL " + step.name);
            index++;
            ticksInStep = 0;
        }
        else if (ticksInStep >= step.timeoutTicks)
        {
            log("FAIL " + step.name + " (timed out)");
            if (step.name.startsWith("join") || step.name.startsWith("joined"))
            {
                finish();
                return;
            }
            index++;
            ticksInStep = 0;
        }
    }

    private void finish()
    {
        finished = true;
        log("END");
        mc().scheduleStop();
    }

    private void log(final String line)
    {
        try
        {
            Files.writeString(out, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (Exception ignored) { }
        System.out.println("[BANCO] " + line);
    }
}
