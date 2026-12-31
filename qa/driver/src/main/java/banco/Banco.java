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
import ch.endte.syncmatica.litematica.gui.IGuiBase;
import ch.endte.syncmatica.wavematica.items.GuiItemVerifier;
import ch.endte.syncmatica.wavematica.items.ItemVerifier;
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

    private static final String ADDRESS = "127.0.0.1:" + System.getenv().getOrDefault("BANCO_PUERTO", "25599");
    private final List<Step> steps = new ArrayList<>();
    private int index = 0;
    private int ticksInStep = 0;
    private int sleep = 0;
    private Path out;
    private boolean finished = false;
    private boolean hidden = false;
    private BlockPos home;
    private Class<?> wave;
    private final List<String> chat = new java.util.concurrent.CopyOnWriteArrayList<>();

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
            case "actualizar" -> actualizar();
            case "materiales" -> materiales();
            case "sinmankelist" -> sinMankeList();
            case "cerrado" -> cerrado();
            case "doble" -> doble();
            case "items" -> new Items().items();
            case "itemssinservux" -> new Items().itemsSinServux();
            case "itemslocal" -> new Items().itemsLocal();
            case "extras" -> new Items().extras(true, false);
            case "extraslocal" -> new Items().extras(false, true);
            case "extrassinservux" -> new Items().extras(false, false);
            case "agua" -> new Agua().agua();
            case "silenciar" -> silenciar();
            case "hud" -> hud();
            case "menu" -> menu();
            case "seleccion" -> new Agua().seleccion();
            case "shapes" -> shapes();
            case "sinmod" -> sinMod();
            default -> log("FAIL unknown script " + script);
        }
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((msg, overlay) -> chat.add(msg.getString()));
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
        add("open folder button", 1, () -> { if (System.getenv("BANCO_OCULTO") == null) { callWave("openSchematicsFolder"); } return true; });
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

    /**
     * 1.3: the "Open schematics folder" button in Litematica's main menu, and the updater against a
     * local JSON (BANCO_UPDATE_URL, served on 127.0.0.1 by correr-actualizar.sh) that offers 9.9.9.
     */
    private void actualizar()
    {
        final String url = System.getenv("BANCO_UPDATE_URL");
        if (url != null)
        {
            System.setProperty("wavematica.update_url", url);
        }
        final Path mods = gameDir().resolve("mods");
        check("sweep deleted the old wavematica .disabled", () -> !Files.exists(mods.resolve("wavematica-1.2.0+1.21.jar.disabled")));
        check("sweep left the plain syncmatica .disabled", () -> Files.exists(mods.resolve("syncmatica-sakura.jar.disabled")));
        joined();
        add("open Litematica's main menu", 1, () -> { mc().setScreen(new fi.dy.masa.litematica.gui.GuiMainMenu()); return true; });
        sleep(20);
        check("folder button in the main menu", () -> menuLabels().stream().anyMatch(l -> l.equals("Open schematics folder")));
        shot("menu-litematica");
        add("close the menu", 1, () -> { mc().setScreen(null); return true; });
        add("update announced in chat", 400, () -> hudChat().stream().anyMatch(l -> l.contains("WaveMatica 9.9.9 is out")));
        check("pause button offered", () -> (boolean) callUpdate("updateAvailable"));
        add("open the pause menu", 1, () -> { mc().setScreen(new net.minecraft.client.gui.screen.GameMenuScreen(true)); return true; });
        sleep(10);
        check("Update WaveMatica button in the pause menu", () -> mc().currentScreen.children().stream().anyMatch(e ->
                e instanceof net.minecraft.client.gui.widget.ButtonWidget b && b.getMessage().getString().equals("Update WaveMatica")));
        shot("pausa");
        add("press it", 1, () -> press("Update WaveMatica"));
        add("installed", 600, () -> String.valueOf(callUpdate("lastOutcome")).startsWith("installed"));
        check("new jar in mods/", () -> Files.isRegularFile(mods.resolve("wavematica-9.9.9+1.21.jar")));
        check("running jar deleted", () -> !Files.exists(mods.resolve("wavematica-" + callUpdate("installed") + "+1.21.jar")));
        check("no .disabled left behind", () -> {
            try (Stream<Path> s = Files.list(mods))
            {
                return s.noneMatch(f -> f.getFileName().toString().startsWith("wavematica") && f.getFileName().toString().endsWith(".disabled"));
            }
            catch (Exception e)
            {
                return false;
            }
        });
        add("/wavematica update again: nothing new", 1, () -> { mc().setScreen(null); callUpdate("run"); return true; });
        add("second press: already downloaded, restart", 400, () -> String.valueOf(callUpdate("lastOutcome")).equals("pending"));
        check("says so in chat", () -> hudChat().stream().anyMatch(l -> l.contains("already downloaded")));
    }

    /** 1.4: "Don't show again" on the update notice. BANCO_FASE 1 = press it, 2 = after a restart, 3 = a JSON whose minimum is above us. */
    private void silenciar()
    {
        System.setProperty("wavematica.update_url", System.getenv("BANCO_UPDATE_URL"));
        final String fase = System.getenv("BANCO_FASE");
        final Path json = gameDir().resolve("config/wavematica/wavematica.json");
        joined();
        if ("1".equals(fase))
        {
            add("update announced in chat", 400, () -> hudChat().stream().anyMatch(l -> l.contains("WaveMatica 9.9.9 is out")));
            check("with [Don't show again] on the same line", () -> hudChat().stream().anyMatch(l -> l.contains("9.9.9 is out") && l.contains("[Don't show again]")));
            check("pause button offered before", () -> (boolean) callUpdate("updateAvailable"));
            add("click [Don't show again]", 1, () -> {
                final String command = clickCommand("/wavematica skip");
                log("INFO the link runs " + command);
                if (command == null) return false;
                mc().player.networkHandler.sendChatCommand(command.substring(1));
                return true;
            });
            add("it says so", 100, () -> hudChat().stream().anyMatch(l -> l.contains("no more notices about WaveMatica 9.9.9")));
            check("no pause button now", () -> !(boolean) callUpdate("updateAvailable"));
            add("open the pause menu", 1, () -> { mc().setScreen(new net.minecraft.client.gui.screen.GameMenuScreen(true)); return true; });
            sleep(10);
            check("no Update WaveMatica button", () -> mc().currentScreen.children().stream().noneMatch(e ->
                    e instanceof net.minecraft.client.gui.widget.ButtonWidget b && b.getMessage().getString().equals("Update WaveMatica")));
            shot("s1-pausa-sin-boton");
            add("close", 1, () -> { mc().setScreen(null); return true; });
            check("kept in wavematica.json", () -> {
                try { return Files.readString(json).contains("\"skippedUpdate\": \"9.9.9\""); } catch (Exception e) { return false; }
            });
        }
        else if ("2".equals(fase))
        {
            add("the check ran", 400, () -> callUpdate("installed") != null && latestVersion() != null);
            sleep(100);
            check("after a restart: no notice", () -> hudChat().stream().noneMatch(l -> l.contains("9.9.9")));
            check("after a restart: no pause button", () -> !(boolean) callUpdate("updateAvailable"));
        }
        else
        {
            add("too old: announced anyway", 400, () -> hudChat().stream().anyMatch(l -> l.contains("too old")));
            check("too old: no [Don't show again]", () -> hudChat().stream().noneMatch(l -> l.contains("[Don't show again]")));
            check("too old: pause button offered", () -> (boolean) callUpdate("updateAvailable"));
            shot("s3-demasiado-vieja");
        }
    }

    private static String latestVersion()
    {
        try
        {
            final java.lang.reflect.Field f = Class.forName("ch.endte.syncmatica.wavematica.update.VersionCheck").getDeclaredField("latest");
            f.setAccessible(true);
            final Object r = f.get(null);
            return r == null ? null : String.valueOf(r.getClass().getMethod("version").invoke(r));
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /** The command behind the first clickable piece of chat whose command starts like this, as a click would run it. */
    private static String clickCommand(final String start)
    {
        try
        {
            final java.lang.reflect.Field f = net.minecraft.client.gui.hud.ChatHud.class.getDeclaredField("messages");
            f.setAccessible(true);
            for (final Object l : (List<?>) f.get(mc().inGameHud.getChatHud()))
            {
                final var found = ((net.minecraft.client.gui.hud.ChatHudLine) l).content().visit((style, text) -> {
                    final var ev = style.getClickEvent();
                    return ev != null && ev.getValue().startsWith(start) ? java.util.Optional.of(ev.getValue()) : java.util.Optional.empty();
                }, net.minecraft.text.Style.EMPTY);
                if (found.isPresent()) return found.get();
            }
        }
        catch (Exception e)
        {
            return null;
        }
        return null;
    }

    private static Object callUpdate(final String method)
    {
        try
        {
            return Class.forName("ch.endte.syncmatica.wavematica.update.VersionCheck").getMethod(method).invoke(null);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /** What the chat HUD shows (local lines too: GAME events only see what the server sends). */
    private static List<String> hudChat()
    {
        try
        {
            final java.lang.reflect.Field f = net.minecraft.client.gui.hud.ChatHud.class.getDeclaredField("messages");
            f.setAccessible(true);
            return ((List<?>) f.get(mc().inGameHud.getChatHud())).stream()
                    .map(l -> ((net.minecraft.client.gui.hud.ChatHudLine) l).content().getString()).toList();
        }
        catch (Exception e)
        {
            return List.of();
        }
    }

    private List<String> menuLabels()
    {
        final List<String> out = new ArrayList<>();
        try
        {
            final java.lang.reflect.Field f = fi.dy.masa.malilib.gui.button.ButtonBase.class.getDeclaredField("displayString");
            f.setAccessible(true);
            for (final Object b : ((IGuiBase) mc().currentScreen).getButtons())
            {
                out.add(((String) f.get(b)).replaceAll("\u00a7.", ""));
            }
        }
        catch (Exception e)
        {
            log("INFO menu labels: " + e);
        }
        log("INFO main menu buttons: " + out);
        return out;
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

    private void materiales()
    {
        // WaveMatica's Materials button against a server with MankeList (and the ORIGINAL Syncmatica, like the smp)
        joined();
        add("share deco", 600, () -> {
            copyIn("deco.litematic");
            return share("deco.litematic", "deco", 5);
        });
        add("deco listed", 600, () -> placement("deco") != null);
        add("server offers /ml open", 400, () -> (boolean) callWave("serverHasMaterialLists"));
        add("open the WaveMatica screen", 1, () -> { mc().setScreen(new GuiSyncmaticaServerPlacementList()); return true; });
        sleep(40);
        shot("1-lista");
        add("press Materials", 1, () -> { callWave("openMaterials", placement("deco")); return true; });
        add("checklist screen opens", 400, () -> screenIs("ChecklistScreen"));
        check("focused list is the one of deco", () -> {
            log("INFO focused list = " + listName());
            return listName() != null && listName().startsWith("deco");
        });
        sleep(40);
        shot("2-checklist");
        add("press the first check", 1, () -> press("✔"));
        add("one material checked", 200, () -> countEntries("done", true) == 1);
        add("press Claim", 1, () -> press("Claim"));
        add("one click, still in the checklist", 200, () -> screenIs("ChecklistScreen") && claimedBy(mc().getSession().getUsername()) == 2);
        sleep(20);
        shot("3-checklist-marcada");
        add("close", 1, () -> { mc().setScreen(null); return true; });
        add("press Materials again", 1, () -> { callWave("openMaterials", placement("deco")); return true; });
        add("checklist opens again", 400, () -> screenIs("ChecklistScreen"));
        check("same list, progress kept", () -> listCount() == 1 && countEntries("done", true) == 1);
        add("close again", 1, () -> { mc().setScreen(null); return true; });
        add("Litematica menu: Material Lists available", 200, () -> (boolean) callWave("materialListsAvailable"));
        add("open Litematica's main menu", 1, () -> { mc().setScreen(new fi.dy.masa.litematica.gui.GuiMainMenu()); return true; });
        sleep(20);
        shot("0-menu-litematica");
        add("press Material Lists", 1, () -> {
            new ch.endte.syncmatica.litematica.gui.ButtonListenerChangeMenu(
                    ch.endte.syncmatica.litematica.gui.MainMenuButtonType.MATERIAL_GATHERINGS, mc().currentScreen)
                    .actionPerformedWithButton(null, 0);
            return true;
        });
        add("MankeList's menu opens from Litematica's", 200, () -> screenIs("MenuScreen"));
        add("close from the menu", 1, () -> { mc().setScreen(null); return true; });
        add("/ml open by name", 1, () -> { cmd("ml open deco"); return true; });
        add("checklist opens by name", 400, () -> screenIs("ChecklistScreen"));
        add("filter: pending", 1, () -> press("Show: all"));
        sleep(10);
        shot("4-pendientes");
        add("close at the end", 1, () -> { mc().setScreen(null); return true; });
    }

    /** 1.4.3: materialListHud in the WaveMatica tab and MankeList's J key are the same switch. */
    private void click(final int slot, final int button, final net.minecraft.screen.slot.SlotActionType type)
    {
        mc().interactionManager.clickSlot(mc().player.currentScreenHandler.syncId, slot, button, type, mc().player);
    }

    private String slotName(final int slot)
    {
        return mc().player.currentScreenHandler.slots.size() < 45 ? "" : mc().player.currentScreenHandler.getSlot(slot).getStack().getName().getString();
    }

    private boolean chestOpen()
    {
        return mc().currentScreen instanceof net.minecraft.client.gui.screen.ingame.GenericContainerScreen && !slotName(44).equals("Air");
    }

    private boolean nothingTaken()
    {
        return mc().player.currentScreenHandler.getCursorStack().isEmpty() && mc().player.getInventory().isEmpty();
    }

    /** ShapeBoard's chest menu, and a material shared with the player of sinMod(). */
    private void shapes()
    {
        joined();
        add("empty hands", 1, () -> { cmd("clear @s"); return true; });
        add("a zone with numbers", 1, () -> {
            final int x = home.getX(), z = home.getZ();
            cmd("shapeboard createbox pit " + (x - 20) + " -63 " + (z - 20) + " " + (x + 20) + " -61 " + (z + 20));
            cmd("shapeboard rename pit The Pit");
            cmd("shapeboard createbox far 1000 -63 1000 1040 -61 1040");
            cmd("scoreboard players set Nuevo pit_break 1234");
            cmd("scoreboard players set Ana pit_break 5000");
            cmd("shapeboard range pit -63 -61");
            cmd("shapeboard scan pit");
            return true;
        });
        add("scan done", 600, () -> said("progress —"));
        sleep(40);
        add("plain /shapeboard", 1, () -> { cmd("shapeboard"); return true; });
        add("the menu opens", 100, this::chestOpen);
        check("my zone first", () -> slotName(0).equals("The Pit"));
        check("my numbers and rank", () -> mc().player.currentScreenHandler.getSlot(0).getStack().get(net.minecraft.component.DataComponentTypes.LORE).lines().toString().matches("(?s).*1[.,]234 \\(#2\\).*"));
        sleep(5);
        shot("s1-menu");
        add("take with a click", 1, () -> { click(36, 0, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        sleep(10);
        check("nothing taken", this::nothingTaken);
        add("shift click", 1, () -> { click(36, 0, net.minecraft.screen.slot.SlotActionType.QUICK_MOVE); return true; });
        sleep(10);
        check("nothing taken by shift", this::nothingTaken);
        add("number key", 1, () -> { click(36, 2, net.minecraft.screen.slot.SlotActionType.SWAP); return true; });
        sleep(10);
        check("nothing taken by number", this::nothingTaken);
        add("throw", 1, () -> { click(36, 1, net.minecraft.screen.slot.SlotActionType.THROW); return true; });
        sleep(10);
        check("nothing thrown", () -> nothingTaken() && slotName(36).equals("How it works") && mc().world.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, mc().player.getBoundingBox().expand(20), e -> true).isEmpty());
        add("sidebar off", 1, () -> { click(38, 0, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        add("it says so", 60, () -> slotName(38).equals("Sidebar: off") && said("Sidebar hidden"));
        add("sidebar on", 1, () -> { click(38, 0, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        add("it says on", 60, () -> slotName(38).equals("Sidebar: on"));
        add("next view", 1, () -> { click(40, 0, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        add("blocks broken", 60, () -> slotName(40).equals("Showing: blocks broken"));
        add("next view again", 1, () -> { click(40, 0, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        add("blocks placed", 60, () -> slotName(40).equals("Showing: blocks placed"));
        add("messages off", 1, () -> { click(42, 0, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        add("messages say off", 60, () -> slotName(42).equals("Zone messages: off"));
        shot("s2-menu");
        add("back to normal", 1, () -> { cmd("shapeboard view reset"); cmd("shapeboard quiet off"); chat.clear(); return true; });
        add("open the zone", 1, () -> { click(0, 0, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        add("closed, with its top", 60, () -> mc().currentScreen == null && said("#1 Ana"));
        add("again", 1, () -> { cmd("shapeboard menu"); return true; });
        add("the menu is back", 60, this::chestOpen);
        add("right click", 1, () -> { chat.clear(); click(0, 1, net.minecraft.screen.slot.SlotActionType.PICKUP); return true; });
        add("its progress", 60, () -> said("Left to dig"));
        // half of a material, for the other player
        add("share deco", 600, () -> { copyIn("deco.litematic"); return share("deco.litematic", "deco", 5); });
        add("deco listed", 600, () -> placement("deco") != null);
        add("make the list", 1, () -> { cmd("ml open deco"); return true; });
        add("checklist", 400, () -> screenIs("ChecklistScreen"));
        add("close it", 1, () -> { mc().setScreen(null); return true; });
        add("take one of the first", 1, () -> { cmd("ml take 1 " + firstMaterial()); return true; });
        add("the rest is free", 100, () -> said("is farming 1 of") && said("still free"));
    }

    private static String firstMaterial()
    {
        String best = "";
        int most = 0;
        for (final Object e : (List<?>) get(((List<?>) client("lists")).get(0), "entries"))
        {
            if ((Integer) get(e, "count") > most) { most = (Integer) get(e, "count"); best = (String) get(e, "id"); }
        }
        return best.replace("minecraft:", "");
    }

    /** Somebody without MankeList and without op, after shapes(). BANCO_MATERIAL is the one that was shared. */
    private void sinMod()
    {
        final String mat = System.getenv("BANCO_MATERIAL");
        joined();
        add("plain /ml", 1, () -> { cmd("ml"); return true; });
        add("the menu, in chat", 100, () -> said("What we are building") && said("[Take some]") && said("[My materials]"));
        sleep(10);
        shot("n1-menu-chat");
        add("take the rest", 1, () -> { cmd("ml take all " + mat); return true; });
        add("shared", 100, () -> said("Viejo is farming"));
        add("my progress", 1, () -> { cmd("ml have 2 " + mat); return true; });
        add("mine", 60, () -> { cmd("ml mine"); return true; });
        add("only my part", 100, () -> said(": 2 of "));
        add("give mine back", 1, () -> { chat.clear(); cmd("ml unclaim " + mat); return true; });
        add("mine is free", 100, () -> said("up for grabs again (Viejo unclaimed it)"));
        add("not the other one's", 1, () -> { cmd("ml unclaim " + mat); return true; });
        add("refused", 100, () -> said("is claimed by Nuevo"));
        add("take again", 1, () -> { cmd("ml claim " + mat); return true; });
        add("raw", 1, () -> { cmd("ml raw"); return true; });
        add("raw answers", 100, () -> said("Left to farm for"));
        add("progress", 1, () -> { cmd("ml progress"); return true; });
        add("progress answers", 400, () -> { if (!said("Built: ")) { if (ticksInStep % 60 == 59) { cmd("ml progress"); } return false; } return true; });
        add("staff only", 1, () -> { cmd("ml stockarea list"); return true; });
        add("closed to members", 100, () -> said("Unknown or incomplete") || said("Incorrect argument"));
        add("shapeboard without op", 1, () -> { cmd("shapeboard"); return true; });
        add("its menu opens", 100, this::chestOpen);
        sleep(5);
        shot("n2-shapeboard");
    }

    private boolean said(final String part)
    {
        return chat.stream().anyMatch(c -> c.contains(part));
    }

    private net.minecraft.util.math.BlockPos firstBlock;

    /** MankeList 1.1: the menu, shares, raw materials and build progress, with the three real schematics of the bolt. */
    private void menu()
    {
        final String[] bolt = {"Bolt_Mines_1_Mines", "Bolt_Mines_2_Amethyst", "Bolt_Mines_3_Copper"};
        joined();
        for (final String b : bolt)
        {
            add("share " + b, 1200, () -> { copyIn(b + ".litematic"); return share(b + ".litematic", b, 8); });
            add(b + " listed", 1200, () -> placement(b) != null);
            add("list of " + b, 1, () -> { cmd("ml open " + b); return true; });
            add("checklist of " + b, 1200, () -> screenIs("ChecklistScreen") && b.toLowerCase().equals(listName()));
            add("close", 1, () -> { mc().setScreen(null); return true; });
        }
        sleep(40);
        shot("m0-hud");
        add("plain /ml", 1, () -> { cmd("ml"); return true; });
        add("the menu opens", 200, () -> screenIs("MenuScreen"));
        add("build progress arrives", 2400, () -> infoZones() > 0);
        sleep(10);
        shot("m1-menu");
        add("find something to farm", 1, () -> press("Find something to farm"));
        add("checklist, only free ones", 40, () -> screenIs("ChecklistScreen"));
        sleep(5);
        shot("m2-libres");
        add("claim in one click", 1, () -> press("Claim"));
        add("all of it is mine", 100, () -> said("is farming ") && !said("still free"));
        sleep(5);
        shot("m2b-apartado");
        add("drop in one click", 40, () -> press("Drop"));
        add("free again", 100, () -> said("up for grabs again"));
        sleep(5);
        add("open the amounts", 1, () -> { chat.clear(); return press("…"); });
        add("asks how much", 40, () -> screenIs("TakeScreen"));
        sleep(5);
        shot("m3-tomar");
        add("take 5 shulkers", 1, () -> press("5 SB"));
        add("announced with what is left", 100, () -> said("is farming 5 SB of") && said("still free"));
        sleep(10);
        shot("m4-tomado");
        add("back", 1, () -> press("Done"));
        add("back to the menu", 1, () -> press("Done"));
        add("one of mine", 40, () -> screenIs("MenuScreen") && press("My materials (1)"));
        sleep(5);
        shot("m5-mios");
        add("close", 1, () -> { mc().setScreen(null); return true; });
        add("progress by command", 1, () -> { cmd("ml have 1000 " + listName() + "/stone_button"); return true; });
        add("announced", 100, () -> said("has 1,000 / "));
        add("change the share", 1, () -> { cmd("ml take 1.5sb " + listName() + "/stone_button"); return true; });
        add("share changed", 100, () -> said("is farming 1 SB + 13×64 + 32 of"));
        add("nonsense amount", 1, () -> { cmd("ml take abc " + listName() + "/stone_button"); return true; });
        add("explained", 100, () -> said("How much?"));
        add("give it back", 1, () -> { cmd("ml unclaim " + listName() + "/stone_button"); return true; });
        add("up for grabs", 100, () -> said("up for grabs again"));
        add("menu", 1, () -> { cmd("ml"); return true; });
        add("menu again", 100, () -> screenIs("MenuScreen"));
        add("raw materials", 1, () -> press("Raw materials"));
        sleep(5);
        shot("m6-materia-prima");
        add("back to the menu", 1, () -> press("Done"));
        add("nudges on", 1, () -> press("Nudges: OFF"));
        add("the button follows", 100, () -> press("Nudges: ON"));
        add("close", 1, () -> { mc().setScreen(null); return true; });
        // one block of the schematic, put where it goes, has to show up as built
        add("nothing built yet", 1, () -> built() == 0);
        add("place one block of it", 1, () -> {
            firstBlock = null;
            final SchematicPlacement sp = DataManager.getSchematicPlacementManager().getAllSchematicsPlacements().get(0);
            final fi.dy.masa.litematica.world.WorldSchematic w = fi.dy.masa.litematica.world.SchematicWorldHandler.getSchematicWorld();
            for (final BlockPos p : BlockPos.iterate(home.add(-30, -5, -30), home.add(60, 150, 60)))
            {
                if (!w.getBlockState(p).isAir() && w.getBlockState(p).getFluidState().isEmpty()) { firstBlock = p.toImmutable(); break; }
            }
            if (firstBlock == null) { log("INFO no schematic block near"); return true; }
            final String id = net.minecraft.registry.Registries.BLOCK.getId(w.getBlockState(firstBlock).getBlock()).toString();
            log("INFO setblock " + firstBlock.toShortString() + " " + id);
            cmd("setblock " + firstBlock.getX() + " " + firstBlock.getY() + " " + firstBlock.getZ() + " " + id);
            return true;
        });
        add("counted as built", 2600, () -> built() >= 1);
        // chests for one list only
        add("two chests", 1, () -> {
            final String p = home.getX() + " " + (home.getY() + 3) + " " + home.getZ();
            cmd("setblock " + p + " chest{Items:[{Slot:0b,id:\"minecraft:andesite\",count:64}]}");
            cmd("ml stockarea add " + p + " " + p + " bolt_mines_3_copper");
            return true;
        });
        add("stock only in the copper list", 1600, () -> stocked("bolt_mines_3_copper") == 64 && stocked("bolt_mines_1_mines") == 0 && stocked("bolt_mines_2_amethyst") == 0);
        add("make it shared", 1, () -> {
            final String p = home.getX() + " " + (home.getY() + 3) + " " + home.getZ();
            cmd("ml stockarea remove 1");
            cmd("ml stockarea add " + p + " " + p);
            return true;
        });
        add("shared: only the first list takes it", 1600, () -> stocked("bolt_mines_1_mines") == 64 && stocked("bolt_mines_2_amethyst") == 0 && stocked("bolt_mines_3_copper") == 0);
        add("walk away", 1, () -> { cmd("tp @s 5000 -60 5000"); return true; });
        sleep(700);
        check("chests far away: still counted", () -> stocked("bolt_mines_1_mines") == 64);
        check("build far away: still counted", () -> built() >= 1);
        add("menu at the end", 1, () -> { cmd("ml"); return true; });
        sleep(20);
        shot("m7-final");
    }

    private static Object client(final String method, final Object... args)
    {
        try
        {
            for (final Method m : Class.forName("xyz.w4ve.mankelist.client.ClientListState").getMethods())
            {
                if (m.getName().equals(method) && m.getParameterCount() == args.length) { return m.invoke(null, args); }
            }
        }
        catch (Exception e) { throw new RuntimeException(e); }
        return null;
    }

    private static Object get(final Object o, final String name)
    {
        try { final Method m = o.getClass().getMethod(name); m.setAccessible(true); return m.invoke(o); }
        catch (Exception e) { throw new RuntimeException(e); }
    }

    private static int infoZones()
    {
        final Object info = client("info");
        return info == null ? 0 : ((List<?>) get(info, "zones")).size();
    }

    /** Blocks standing, over every list. */
    private static long built()
    {
        long n = 0;
        try
        {
            final java.lang.reflect.Field f = Class.forName("xyz.w4ve.mankelist.client.ClientListState").getDeclaredField("infos");
            f.setAccessible(true);
            for (final Object info : ((java.util.Map<?, ?>) f.get(null)).values())
            {
                for (final Object z : (List<?>) get(info, "zones")) { n += (Integer) get(z, "built"); }
            }
        }
        catch (Exception e) { throw new RuntimeException(e); }
        return n;
    }

    private static int stocked(final String list)
    {
        for (final Object l : (List<?>) client("lists"))
        {
            if (get(l, "listName").equals(list))
            {
                return ((List<?>) get(l, "entries")).stream().filter(e -> get(e, "id").equals("minecraft:andesite")).mapToInt(e -> (Integer) get(e, "stocked")).sum();
            }
        }
        return -1;
    }

    private void hud()
    {
        joined();
        if ("2".equals(System.getenv("BANCO_FASE")))
        {
            check("after a restart: still off", () -> !hudOn() && !hudOption().getBooleanValue());
            sleep(60);
            shot("h4-reinicio-apagado");
            add("press J", 1, () -> pressJ());
            add("J turns it on again", 40, () -> hudOn() && hudOption().getBooleanValue() && hudSaved(true));
            return;
        }
        check("on by default", () -> hudOn() && hudOption().getBooleanValue() && !hudOption().isModified());
        add("share deco", 600, () -> { copyIn("deco.litematic"); return share("deco.litematic", "deco", 5); });
        add("deco listed", 600, () -> placement("deco") != null);
        add("server offers /ml open", 400, () -> (boolean) callWave("serverHasMaterialLists"));
        add("make the list", 1, () -> { callWave("openMaterials", placement("deco")); return true; });
        add("checklist opens", 400, () -> screenIs("ChecklistScreen"));
        add("close", 1, () -> { mc().setScreen(null); return true; });
        sleep(20);
        shot("h1-encendido");
        add("open Litematica's config", 1, () -> { mc().setScreen(new fi.dy.masa.litematica.gui.GuiConfigs()); return true; });
        sleep(10);
        add("click the WaveMatica tab", 1, () -> clickAt(tabButton()));
        sleep(10);
        add("click the switch", 1, () -> clickAt(hudButton()));
        check("the click turned the HUD off", () -> !hudOn() && hudOption().isModified());
        shot("h2-opcion");
        add("close the config", 1, () -> { mc().currentScreen.close(); mc().setScreen(null); return true; });
        check("saved in mankelist.json", () -> hudSaved(false));
        check("not duplicated in wavematica.json", () -> {
            final Path f = gameDir().resolve("config/wavematica/wavematica.json");
            try { return Files.exists(f) && !Files.readString(f).contains("materialListHud"); } catch (Exception e) { return false; }
        });
        sleep(20);
        shot("h3-apagado");
        add("press J", 1, () -> pressJ());
        add("J turns it on and the option follows", 40, () -> hudOn() && hudOption().getBooleanValue());
        add("press J again", 1, () -> pressJ());
        add("off for the restart", 40, () -> !hudOn() && !hudOption().getBooleanValue() && hudSaved(false));
    }

    private static fi.dy.masa.malilib.config.options.ConfigBoolean hudOption()
    {
        return ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.MATERIAL_LIST_HUD;
    }

    private static boolean hudOn()
    {
        try
        {
            final Class<?> c = Class.forName("xyz.w4ve.mankelist.client.MankeListConfig");
            return c.getField("hudEnabled").getBoolean(c.getMethod("get").invoke(null));
        }
        catch (final ReflectiveOperationException e) { throw new RuntimeException(e); }
    }

    private boolean hudSaved(final boolean value)
    {
        try { return Files.readString(gameDir().resolve("config/mankelist.json")).contains("\"hudEnabled\": " + value); }
        catch (final Exception e) { return false; }
    }

    private static boolean pressJ()
    {
        net.minecraft.client.option.KeyBinding.onKeyPressed(net.minecraft.client.util.InputUtil.fromTranslationKey("key.keyboard.j"));
        return true;
    }

    private static fi.dy.masa.malilib.gui.button.ButtonBase tabButton()
    {
        final String label = fi.dy.masa.malilib.util.StringUtils.translate("wavematica.gui.button.config_tab.wavematica");
        final var bs = ((IGuiBase) mc().currentScreen).getButtons();
        return bs.get(Items.labels().indexOf(label));
    }

    /** The on/off button of materialListHud, found in the rows malilib is showing. */
    private static fi.dy.masa.malilib.gui.button.ButtonBase hudButton()
    {
        try
        {
            final var m = fi.dy.masa.malilib.gui.GuiListBase.class.getDeclaredMethod("getListWidget");
            m.setAccessible(true);
            final Object list = m.invoke(mc().currentScreen);
            final var rows = fi.dy.masa.malilib.gui.widgets.WidgetListBase.class.getDeclaredField("listWidgets");
            rows.setAccessible(true);
            final var subs = fi.dy.masa.malilib.gui.widgets.WidgetContainer.class.getDeclaredField("subWidgets");
            subs.setAccessible(true);
            for (final Object row : (java.util.List<?>) rows.get(list))
            {
                final var entry = ((fi.dy.masa.malilib.gui.widgets.WidgetConfigOption) row).getEntry();
                if (entry.getConfig() != hudOption()) continue;
                for (final Object w : (java.util.List<?>) subs.get(row))
                    if (w instanceof fi.dy.masa.malilib.gui.button.ConfigButtonBoolean b) return b;
            }
        }
        catch (final ReflectiveOperationException e) { throw new RuntimeException(e); }
        return null;
    }

    private static boolean clickAt(final fi.dy.masa.malilib.gui.button.ButtonBase b)
    {
        if (b == null) return false;
        mc().currentScreen.mouseClicked(b.getX() + b.getWidth() / 2.0, b.getY() + 5, 0); // malilib says false even when it took it
        return true;
    }

    private void sinMankeList()
    {
        // WaveMatica alone on the client: the server answers in chat instead of opening a screen
        joined();
        add("deco listed", 600, () -> placement("deco") != null);
        add("server offers /ml open", 400, () -> (boolean) callWave("serverHasMaterialLists"));
        add("press Materials", 1, () -> { callWave("openMaterials", placement("deco")); return true; });
        add("answer in chat points to /ml status", 200, () -> chat.stream().anyMatch(m -> m.contains("/ml status")));
        check("no checklist opened", () -> {
            log("INFO screen = " + (mc().currentScreen == null ? "none" : mc().currentScreen.getClass().getName()));
            return !screenIs("ChecklistScreen");
        });
    }

    private void cerrado()
    {
        // anyoneCanOpenShared=false and a player without op: no new lists, the existing one still opens
        joined();
        add("share otra", 600, () -> {
            copyIn("otra.litematic");
            return share("otra.litematic", "otra", 40);
        });
        add("otra listed", 600, () -> placement("otra") != null);
        add("press Materials on otra", 1, () -> { callWave("openMaterials", placement("otra")); return true; });
        add("refused: ask an op", 200, () -> chat.stream().anyMatch(m -> m.contains("ask an op")));
        check("no list for otra", () -> listCount() == 1 && "deco".equals(listName()));
        add("press Materials on deco", 1, () -> { callWave("openMaterials", placement("deco")); return true; });
        add("deco still opens", 400, () -> screenIs("ChecklistScreen"));
        sleep(130);
        shot("5-cerrado");
    }

    private void doble()
    {
        // an old standalone MankeList (no checklist) in mods/ next to WaveMatica 1.0: it wins, WaveMatica must notice
        joined();
        add("server offers /ml open", 400, () -> (boolean) callWave("serverHasMaterialLists"));
        check("old MankeList detected", () -> (boolean) callWave("olderMankeListTookOver"));
        check("Material Lists greyed out", () -> !(boolean) callWave("materialListsAvailable"));
        add("press Materials on deco anyway", 1, () -> { callWave("openMaterials", placement("deco")); return true; });
        add("answer in chat points to /ml status", 200, () -> chat.stream().anyMatch(m -> m.contains("/ml status")));
    }

    /** The Items section of the verifier. Apart, so the driver still loads with the original Syncmatica. */
    private final class Items
    {
        private static final String STICKS = ",{Slot:1b,id:stick,count:1},{Slot:2b,id:stick,count:1},{Slot:3b,id:stick,count:1},{Slot:4b,id:stick,count:1}";
        // same thing with renamed sticks: names must not count
        private static final String RENAMED = STICKS.replace("count:1}", "count:1,components:{custom_name:'\"filler\"'}}");

        private void items()
        {
            joined();
            add("remember where", 1, () -> { write("base.txt", home.getX() + " " + home.getY() + " " + home.getZ()); return true; });
            add("build the world side", 1, () -> {
                cmd("gamemode creative");
                set(0, 0, "hopper{Items:[{Slot:0b,id:quartz,count:41}" + RENAMED + "]}");
                set(1, 0, "hopper{Items:[{Slot:0b,id:gold_ingot,count:41}" + STICKS + "]}");
                set(2, 0, "hopper{Items:[{Slot:0b,id:iron_ingot,count:40}" + STICKS + "]}");
                set(3, 0, "chest{Items:[{Slot:0b,id:dirt,count:9}]}");
                set(4, 0, "barrel[facing=up]");
                set(6, 0, "chest{Items:[{Slot:0b,id:shulker_box,count:1,components:{container:[{slot:0,item:{id:diamond,count:5}}]}}]}");
                set(7, 0, "trapped_chest{Items:[{Slot:0b,id:shulker_box,count:1,components:{container:[{slot:0,item:{id:diamond,count:4}}]}}]}");
                set(8, 0, "furnace{Items:[{Slot:1b,id:coal,count:8}]}");
                set(10, 0, "chest[type=left]{Items:[{Slot:3b,id:gold_ingot,count:7}]}");
                set(11, 0, "chest[type=right]");
                set(0, -2, "hopper{Items:[{Slot:0b,id:quartz,count:41}" + STICKS + "]}");
                return true;
            });
            sleep(40);
            placeItems();
            add("open the verifier", 1, () -> { mc().setScreen(new fi.dy.masa.litematica.gui.GuiSchematicVerifier(selected())); return true; });
            add("press Items", 1, () -> pressMasa("Items"));
            check("Items section opens", () -> screenIs("GuiItemVerifier"));
            add("press Start", 1, () -> pressMasa("Start"));
            add("schematic containers found", 400, () -> iv() != null && iv().chunksLeft() == 0 && iv().total() == 10);
            sleep(30);
            check("sync off: nothing is judged", () -> counts("0 0 0 0 10 0"));
            shot("i1-sync-apagado");
            add("press Turn on Entity Data Sync", 1, () -> pressMasa("Turn on"));
            add("Servux found", 200, () -> ItemVerifier.source() == ItemVerifier.Source.SERVUX);
            add("every container answered", 400, () -> iv().count(ItemVerifier.Status.WAITING) == 0);
            check("3 red, 1 yellow, 1 not built, 5 right", () -> counts("3 1 0 1 0 5"));
            check("renamed filler is fine", () -> is(0, 0, "OK"));
            check("other item, same amount: yellow", () -> is(1, 0, "WRONG_ITEM"));
            check("other amount: red", () -> is(2, 0, "WRONG_AMOUNT"));
            check("empty in the schematic: ignored", () -> at(3, 0) == null && at(11, 0) == null);
            check("empty barrel: red, 2 slots", () -> is(4, 0, "WRONG_AMOUNT") && at(4, 0).diffs().size() == 2);
            check("missing dropper: not built", () -> is(5, 0, "NOT_BUILT"));
            check("same shulker: right", () -> is(6, 0, "OK"));
            check("shulker with other contents: red", () -> is(7, 0, "WRONG_AMOUNT"));
            check("furnace and double chest: right", () -> is(8, 0, "OK") && is(10, 0, "OK"));
            check("below Y -60: right", () -> is(0, -2, "OK"));
            sleep(20);
            shot("i2-lista");
            add("filter: different item", 1, () -> pressMasa("Different item"));
            sleep(5);
            shot("i3-amarillos");
            add("filter: all", 1, () -> pressMasa("All"));
            add("back to the blocks", 1, () -> pressMasa("< Blocks"));
            check("Items button shows 4", () -> labels().stream().anyMatch(l -> l.startsWith("Items") && l.contains("(4)")));
            sleep(20);
            shot("i4-verificador");
            add("close", 1, () -> { mc().setScreen(null); return true; });
            add("stand back and look", 1, () -> { cmd("tp @s " + (home.getX() + 8.5) + " " + (home.getY() + 3) + " " + (home.getZ() - 5.5) + " 0 30"); return true; });
            sleep(40);
            shot("i5-mundo");
            check("4 boxes in the world", () -> boxes() == 4);
            add("pick one container", 1, () -> { iv().toggleSelected(at(2, 0)); return true; });
            check("only that box", () -> boxes() == 1);
            add("unpick it", 1, () -> { iv().toggleSelected(at(2, 0)); return true; });
            add("fix the yellow one", 1, () -> { cmd("item replace block " + xyz(1, 0) + " container.0 with iron_ingot 41"); return true; });
            add("it clears up on its own", 100, () -> is(1, 0, "OK"));
            add("build the dropper", 1, () -> { set(5, 0, "dropper[facing=up]{Items:[{Slot:0b,id:cobblestone,count:1}]}"); return true; });
            add("it counts as right", 100, () -> is(5, 0, "OK"));
            check("3 red left", () -> counts("3 0 0 0 0 7"));
            add("spoil a right one", 1, () -> { set(8, 0, "furnace{Items:[{Slot:1b,id:coal,count:3}]}"); return true; });
            sleep(20);
            add("recheck", 1, () -> { iv().recheck(); return true; });
            add("now it is red", 100, () -> is(8, 0, "WRONG_AMOUNT"));
            add("reset the verifier", 1, () -> { selected().getSchematicVerifier().reset(); return true; });
            check("items gone too", () -> iv() == null && boxes() == 0);
        }

        private void itemsSinServux()
        {
            joined();
            add("same place", 1, () -> { home = readBase(); return true; });
            placeItems();
            add("sync on", 1, () -> { fi.dy.masa.litematica.config.Configs.Generic.ENTITY_DATA_SYNC.setBooleanValue(true); return true; });
            add("open Items", 1, () -> { mc().setScreen(new GuiItemVerifier(selected())); return true; });
            add("press Start", 1, () -> pressMasa("Start"));
            add("schematic containers found", 400, () -> iv() != null && iv().chunksLeft() == 0 && iv().total() == 10);
            sleep(300);
            check("no Servux: nothing is judged", () -> ItemVerifier.source() == ItemVerifier.Source.NO_SERVUX && counts("0 0 0 0 10 0"));
            shot("i6-sin-servux");
        }

        private void itemsLocal()
        {
            // a copy of the server world, after `items`: 3 red, the furnace left with 3 coal
            add("join single player", 2400, () -> mc().world != null && mc().player != null && mc().getServer() != null);
            add("same place", 1, () -> { home = readBase(); return true; });
            sleep(40);
            placeItems();
            add("open Items", 1, () -> { mc().setScreen(new GuiItemVerifier(selected())); return true; });
            add("press Start", 1, () -> pressMasa("Start"));
            add("every container answered", 600, () -> iv() != null && iv().chunksLeft() == 0 && iv().total() == 10 && iv().count(ItemVerifier.Status.WAITING) == 0);
            sleep(20);
            add("statuses", 1, () -> { iv().entries().forEach(e -> log("INFO " + e.pos.toShortString() + " " + e.state.getBlock() + " " + e.status())); return true; });
            check("single player: 4 red, 6 right", () -> counts("4 0 0 0 0 6"));
            shot("i7-local");
        }

        // ---------------------------------------------------------------- the material list (1.2)

        /** Container items and entities in Litematica's material list. Half of schems/extras.litematic is built. */
        private void extras(final boolean servux, final boolean local)
        {
            if (local)
            {
                add("join single player", 2400, () -> mc().world != null && mc().player != null && mc().getServer() != null);
                add("same place", 1, () -> { home = readBase(); return true; });
                sleep(40);
            }
            else
            {
                joined();
                if (servux)
                {
                    add("remember where", 1, () -> { write("base.txt", home.getX() + " " + home.getY() + " " + home.getZ()); return true; });
                    add("build half of it", 1, () -> {
                        cmd("gamemode creative");
                        set(0, 0, "chest[facing=north]{Items:[{Slot:3b,id:stick,count:12},{Slot:4b,id:diamond,count:9}]}");
                        set(7, 1, "air");
                        cmd("setblock " + at3(7, 1, 3) + " stone");
                        summon("minecart", 0.5, 0, 2.5, "");
                        summon("minecart", 2.5, 0, 2.5, "");
                        summon("chest_minecart", 3.5, 0, 1.5, "{Items:[{Slot:8b,id:gold_ingot,count:4}]}");
                        summon("armor_stand", 5.5, 0, 0.5, "");
                        summon("item_frame", 7.5, 1.5, 2.97, "{Facing:2b,Item:{id:clock,count:1}}");
                        summon("minecart", 0.5, 0, 12.5, ""); // outside: must not count
                        return true;
                    });
                }
                else
                {
                    add("same place", 1, () -> { home = readBase(); return true; });
                }
                sleep(40);
            }
            placeItems("extras.litematic");
            add("sync off", 1, () -> { sync(false); return true; });
            if (servux)
            {
                count("sync off");
                check("sync off: what the chests hold is still missing", () -> row("stick", 30, 30) && row("gold_ingot", 10, 10));
                add("sync on", 1, () -> { sync(true); return true; });
                add("Servux found", 200, () -> ItemVerifier.source() == ItemVerifier.Source.SERVUX);
            }
            else
            {
                add("sync on", 1, () -> { sync(true); return true; });
            }
            count("sync on");
            final boolean asks = servux || local;
            check("30 sticks in the chest, 12 there", () -> row("stick", 30, asks ? 18 : 30));
            check("block and container items share a row", () -> row("chest", 3, 2));
            check("shulker box and what is inside", () -> row("shulker_box", 1, 1));
            check("diamonds elsewhere do not count", () -> row("diamond", 5, 5));
            check("minecarts, one with a rider", () -> row("minecart", 4, 2));
            check("chest minecart and its cargo", () -> row("chest_minecart", 1, 0) && row("gold_ingot", 10, asks ? 6 : 10));
            check("armor stands and what they wear", () -> row("armor_stand", 2, 1) && row("diamond_helmet", 1, 1));
            check("item frames and what they show", () -> row("item_frame", 1, 0) && row("clock", 1, 0) && row("glow_item_frame", 1, 1));
            check("blocks as always", () -> row("stone", 1, 0) && row("barrel", 1, 1));
            check("no mobs, no dropped items", () -> list().size() == 14);
            if (!servux)
            {
                return;
            }
            add("open the list", 1, () -> { mc().setScreen(new fi.dy.masa.litematica.gui.GuiMaterialList(selected().getMaterialList())); return true; });
            sleep(10);
            sleep(300); // the toasts cover the buttons
            shot("m1-lista");
            add("wide window", 1, () -> { scale(1); return true; });
            sleep(10);
            shot("m2-ancha");
            add("switch containers off", 1, () -> pressMasa("Container items"));
            add("only blocks and entities", 200, () -> list().stream().noneMatch(e -> is(e, "stick")) && row("chest", 1, 0) && row("minecart", 4, 2));
            check("no cargo either", () -> list().stream().noneMatch(e -> is(e, "gold_ingot")));
            add("switch entities off", 1, () -> pressMasa("Entities"));
            add("only blocks: Litematica's own list", 200, () -> list().size() == 3 && row("chest", 1, 0) && row("barrel", 1, 1));
            sleep(5);
            shot("m3-apagado");
            check("switches saved", () -> {
                try { return Files.readString(gameDir().resolve("config/wavematica/materials.json")).equals("{\"containers\":false,\"entities\":false}"); }
                catch (Exception e) { return false; }
            });
            add("both on again", 1, () -> pressMasa("Container items") && pressMasa("Entities"));
            add("everything is back", 200, () -> list().size() == 14 && row("stick", 30, 18));
            add("list of the file, not placed", 1, () -> {
                final var m = new fi.dy.masa.litematica.materials.MaterialListSchematic(selected().getSchematic(), true);
                mc().setScreen(new fi.dy.masa.litematica.gui.GuiMaterialList(m));
                file = m.getMaterialsAll();
                return true;
            });
            check("same totals, all missing", () -> file.size() == 14 && row(file, "stick", 30, 30) && row(file, "chest", 3, 3)
                    && row(file, "minecart", 4, 4) && row(file, "diamond", 5, 5) && row(file, "gold_ingot", 10, 10)
                    && row(file, "armor_stand", 2, 2) && row(file, "clock", 1, 1) && row(file, "diamond_helmet", 1, 1));
            sleep(10);
            shot("m4-archivo");
            add("normal window", 1, () -> { scale(0); mc().setScreen(null); return true; });
        }

        private List<fi.dy.masa.litematica.materials.MaterialListEntry> file = List.of();

        private static void sync(final boolean on)
        {
            fi.dy.masa.litematica.config.Configs.Generic.ENTITY_DATA_SYNC.setBooleanValue(on);
        }

        private static void scale(final int scale)
        {
            mc().options.getGuiScale().setValue(scale);
            mc().onResolutionChanged();
        }

        private void count(final String when)
        {
            add("count, " + when, 1, () -> {
                final var m = selected().getMaterialList();
                m.setMaterialListEntries(List.of());
                m.reCreateMaterialList();
                return true;
            });
            add("list ready, " + when, 400, () -> !list().isEmpty());
            check("INFO", () -> {
                list().forEach(e -> log("INFO " + e.getStack().getItem() + " " + e.getCountTotal() + " missing " + e.getCountMissing()));
                return true;
            });
        }

        private static List<fi.dy.masa.litematica.materials.MaterialListEntry> list()
        {
            return selected().getMaterialList().getMaterialsAll();
        }

        private static boolean is(final fi.dy.masa.litematica.materials.MaterialListEntry e, final String item)
        {
            return net.minecraft.registry.Registries.ITEM.getId(e.getStack().getItem()).getPath().equals(item);
        }

        private static boolean row(final String item, final int total, final int missing)
        {
            return row(list(), item, total, missing);
        }

        private static boolean row(final List<fi.dy.masa.litematica.materials.MaterialListEntry> list, final String item, final int total, final int missing)
        {
            return list.stream().filter(e -> is(e, item)).map(e -> e.getCountTotal() + "/" + e.getCountMissing()).toList().equals(List.of(total + "/" + missing));
        }

        private String at3(final int x, final int y, final int z)
        {
            final BlockPos p = home.add(3 + x, y, z);
            return p.getX() + " " + p.getY() + " " + p.getZ();
        }

        private void summon(final String entity, final double x, final double y, final double z, final String nbt)
        {
            cmd("summon " + entity + " " + (home.getX() + 3 + x) + " " + (home.getY() + y) + " " + (home.getZ() + z) + (nbt.isEmpty() ? "" : " " + nbt));
        }

        private void placeItems()
        {
            placeItems("items.litematic");
        }

        private void placeItems(final String schematic)
        {
            add("load the placement", 100, () -> {
                // Litematica brings back the placement of the run before, and its entities would count twice
                log("INFO placements from before: " + DataManager.getSchematicPlacementManager().getAllSchematicsPlacements().size());
                DataManager.getSchematicPlacementManager().clear();
                copyIn(schematic);
                final LitematicaSchematic s = SchematicHolder.getInstance().getOrLoad(schem().resolve(schematic).toFile());
                final SchematicPlacement sp = SchematicPlacement.createFor(s, home.add(3, 0, 0), "items", true, true);
                DataManager.getSchematicPlacementManager().addSchematicPlacement(sp, false);
                DataManager.getSchematicPlacementManager().setSelectedSchematicPlacement(sp);
                return true;
            });
            sleep(60);
        }

        private static SchematicPlacement selected()
        {
            return DataManager.getSchematicPlacementManager().getSelectedSchematicPlacement();
        }

        private static ItemVerifier iv()
        {
            return ItemVerifier.get(selected().getSchematicVerifier());
        }

        private static int boxes()
        {
            return selected().getSchematicVerifier().getSelectedMismatchPositionsForRender().size();
        }

        private String xyz(final int x, final int y)
        {
            final BlockPos p = home.add(3 + x, y, 0);
            return p.getX() + " " + p.getY() + " " + p.getZ();
        }

        private void set(final int x, final int y, final String block)
        {
            cmd("setblock " + xyz(x, y) + " " + block);
        }

        private ItemVerifier.Entry at(final int x, final int y)
        {
            return iv().entries().stream().filter(e -> e.pos.equals(home.add(3 + x, y, 0))).findFirst().orElse(null);
        }

        private boolean is(final int x, final int y, final String status)
        {
            return at(x, y).status().name().equals(status);
        }

        /** red, yellow, no answer, not built, waiting, right */
        private boolean counts(final String want)
        {
            final String have = java.util.Arrays.stream(ItemVerifier.Status.values()).map(st -> "" + iv().count(st)).collect(java.util.stream.Collectors.joining(" "));
            if (!have.equals(want))
            {
                log("INFO counts " + have + ", wanted " + want);
            }
            return have.equals(want);
        }

        private static Object field(final Object o, final String name) throws Exception
        {
            final java.lang.reflect.Field f = fi.dy.masa.malilib.gui.button.ButtonBase.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        }

        private static List<String> labels()
        {
            return ((IGuiBase) mc().currentScreen).getButtons().stream().map(b -> {
                try { return ((String) field(b, "displayString")).replaceAll("\u00a7.", ""); } catch (Exception e) { return ""; }
            }).toList();
        }

        /** Presses the first malilib button whose label starts like this, exactly as a click would. */
        private boolean pressMasa(final String start)
        {
            final int i = java.util.stream.IntStream.range(0, labels().size()).filter(n -> labels().get(n).startsWith(start)).findFirst().orElse(-1);
            if (i < 0)
            {
                log("INFO no button " + start + " in " + labels());
                return false;
            }
            final var b = ((IGuiBase) mc().currentScreen).getButtons().get(i);
            return b.onMouseClicked(b.getX() + 2, b.getY() + 2, 0);
        }

        private static void write(final String file, final String text)
        {
            try { Files.writeString(Path.of(System.getenv("BANCO_OUT")).resolveSibling(file), text); } catch (Exception e) { throw new RuntimeException(e); }
        }

        private static BlockPos readBase()
        {
            try
            {
                final String[] p = Files.readString(Path.of(System.getenv("BANCO_OUT")).resolveSibling("base.txt")).trim().split(" ");
                return new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            }
            catch (Exception e) { throw new RuntimeException(e); }
        }
    }

    private void shot(final String name)
    {
        add("screenshot " + name, 1, () -> {
            net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(mc().runDirectory, name + ".png", mc().getFramebuffer(), t -> { });
            return true;
        });
        sleep(10);
    }

    private static boolean screenIs(final String simpleName)
    {
        return mc().currentScreen != null && mc().currentScreen.getClass().getSimpleName().equals(simpleName);
    }

    /** Presses the first active vanilla button with exactly this label on the current screen. */
    private boolean press(final String label)
    {
        if (mc().currentScreen == null)
        {
            return false;
        }
        for (final net.minecraft.client.gui.Element el : mc().currentScreen.children())
        {
            if (el instanceof net.minecraft.client.gui.widget.ButtonWidget b && b.active && b.getMessage().getString().equals(label))
            {
                b.onPress();
                return true;
            }
        }
        log("INFO no button '" + label + "'");
        return false;
    }

    // MankeList's client state, through reflection (the driver does not compile against it)
    private static Object mlState(final String method)
    {
        try
        {
            return Class.forName("xyz.w4ve.mankelist.client.ClientListState").getMethod(method).invoke(null);
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private static Object call(final Object o, final String method)
    {
        try
        {
            final Method m = o.getClass().getMethod(method);
            m.setAccessible(true);
            return m.invoke(o);
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private static String listName()
    {
        final Object list = mlState("getList");
        return list == null ? null : (String) call(list, "listName");
    }

    private static int listCount()
    {
        return (int) mlState("listCount");
    }

    private static long countEntries(final String field, final Object value)
    {
        final Object list = mlState("getList");
        if (list == null)
        {
            return -1;
        }
        return ((List<?>) call(list, "entries")).stream().filter(e -> value.equals(call(e, field))).count();
    }

    private static long claimedBy(final String who)
    {
        return countEntries("claim", who);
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

    /** WaveMatica 1.4: Easy Place with a water bucket (easyPlaceWaterBucketBehaviour), the menu buttons and the config tabs. */
    private final class Agua
    {
        private static final net.minecraft.state.property.BooleanProperty WET = net.minecraft.state.property.Properties.WATERLOGGED;
        private BlockPos base;

        private void agua()
        {
            joined();
            check("old materials.json carried over", () -> !ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.MATERIAL_LIST_CONTAINER_ITEMS.getBooleanValue()
                    && ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.MATERIAL_LIST_ENTITIES.getBooleanValue()
                    && !Files.exists(gameDir().resolve("config/wavematica/materials.json"))
                    && Files.isRegularFile(gameDir().resolve("config/wavematica/wavematica.json")));
            add("build the world side", 1, () -> {
                base = home.add(2, 0, 3);
                cmd("gamemode creative");
                cmd("fill " + p(-2, 0, -2) + " " + p(24, 4, 2) + " air");
                cmd("setblock " + p(0, 0, 0) + " oak_slab");
                cmd("setblock " + p(2, 0, 0) + " oak_slab");
                cmd("setblock " + p(4, 0, 0) + " oak_slab[waterlogged=true]");
                for (final int[] d : new int[][] {{5, 0}, {7, 0}, {6, -1}, {6, 1}}) cmd("setblock " + p(d[0], 0, d[1]) + " stone");
                cmd("item replace entity @s hotbar.0 with water_bucket");
                cmd("item replace entity @s hotbar.1 with oak_slab 64");
                mc().player.getInventory().selectedSlot = 0;
                fi.dy.masa.litematica.config.Configs.Generic.EASY_PLACE_MODE.setBooleanValue(true);
                fi.dy.masa.litematica.config.Configs.Generic.PLACEMENT_RESTRICTION.setBooleanValue(false);
                return true;
            });
            sleep(40);
            add("load the placement", 100, () -> {
                DataManager.getSchematicPlacementManager().clear();
                copyIn("agua.litematic");
                final LitematicaSchematic s = SchematicHolder.getInstance().getOrLoad(schem().resolve("agua.litematic").toFile());
                final SchematicPlacement sp = SchematicPlacement.createFor(s, base, "agua", true, true);
                DataManager.getSchematicPlacementManager().addSchematicPlacement(sp, false);
                DataManager.getSchematicPlacementManager().setSelectedSchematicPlacement(sp);
                return true;
            });
            sleep(60);
            check("default mode is Waterlogged", () -> mode() == ch.endte.syncmatica.wavematica.config.WaterBucketMode.WATERLOGGED);

            // Waterlogged
            click("dry slab that must be wet", 0, false);
            check("WATERLOGGED: it gets the water", () -> wet(0));
            click("dry slab that must stay dry", 2, false);
            check("WATERLOGGED: it stays dry", () -> !wet(2) && air(2, 1));
            click("slab that is already wet", 4, false);
            check("WATERLOGGED: no water on top of it", () -> wet(4) && air(4, 1));
            click("floor under the water source", 6, true);
            check("WATERLOGGED: no loose water", () -> air(6, 0));
            click("floor under schematic air", 8, true);
            check("WATERLOGGED: no water in schematic air", () -> air(8, 0));
            check("the bucket is still in hand (no pick block)", () -> mc().player.getMainHandStack().isOf(net.minecraft.item.Items.WATER_BUCKET)
                    && mc().player.getInventory().selectedSlot == 0);
            shot("a1-waterlogged");

            // Water source
            reset(ch.endte.syncmatica.wavematica.config.WaterBucketMode.WATER_SOURCE);
            click("dry slab that must be wet", 0, false);
            check("WATER_SOURCE: the slab stays dry", () -> !wet(0) && air(0, 1));
            click("floor under the water source", 6, true);
            check("WATER_SOURCE: the source is placed", () -> source(6));
            click("floor under schematic air", 8, true);
            check("WATER_SOURCE: no water in schematic air", () -> air(8, 0));
            click("the source that is already there", 6, true);
            check("WATER_SOURCE: nothing on top of it", () -> source(6) && air(6, 1));

            // Both
            reset(ch.endte.syncmatica.wavematica.config.WaterBucketMode.BOTH);
            click("dry slab that must be wet", 0, false);
            check("BOTH: the slab gets the water", () -> wet(0));
            click("floor under the water source", 6, true);
            check("BOTH: the source is placed", () -> source(6));
            click("dry slab that must stay dry", 2, false);
            check("BOTH: that one stays dry", () -> !wet(2) && air(2, 1));

            // None
            reset(ch.endte.syncmatica.wavematica.config.WaterBucketMode.NONE);
            click("dry slab that must be wet", 0, false);
            click("floor under the water source", 6, true);
            check("NONE: no water at all", () -> !wet(0) && air(6, 0));
            add("save the options", 1, () -> { ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.saveFile(); return true; });
            check("wavematica.json keeps the mode", () -> {
                try { return Files.readString(gameDir().resolve("config/wavematica/wavematica.json")).contains("\"easyPlaceWaterBucketBehaviour\": \"none\""); }
                catch (Exception e) { return false; }
            });

            // Outside of the placement the bucket is vanilla, whatever the mode (a clutch must work)
            click("floor outside the placement", 20, true);
            check("outside: water placed", () -> source(20));

            // A slab in hand: Easy Place as always
            add("take the slab", 1, () -> { mc().player.getInventory().selectedSlot = 1; return true; });
            add("break the dry slab", 1, () -> { cmd("setblock " + p(2, 0, 0) + " air"); return true; });
            sleep(10);
            click("where the dry slab goes", 2, false);
            check("Easy Place still places blocks", () -> mc().world.getBlockState(base.add(2, 0, 0)).isOf(net.minecraft.block.Blocks.OAK_SLAB));
            add("back to the bucket", 1, () -> { mc().player.getInventory().selectedSlot = 0; return true; });

            nuevos141();
            nuevos142();
            menus();
        }

        /** 1.4.1: off hand, /wavematica why, survival pick + pour + empty buckets together, middle click, reach. */
        private void nuevos141()
        {
            add("mode Waterlogged, x0 dry, bucket in the off hand only", 1, () -> {
                ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.EASY_PLACE_WATER_BUCKET.setOptionListValue(ch.endte.syncmatica.wavematica.config.WaterBucketMode.WATERLOGGED);
                cmd("setblock " + p(0, 0, 0) + " oak_slab");
                cmd("item replace entity @s weapon.offhand with water_bucket");
                mc().player.getInventory().selectedSlot = 5;
                return true;
            });
            sleep(20);
            click("dry slab, bucket in the off hand", 0, false);
            check("OFF HAND: it gets the water", () -> wet(0));
            add("/wavematica why on it", 1, () -> { cmd("item replace entity @s weapon.offhand with air"); mc().player.networkHandler.sendChatCommand("wavematica why"); return true; });
            add("why answers", 100, () -> hudChat().stream().anyMatch(l -> l.startsWith("WaveMatica " + ch.endte.syncmatica.Reference.MOD_VERSION)));
            check("why says it already has water", () -> hudChat().stream().anyMatch(l -> l.contains("REFUSE") && l.contains("already has water")));

            // survival: a slab in hand, the water buckets in the inventory, one empty bucket lying around
            add("survival kit", 1, () -> {
                cmd("gamemode survival");
                cmd("clear @s");
                cmd("item replace entity @s hotbar.0 with oak_slab 64");
                cmd("item replace entity @s hotbar.4 with bucket");
                cmd("item replace entity @s inventory.0 with water_bucket");
                cmd("item replace entity @s inventory.1 with water_bucket");
                cmd("item replace entity @s inventory.5 with bucket 3");
                cmd("setblock " + p(0, 0, 0) + " oak_slab");
                cmd("setblock " + p(4, 0, 0) + " oak_slab");
                mc().player.getInventory().selectedSlot = 0;
                return true;
            });
            sleep(20);
            click("dry slab, a slab in hand (survival)", 0, false);
            check("SURVIVAL PICK: x0 gets the water", () -> wet(0));
            sleep(20);
            check("empty buckets together: one stack of 5", () -> inv("after x0") && bucketSlots() == 1 && buckets() == 5);
            click("dry slab x4, nothing in hand now", 4, false);
            check("SURVIVAL PICK: x4 gets the water", () -> wet(4));
            sleep(20);
            check("one stack of 6, no water bucket left", () -> inv("after x4") && bucketSlots() == 1 && buckets() == 6 && waterBuckets() == 0);
            shot("a7-cubos-juntos");
            add("x0 dry again", 1, () -> { cmd("setblock " + p(0, 0, 0) + " oak_slab"); return true; });
            sleep(10);
            click("dry slab, no water bucket anywhere", 0, false);
            check("NO BUCKET: stays dry", () -> !wet(0));
            add("a water bucket in the inventory, the slab in hand", 1, () -> {
                cmd("item replace entity @s inventory.2 with water_bucket");
                mc().player.getInventory().selectedSlot = 0;
                return true;
            });
            sleep(20);
            add("look at x0 again", 1, () -> { cmd("tp @s " + (base.getX() + 0.5) + " " + (base.getY() + 2) + " " + (base.getZ() + 0.5) + " 0 90"); return true; });
            sleep(30);
            add("Litematica's pick block (middle click)", 1, () -> { fi.dy.masa.litematica.util.WorldUtils.doSchematicWorldPickBlock(false, mc()); return true; });
            sleep(10);
            check("MIDDLE CLICK: the water bucket, not the slab", () -> inv("after pick") && mc().player.getMainHandStack().isOf(net.minecraft.item.Items.WATER_BUCKET));
            check("x0 still dry (the pick does not pour)", () -> !wet(0));
            // 5 blocks away: Easy Place reaches it, the bucket does not
            add("stand 5 blocks away, looking at x0", 1, () -> {
                final BlockPos at = base.add(0, 0, 0);
                // looking north at the middle of the slab's south face: eye 1.62 up, face 0.25 up, 4.5 away
                final double pitch = Math.toDegrees(Math.atan2(1.62 - 0.25, 4.5));
                cmd("tp @s " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 5.5) + " 180 " + String.format(java.util.Locale.ROOT, "%.2f", pitch));
                return true;
            });
            sleep(40);
            add("right click from 5 blocks", 1, () -> {
                final var hit = mc().player.raycast(6, 1.0F, false);
                log("INFO   from " + mc().player.getEyePos() + " hits " + (hit instanceof net.minecraft.util.hit.BlockHitResult bh ? bh.getBlockPos().subtract(base).toShortString() : hit.getType())
                        + " at " + Math.sqrt(mc().player.getEyePos().squaredDistanceTo(hit.getPos())) + ", decides " + ch.endte.syncmatica.wavematica.easyplace.WaterBucket.decide(mc()));
                final var input = (fi.dy.masa.malilib.event.InputEventHandler) fi.dy.masa.malilib.event.InputEventHandler.getInputManager();
                final boolean eaten = input.onMouseClick(0, 0, 1, 1, mc());
                input.onMouseClick(0, 0, 1, 0, mc());
                if (!eaten) net.minecraft.client.option.KeyBinding.onKeyPressed(net.minecraft.client.util.InputUtil.Type.MOUSE.createFromCode(1));
                return true;
            });
            sleep(20);
            check("TOO FAR: stays dry, refused by WaveMatica", () -> !wet(0) && ch.endte.syncmatica.wavematica.easyplace.WaterBucket.decide(mc()).reason().equals("too_far"));
            add("back to creative", 1, () -> { cmd("gamemode creative"); cmd("clear @s"); cmd("item replace entity @s hotbar.0 with water_bucket"); mc().player.getInventory().selectedSlot = 0; return true; });
            sleep(10);
        }

        /** 1.4.2: with the render layers limited, the real reason, not "that layer is hidden" (Hugo). */
        private void nuevos142()
        {
            add("render layers: single layer at the slabs, x4 wet, x0 dry", 1, () -> {
                ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.EASY_PLACE_WATER_BUCKET.setOptionListValue(ch.endte.syncmatica.wavematica.config.WaterBucketMode.WATERLOGGED);
                cmd("setblock " + p(0, 0, 0) + " oak_slab");
                cmd("setblock " + p(4, 0, 0) + " oak_slab[waterlogged=true]");
                DataManager.getRenderLayerRange().setLayerMode(fi.dy.masa.malilib.util.LayerMode.SINGLE_LAYER);
                DataManager.getRenderLayerRange().setLayerSingle(base.getY());
                return true;
            });
            sleep(10);
            click("wet slab, layers limited", 4, false);
            check("LAYERS: wet slab says already wet", () -> reason("already_wet") && wet(4) && air(4, 1));
            click("stone, layers limited", 5, false);
            check("LAYERS: stone says no water here", () -> reason("no_water_here") && air(5, 1));
            add("hide the slabs' layer", 1, () -> { DataManager.getRenderLayerRange().setLayerSingle(base.getY() + 1); return true; });
            sleep(10);
            click("dry slab in a hidden layer", 0, false);
            check("LAYERS: dry slab in a hidden layer says hidden, stays dry", () -> reason("hidden_layer") && !wet(0));
            add("render layers back to all", 1, () -> { DataManager.getRenderLayerRange().setLayerMode(fi.dy.masa.malilib.util.LayerMode.ALL); return true; });
            sleep(10);
        }

        private boolean reason(final String want)
        {
            final String got = ch.endte.syncmatica.wavematica.easyplace.WaterBucket.decide(mc()).reason();
            log("INFO   reason " + got + " (want " + want + ")");
            return want.equals(got);
        }

        private boolean inv(final String when)
        {
            final var inv = mc().player.getInventory();
            final StringBuilder b = new StringBuilder("INFO inventory " + when + ":");
            for (int i = 0; i < inv.main.size(); i++)
            {
                if (!inv.main.get(i).isEmpty()) b.append(" ").append(i).append("=").append(inv.main.get(i).getItem()).append("x").append(inv.main.get(i).getCount());
            }
            b.append(" | hand slot ").append(inv.selectedSlot);
            log(b.toString());
            return true;
        }

        private int bucketSlots()
        {
            return (int) mc().player.getInventory().main.stream().filter(st -> st.isOf(net.minecraft.item.Items.BUCKET)).count();
        }

        private int buckets()
        {
            return mc().player.getInventory().main.stream().filter(st -> st.isOf(net.minecraft.item.Items.BUCKET)).mapToInt(net.minecraft.item.ItemStack::getCount).sum();
        }

        private int waterBuckets()
        {
            return mc().player.getInventory().main.stream().filter(st -> st.isOf(net.minecraft.item.Items.WATER_BUCKET)).mapToInt(net.minecraft.item.ItemStack::getCount).sum();
        }

        private void menus()
        {
            for (final int scale : new int[] {3, 4, 1, 2})
            {
                add("gui scale " + scale + ", Litematica's menu", 1, () -> {
                    Items.scale(scale);
                    mc().setScreen(new fi.dy.masa.litematica.gui.GuiMainMenu());
                    return true;
                });
                sleep(20);
                shot("a2-menu-escala" + scale);
                check("scale " + scale + ": folder button with the WaveMatica column", () -> {
                    final var b = button(fi.dy.masa.malilib.util.StringUtils.translate("wavematica.gui.button.open_folder"));
                    final var sync = button(ch.endte.syncmatica.litematica.gui.MainMenuButtonType.VIEW_SYNCMATICS.getTranslatedKey());
                    if (b == null || sync == null) return false;
                    log("INFO   folder at " + b.getX() + "," + b.getY() + " w " + b.getWidth() + ", View Syncmatics at " + sync.getX() + "," + sync.getY());
                    // own column: right of Schematic Manager (y 118); fallback: under Material Lists (y 96)
                    return b.getX() == sync.getX() && b.getWidth() == sync.getWidth() && b.getY() == (sync.getY() == 30 ? 118 : 96);
                });
                check("scale " + scale + ": every button inside the screen", () -> {
                    final int w = mc().currentScreen.width;
                    final var out = ((IGuiBase) mc().currentScreen).getButtons().stream().filter(b -> b.getX() + b.getWidth() > w).toList();
                    out.forEach(b -> log("INFO outside: x " + b.getX() + " w " + b.getWidth() + " screen " + w));
                    return out.isEmpty();
                });
                check("scale " + scale + ": no two buttons on top of each other", () -> {
                    final var bs = ((IGuiBase) mc().currentScreen).getButtons();
                    for (int i = 0; i < bs.size(); i++)
                        for (int j = i + 1; j < bs.size(); j++)
                        {
                            final var a = bs.get(i);
                            final var c = bs.get(j);
                            if (a.getX() < c.getX() + c.getWidth() && c.getX() < a.getX() + a.getWidth()
                                    && a.getY() < c.getY() + c.getHeight() && c.getY() < a.getY() + a.getHeight())
                            {
                                log("INFO overlap at " + a.getX() + "," + a.getY() + " and " + c.getX() + "," + c.getY());
                                return false;
                            }
                        }
                    return true;
                });
            }
            add("Litematica's config", 1, () -> { mc().setScreen(new fi.dy.masa.litematica.gui.GuiConfigs()); return true; });
            sleep(10);
            check("scale 2: tabs inside the screen, in two rows", () -> {
                final int w = mc().currentScreen.width;
                final var bs = ((IGuiBase) mc().currentScreen).getButtons();
                bs.forEach(b -> log("INFO tab " + Items.labels().get(bs.indexOf(b)) + " at " + b.getX() + "," + b.getY() + " w " + b.getWidth() + " / " + w));
                return bs.stream().allMatch(b -> b.getX() + b.getWidth() <= w) && bs.stream().anyMatch(b -> b.getY() == 48);
            });
            shot("a5-config-escala2");
            add("gui scale 1", 1, () -> { Items.scale(1); mc().setScreen(new fi.dy.masa.litematica.gui.GuiConfigs()); return true; });
            sleep(10);
            check("scale 1: one row", () -> ((IGuiBase) mc().currentScreen).getButtons().stream().allMatch(b -> b.getY() == 26));
            shot("a6-config-escala1");
            add("gui scale 2 again", 1, () -> { Items.scale(2); mc().setScreen(new fi.dy.masa.litematica.gui.GuiConfigs()); return true; });
            sleep(10);
            check("All and WaveMatica tabs are there", () -> button(tab("all")) != null && button(tab("wavematica")) != null);
            check("All is the first tab", () -> button(tab("all")).getX() == 10);
            add("press All", 1, () -> pressLabel(tab("all")));
            sleep(10);
            check("All: Litematica's options and WaveMatica's together", () -> {
                final var names = shown();
                log("INFO All shows " + names.size() + " options");
                return names.contains("easyPlaceMode") && names.contains("easyPlaceUseKey") && names.contains("easyPlaceWaterBucketBehaviour") && names.size() > 150;
            });
            shot("a3-config-all");
            add("press WaveMatica", 1, () -> pressLabel(tab("wavematica")));
            sleep(10);
            check("WaveMatica: its five options", () -> shown().equals(java.util.Set.of("easyPlaceWaterBucketBehaviour", "easyPlaceStackEmptyBuckets", "materialListContainerItems", "materialListEntities", "materialListHud")));
            shot("a4-config-wavematica");
            add("press Generic", 1, () -> pressLabel(fi.dy.masa.malilib.util.StringUtils.translate("litematica.gui.button.config_gui.generic")));
            sleep(10);
            check("Generic: Litematica's own again", () -> ch.endte.syncmatica.wavematica.config.ConfigTabs.current == ch.endte.syncmatica.wavematica.config.ConfigTabs.Tab.NONE
                    && shown().contains("easyPlaceMode") && !shown().contains("easyPlaceWaterBucketBehaviour"));
            add("close", 1, () -> { Items.scale(0); mc().setScreen(null); return true; });
        }

        /** 1.5.1: the selected placement survives a reconnect, Render Layers has our tabs, our tab has our version. */
        private void seleccion()
        {
            joined();
            if ("2".equals(System.getenv("BANCO_FASE")))
            {
                add("shared ones back", 600, () -> placement("sweeper") != null && lm().isRendered(placement("sweeper")));
                sleep(100);
                check("all four are back after a restart", () -> pm().getAllSchematicsPlacements().size() == 4);
                check("sweeper selected after a restart", () -> isSelected("sweeper"));
                return;
            }
            add("creative: the fall in the nether kills", 1, () -> { cmd("gamemode creative"); return true; });
            add("share bedbot", 600, () -> { copyIn("bedbot.litematic"); return share("bedbot.litematic", "bedbot", 3); });
            add("bedbot shown", 600, () -> placement("bedbot") != null && lm().isRendered(placement("bedbot")));
            add("share sweeper", 600, () -> { copyIn("19x19C_Sweeper.litematic"); return share("19x19C_Sweeper.litematic", "sweeper", 30); });
            add("sweeper shown", 600, () -> placement("sweeper") != null && lm().isRendered(placement("sweeper")));
            add("two of our own after them", 1, () -> own("own1", 60) && own("own2", 80));
            for (final String name : new String[] {"sweeper", "bedbot", "own2", "own1"})
            {
                add("select " + name, 1, () -> select(name));
                add("nether", 1, () -> { cmd("execute in minecraft:the_nether run tp @s 0 100 0"); return true; });
                add("in the nether", 400, () -> dim().equals("minecraft:the_nether"));
                sleep(40);
                add("back", 1, () -> { cmd("execute in minecraft:overworld run tp @s " + home.getX() + " " + home.getY() + " " + home.getZ()); return true; });
                add("in the overworld", 400, () -> dim().equals("minecraft:overworld"));
                sleep(60);
                check(name + " selected after the nether", () -> isSelected(name));
                add("disconnect", 1, () -> { mc().world.disconnect(); mc().disconnect(); return true; });
                sleep(40);
                add("reconnect", 1, () -> {
                    ConnectScreen.connect(new TitleScreen(), mc(), ServerAddress.parse(ADDRESS),
                            new ServerInfo("banco", ADDRESS, ServerInfo.ServerType.OTHER), false, null);
                    return true;
                });
                add("joined again", 2400, () -> mc().world != null && mc().player != null && ctx() != null && placement("sweeper") != null);
                sleep(100);
                check("all four are back", () -> pm().getAllSchematicsPlacements().size() == 4);
                check(name + " selected after reconnecting", () -> isSelected(name));
            }
            final String layers = "litematica.gui.button.config_gui.render_layers";
            for (final int scale : new int[] {1, 2, 3, 4})
            {
                final String at = "scale " + scale + ": ";
                add(at + "config", 1, () -> { Items.scale(scale); mc().setScreen(new fi.dy.masa.litematica.gui.GuiConfigs()); return true; });
                sleep(5);
                add(at + "press Render Layers", 1, () -> pressLabel(fi.dy.masa.malilib.util.StringUtils.translate(layers)));
                sleep(5);
                shot("r" + scale + "-render-layers");
                check(at + "Render Layers has All first and WaveMatica last", () -> screenIs("GuiRenderLayer") && button(tab("all")) != null
                        && button(tab("all")).getX() == 10 && button(tab("all")).getY() == 26 && button(tab("wavematica")) != null);
                check(at + "tabs inside the screen and nothing overlapping", () -> {
                    final var bs = ((IGuiBase) mc().currentScreen).getButtons();
                    for (final var a : bs)
                    {
                        if (a.getY() < 60 && a.getX() + a.getWidth() > mc().currentScreen.width) return false;
                        for (final var c : bs)
                            if (a != c && a.getX() < c.getX() + c.getWidth() && c.getX() < a.getX() + a.getWidth()
                                    && a.getY() < c.getY() + c.getHeight() && c.getY() < a.getY() + a.getHeight()) return false;
                    }
                    return true;
                });
                add(at + "press All there", 1, () -> pressLabel(tab("all")));
                sleep(5);
                check(at + "All opens", () -> screenIs("GuiConfigs") && shown().size() > 150);
                check(at + "All keeps Litematica's title", () -> title().startsWith("Litematica"));
                add(at + "Render Layers from All", 1, () -> pressLabel(fi.dy.masa.malilib.util.StringUtils.translate(layers)));
                sleep(5);
                check(at + "it opens", () -> screenIs("GuiRenderLayer"));
                add(at + "press WaveMatica there", 1, () -> pressLabel(tab("wavematica")));
                sleep(5);
                check(at + "WaveMatica opens", () -> screenIs("GuiConfigs") && shown().contains("materialListHud") && shown().size() < 10);
                check(at + "with WaveMatica's version in the title", () -> { log("INFO title: " + title()); return title().equals("WaveMatica Configs - " + ch.endte.syncmatica.Reference.MOD_VERSION); });
                shot("r" + scale + "-wavematica");
                add(at + "press Generic", 1, () -> pressLabel(fi.dy.masa.malilib.util.StringUtils.translate("litematica.gui.button.config_gui.generic")));
                sleep(5);
                check(at + "Litematica's title again", () -> title().startsWith("Litematica"));
            }
            add("close", 1, () -> { Items.scale(0); mc().setScreen(null); return true; });
            add("select sweeper for the restart", 1, () -> select("sweeper"));
            add("leave", 1, () -> { mc().world.disconnect(); mc().disconnect(); return true; });
            sleep(40);
        }

        private static boolean select(final String name)
        {
            for (final var p : pm().getAllSchematicsPlacements())
                if (p.getName().equals(name)) { pm().setSelectedSchematicPlacement(p); return true; }
            return false;
        }

        private static fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager pm()
        {
            return DataManager.getSchematicPlacementManager();
        }

        private static String title()
        {
            return ((fi.dy.masa.malilib.gui.GuiBase) mc().currentScreen).getTitleString();
        }

        private boolean own(final String name, final int offset)
        {
            final LitematicaSchematic s = SchematicHolder.getInstance().getOrLoad(schem().resolve("bedbot.litematic").toFile());
            pm().addSchematicPlacement(SchematicPlacement.createFor(s, home.add(offset, 0, 0), name, true, true), false);
            return s != null;
        }

        private boolean isSelected(final String name)
        {
            final var p = pm().getSelectedSchematicPlacement();
            log("INFO selected: " + (p == null ? null : p.getName()) + " of " + pm().getAllSchematicsPlacements().stream().map(SchematicPlacement::getName).toList());
            return p != null && p.getName().equals(name);
        }

        private void click(final String what, final int x, final boolean floor)
        {
            add("look down at x" + x + " (" + what + ")", 1, () -> {
                final BlockPos at = base.add(x, 0, 0);
                mc().player.getAbilities().flying = mc().player.isCreative(); // survival: kicked for flying
                cmd("tp @s " + (at.getX() + 0.5) + " " + (base.getY() + 2) + " " + (at.getZ() + 0.5) + " 0 90");
                return true;
            });
            add("arrived above x" + x, 200, () -> {
                final BlockPos at = base.add(x, 0, 0);
                return Math.abs(mc().player.getX() - (at.getX() + 0.5)) < 0.01 && Math.abs(mc().player.getZ() - (at.getZ() + 0.5)) < 0.01
                        && mc().player.getY() >= base.getY() && mc().player.getPitch() == 90.0F;
            });
            sleep(5);
            add("right click (" + what + ")", 1, () -> {
                final var input = (fi.dy.masa.malilib.event.InputEventHandler) fi.dy.masa.malilib.event.InputEventHandler.getInputManager();
                final var hit = mc().player.raycast(mc().player.getBlockInteractionRange(), 1.0F, false);
                log("INFO   player " + mc().player.getPos() + " pitch " + mc().player.getPitch() + " hits "
                        + (hit instanceof net.minecraft.util.hit.BlockHitResult bh ? bh.getBlockPos().subtract(base).toShortString() + " " + bh.getSide() : hit.getType())
                        + ", WaveMatica decides " + ch.endte.syncmatica.wavematica.easyplace.WaterBucket.decide(mc()).verdict()
                        + ", held keys " + fi.dy.masa.malilib.hotkeys.KeybindMulti.getActiveKeysString());
                final boolean eaten = input.onMouseClick(0, 0, 1, 1, mc());
                input.onMouseClick(0, 0, 1, 0, mc());
                if (!eaten)
                {
                    net.minecraft.client.option.KeyBinding.onKeyPressed(net.minecraft.client.util.InputUtil.Type.MOUSE.createFromCode(1));
                }
                log("INFO " + what + ": " + (eaten ? "Litematica/WaveMatica kept the click" : "vanilla uses it"));
                return true;
            });
            sleep(20);
        }

        private void reset(final ch.endte.syncmatica.wavematica.config.WaterBucketMode mode)
        {
            add("mode " + mode + ", world back to dry", 1, () -> {
                ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.EASY_PLACE_WATER_BUCKET.setOptionListValue(mode);
                cmd("setblock " + p(0, 0, 0) + " oak_slab");
                cmd("setblock " + p(2, 0, 0) + " oak_slab");
                cmd("setblock " + p(6, 0, 0) + " air");
                return true;
            });
            sleep(20);
        }

        private ch.endte.syncmatica.wavematica.config.WaterBucketMode mode()
        {
            return ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.waterBucket();
        }

        private String p(final int x, final int y, final int z)
        {
            final BlockPos at = base.add(x, y, z);
            return at.getX() + " " + at.getY() + " " + at.getZ();
        }

        private boolean wet(final int x)
        {
            final var s = mc().world.getBlockState(base.add(x, 0, 0));
            log("INFO x" + x + " = " + s);
            return s.contains(WET) && s.get(WET);
        }

        private boolean air(final int x, final int y)
        {
            final var s = mc().world.getBlockState(base.add(x, y, 0));
            if (!s.isAir()) log("INFO x" + x + " y" + y + " = " + s);
            return s.isAir();
        }

        private boolean source(final int x)
        {
            final var f = mc().world.getFluidState(base.add(x, 0, 0));
            log("INFO x" + x + " fluid = " + f);
            return f.isOf(net.minecraft.fluid.Fluids.WATER) && f.isStill();
        }

        private String tab(final String name)
        {
            return fi.dy.masa.malilib.util.StringUtils.translate("wavematica.gui.button.config_tab." + name);
        }

        private fi.dy.masa.malilib.gui.button.ButtonBase button(final String label)
        {
            final var labels = Items.labels();
            final int i = labels.indexOf(label);
            return i < 0 ? null : ((IGuiBase) mc().currentScreen).getButtons().get(i);
        }

        private boolean pressLabel(final String label)
        {
            final var b = button(label);
            if (b == null)
            {
                log("INFO no button " + label + " in " + Items.labels());
                return false;
            }
            return b.onMouseClicked(b.getX() + 2, b.getY() + 2, 0);
        }

        /** Names of the options the config screen lists right now. */
        private java.util.Set<String> shown()
        {
            final var gui = (fi.dy.masa.litematica.gui.GuiConfigs) mc().currentScreen;
            final java.util.Set<String> names = new java.util.HashSet<>();
            for (final var w : gui.getConfigs())
            {
                if (w.getConfig() != null) names.add(w.getConfig().getName());
            }
            return names;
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
        if (System.getenv("BANCO_OCULTO") != null && !hidden)
        {
            hidden = true;
            org.lwjgl.glfw.GLFW.glfwHideWindow(client.getWindow().getHandle());
        }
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
