package ch.endte.syncmatica.wavematica.easyplace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import ch.endte.syncmatica.wavematica.config.WaveMaticaConfigs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * After Easy Place pours water in survival, the empty buckets go together (they stack to 16)
 * instead of one per slot all over the inventory (Hugo's request: with Tweakeroo's hand restock the
 * inventory ends up full of single empty buckets). The same inventory clicks Tweakeroo uses, with
 * no screen open, a few ticks after the pour so the server already sent the empty bucket.
 */
public final class EmptyBuckets
{
    private static final int WAIT_TICKS = 4;
    private static int countdown = -1;

    private EmptyBuckets() { }

    public static void afterPour()
    {
        if (WaveMaticaConfigs.EASY_PLACE_STACK_EMPTY_BUCKETS.getBooleanValue())
        {
            countdown = WAIT_TICKS;
        }
    }

    public static void tick(final MinecraftClient mc)
    {
        if (countdown < 0 || --countdown > 0)
        {
            return;
        }
        countdown = -1;
        stack(mc);
    }

    /** @return how many merges it did */
    public static int stack(final MinecraftClient mc)
    {
        if (mc.player == null || mc.interactionManager == null || mc.player.isCreative() || mc.currentScreen != null)
        {
            return 0;
        }
        final PlayerScreenHandler handler = mc.player.playerScreenHandler;
        if (mc.player.currentScreenHandler != handler || !handler.getCursorStack().isEmpty())
        {
            return 0;
        }
        int merges = 0;
        for (int guard = 0; guard < 40; guard++)
        {
            // main inventory 9..35 and hotbar 36..44 of the player's own screen
            final List<Integer> slots = new ArrayList<>();
            for (int i = PlayerScreenHandler.INVENTORY_START; i < PlayerScreenHandler.HOTBAR_END; i++)
            {
                if (handler.getSlot(i).getStack().isOf(Items.BUCKET))
                {
                    slots.add(i);
                }
            }
            if (slots.size() < 2)
            {
                break;
            }
            slots.sort(Comparator.comparingInt((Integer i) -> handler.getSlot(i).getStack().getCount()).reversed());
            final Integer into = slots.stream().filter(i -> {
                final var s = handler.getSlot(i).getStack();
                return s.getCount() < s.getMaxCount();
            }).findFirst().orElse(null);
            if (into == null)
            {
                break;
            }
            final int from = slots.get(slots.size() - 1);
            if (from == into)
            {
                break;
            }
            mc.interactionManager.clickSlot(handler.syncId, from, 0, SlotActionType.PICKUP, mc.player);
            mc.interactionManager.clickSlot(handler.syncId, into, 0, SlotActionType.PICKUP, mc.player);
            if (!handler.getCursorStack().isEmpty())
            {
                mc.interactionManager.clickSlot(handler.syncId, from, 0, SlotActionType.PICKUP, mc.player);
                break;
            }
            merges++;
        }
        return merges;
    }
}
