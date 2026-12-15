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

    private static final String ADDRESS = "127.0.0.1:25599";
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
            case "materiales" -> materiales();
            case "sinmankelist" -> sinMankeList();
            case "cerrado" -> cerrado();
            case "doble" -> doble();
            case "items" -> new Items().items();
            case "itemssinservux" -> new Items().itemsSinServux();
            case "itemslocal" -> new Items().itemsLocal();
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
        add("one material claimed by me", 200, () -> claimedBy(mc().getSession().getUsername()) == 2);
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
        add("checklist opens from Litematica's menu", 200, () -> screenIs("ChecklistScreen"));
        add("close from the menu", 1, () -> { mc().setScreen(null); return true; });
        add("/ml open by name", 1, () -> { cmd("ml open deco"); return true; });
        add("checklist opens by name", 400, () -> screenIs("ChecklistScreen"));
        add("filter: pending", 1, () -> press("Show: all"));
        sleep(10);
        shot("4-pendientes");
        add("close at the end", 1, () -> { mc().setScreen(null); return true; });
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

        private void placeItems()
        {
            add("load the placement", 100, () -> {
                copyIn("items.litematic");
                final LitematicaSchematic s = SchematicHolder.getInstance().getOrLoad(schem().resolve("items.litematic").toFile());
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
