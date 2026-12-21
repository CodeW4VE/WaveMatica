package ch.endte.syncmatica.wavematica.easyplace;

import java.util.function.Consumer;
import ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs;
import ch.endte.syncmatica.wavematica.easyplace.WaterBucket.Decision;
import ch.endte.syncmatica.wavematica.update.VersionCheck;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import fi.dy.masa.litematica.config.Configs;

/**
 * {@code /wavematica why}: what WaveMatica makes of the block you are looking at with a water bucket,
 * and why. So a "it does not let me" from someone else's game is one pasted line, not a guess.
 */
public final class Why
{
    private Why() { }

    public static void print(final Consumer<Text> out)
    {
        final MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null)
        {
            return;
        }
        final Decision d = WaterBucket.holding(mc) ? WaterBucket.decide(mc) : WaterBucket.judge(mc);
        out.accept(Text.literal("WaveMatica " + VersionCheck.installed()
                + " | easyPlaceMode " + (Configs.Generic.EASY_PLACE_MODE.getBooleanValue() ? "on" : "off")
                + " | easyPlaceWaterBucketBehaviour " + WaveMaticaConfigs.waterBucket().getStringValue()).formatted(Formatting.GRAY));
        out.accept(Text.literal("hand: " + mc.player.getMainHandStack().getItem() + " / off hand: " + mc.player.getOffHandStack().getItem()
                + (WaterBucket.holding(mc) ? "" : " (as if it were a water bucket)")).formatted(Formatting.GRAY));
        if (d.clicked() != null)
        {
            out.accept(Text.literal("looking at " + pos(d.clicked()) + ", the water goes to " + pos(d.target())).formatted(Formatting.GRAY));
            out.accept(Text.literal("schematic: " + state(d.wanted()) + " | world: " + state(d.now())).formatted(Formatting.GRAY));
        }
        final Formatting color = switch (d.verdict())
        {
            case POUR -> Formatting.GREEN;
            case REFUSE -> Formatting.RED;
            case NOT_OURS -> Formatting.YELLOW;
        };
        out.accept(Text.literal(d.verdict() + ": " + d.reasonText()).formatted(color));
    }

    private static String pos(final BlockPos p)
    {
        return p == null ? "-" : p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static String state(final BlockState s)
    {
        return s == null ? "-" : s.toString().replace("Block{minecraft:", "").replace("}", "");
    }
}
