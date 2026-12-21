package ch.endte.syncmatica.wavematica.update;

import java.util.ArrayList;
import java.util.List;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

/**
 * WaveMatica's client side of updating: the check on joining, {@code /wavematica update|version},
 * the "Update WaveMatica" button in the pause menu and, once on start, sweeping the jars earlier
 * updates left behind.
 */
public final class WaveMaticaClient implements ClientModInitializer
{
    @Override
    public void onInitializeClient()
    {
        if (FabricLoader.getInstance().isModLoaded("malilib"))
        {
            ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs.init();
            fi.dy.masa.malilib.event.TickHandler.getInstance().registerClientTickHandler(
                    ch.endte.syncmatica.wavematica.easyplace.EmptyBuckets::tick);
        }

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
                ClientCommandManager.literal("wavematica")
                        .then(ClientCommandManager.literal("update").executes(c -> {
                            VersionCheck.run();
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("skip")
                                .executes(c -> {
                                    VersionCheck.skip(null);
                                    return 1;
                                })
                                .then(ClientCommandManager.argument("version", StringArgumentType.word()).executes(c -> {
                                    VersionCheck.skip(StringArgumentType.getString(c, "version"));
                                    return 1;
                                })))
                        .then(ClientCommandManager.literal("why").executes(c -> {
                            if (FabricLoader.getInstance().isModLoaded("litematica"))
                            {
                                ch.endte.syncmatica.wavematica.easyplace.Why.print(c.getSource()::sendFeedback);
                            }
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("version").executes(c -> {
                            c.getSource().sendFeedback(Text.literal("WaveMatica " + VersionCheck.installed()));
                            return 1;
                        }))));

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof GameMenuScreen && VersionCheck.updateAvailable())
            {
                addPauseButton(screen, w, h);
            }
        });

        // JOIN fires again after every /server behind Velocity; the check itself runs once per connection.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> VersionCheck.onJoin());

        Thread sweep = new Thread(VersionCheck::sweepOldJars, "WaveMatica old jars");
        sweep.setDaemon(true);
        sweep.start();
    }

    /**
     * The bottom right corner is shared with WaveChat (Messages h-26, Music h-50, its update h-74)
     * and WaveMap (its update climbs from h-50). This one climbs in 24 px steps until nothing is
     * under it, and keeps WaveChat's update slot free even when empty: that button comes from its
     * own AFTER_INIT, which may run after this one.
     */
    private static void addPauseButton(net.minecraft.client.gui.screen.Screen screen, int w, int h)
    {
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        int x = w - 144, width = 140, height = 20;
        List<int[]> taken = new ArrayList<>();
        for (ClickableWidget b : buttons)
        {
            if (b.visible)
            {
                taken.add(new int[] {b.getX(), b.getY(), b.getWidth(), b.getHeight()});
            }
        }
        if (FabricLoader.getInstance().isModLoaded("wavechat"))
        {
            taken.add(new int[] {w - 144, h - 74, 140, 20});
        }
        int y = h - 50;
        while (y > 0 && overlaps(taken, x, y, width, height))
        {
            y -= 24;
        }
        buttons.add(ButtonWidget.builder(Text.translatable("wavematica.update.button"), b -> VersionCheck.run())
                .dimensions(x, Math.max(y, 0), width, height).build());
    }

    private static boolean overlaps(List<int[]> taken, int x, int y, int w, int h)
    {
        for (int[] r : taken)
        {
            if (x < r[0] + r[2] && r[0] < x + w && y < r[1] + r[3] && r[1] < y + h)
            {
                return true;
            }
        }
        return false;
    }
}
