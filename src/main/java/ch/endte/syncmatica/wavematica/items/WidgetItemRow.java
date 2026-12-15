package ch.endte.syncmatica.wavematica.items;

import ch.endte.syncmatica.wavematica.items.ItemVerifier.SlotDiff;
import ch.endte.syncmatica.wavematica.items.ItemVerifier.Status;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.widgets.WidgetListEntryBase;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.StringUtils;

public class WidgetItemRow extends WidgetListEntryBase<ItemRow>
{
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFA0A0A0;
    private static final int RED = 0xFFFF5555;
    private static final int YELLOW = 0xFFFFFF55;
    private static final int AQUA = 0xFF55FFFF;
    private static final int SLOT_COLUMN = 60;

    private final GuiItemVerifier gui;
    private final int expectedX;
    private final int foundX;
    private final int columnWidth;

    public WidgetItemRow(final int x, final int y, final int width, final int height, final ItemRow row, final int listIndex, final GuiItemVerifier gui)
    {
        super(x, y, width, height, row, listIndex);
        this.gui = gui;
        this.columnWidth = (width - SLOT_COLUMN) / 2;
        this.expectedX = x + SLOT_COLUMN;
        this.foundX = this.expectedX + this.columnWidth;
    }

    /** Clicking a container (or one of its slots) leaves only the picked ones marked in the world. */
    @Override
    protected boolean onMouseClickedImpl(final int mouseX, final int mouseY, final int mouseButton)
    {
        final ItemVerifier items = this.gui.items();

        if (items == null || this.entry.entry() == null)
        {
            return false;
        }

        items.toggleSelected(this.entry.entry());
        this.gui.warnIfOverlayIsOff();
        return true;
    }

    @Override
    public void render(final int mouseX, final int mouseY, final boolean selected, final DrawContext drawContext)
    {
        if (this.entry.entry() == null)
        {
            final int textY = this.y + 6;
            RenderUtils.drawRect(this.x, this.y, this.width, this.height, 0xA0101010);
            this.drawString(this.x + 4, textY, WHITE, bold("wavematica.gui.label.items.slot"), drawContext);
            this.drawString(this.expectedX, textY, WHITE, bold("litematica.gui.label.schematic_verifier.expected"), drawContext);
            this.drawString(this.foundX, textY, WHITE, bold("litematica.gui.label.schematic_verifier.found"), drawContext);
            return;
        }

        final ItemVerifier items = this.gui.items();
        final boolean picked = items != null && items.isSelected(this.entry.entry());
        final boolean container = this.entry.diff() == null;
        RenderUtils.drawRect(this.x, this.y, this.width, this.height,
                             picked ? 0xA0707070 : this.isMouseOver(mouseX, mouseY) ? 0xA0505050 : container ? 0xA0383838 : 0xA0181818);

        if (container)
        {
            this.renderContainer(drawContext);
        }
        else
        {
            this.renderSlot(this.entry.diff(), drawContext);
        }

        RenderUtils.color(1f, 1f, 1f, 1f);
    }

    private void renderContainer(final DrawContext drawContext)
    {
        final ItemVerifier.Entry container = this.entry.entry();
        final int textY = this.y + 6;
        final String status = switch (container.status())
        {
            case WRONG_AMOUNT, WRONG_ITEM -> StringUtils.translate("wavematica.gui.label.items.slots_wrong", container.diffs().size());
            case NO_ANSWER -> StringUtils.translate("wavematica.gui.label.items.no_answer");
            case NOT_BUILT -> StringUtils.translate("wavematica.gui.label.items.not_built");
            case WAITING -> StringUtils.translate("wavematica.gui.label.items.waiting");
            case OK -> "";
        };
        final int statusX = this.x + this.width - this.getStringWidth(status) - 6;
        final String coords = container.pos.getX() + " " + container.pos.getY() + " " + container.pos.getZ();
        final int coordsWidth = this.getStringWidth(coords);
        final String name = this.fit(container.state.getBlock().getName().getString(), statusX - this.x - 24 - coordsWidth - 16);

        drawContext.drawItem(new ItemStack(container.state.getBlock()), this.x + 4, this.y + 2);
        this.drawString(this.x + 24, textY, WHITE, name, drawContext);
        this.drawString(this.x + 24 + this.getStringWidth(name) + 8, textY, GRAY, coords, drawContext);
        this.drawString(statusX, textY, color(container.status()), status, drawContext);
    }

    private void renderSlot(final SlotDiff diff, final DrawContext drawContext)
    {
        this.drawString(this.x + 24, this.y + 6, GRAY, String.valueOf(diff.slot() + 1), drawContext);
        this.renderStack(diff.expected(), this.expectedX, WHITE, "", drawContext);
        // Same box, same amount of boxes: what differs is inside
        final boolean inside = diff.expected().isOf(diff.found().getItem()) && diff.expected().getCount() == diff.found().getCount() &&
                               diff.expected().contains(DataComponentTypes.CONTAINER);
        this.renderStack(diff.found(), this.foundX, color(diff.status()),
                         inside ? " " + StringUtils.translate("wavematica.gui.label.items.inside") : "", drawContext);
    }

    private void renderStack(final ItemStack stack, final int stackX, final int color, final String suffix, final DrawContext drawContext)
    {
        if (stack.isEmpty())
        {
            this.drawString(stackX + 20, this.y + 6, color, StringUtils.translate("wavematica.gui.label.items.empty"), drawContext);
            return;
        }

        drawContext.drawItem(stack, stackX, this.y + 2);
        final String text = stack.getCount() + "x " + stack.getItem().getName(stack).getString() + suffix;
        this.drawString(stackX + 20, this.y + 6, color, this.fit(text, this.columnWidth - 24), drawContext);
    }

    @Override
    public void postRenderHovered(final int mouseX, final int mouseY, final boolean selected, final DrawContext drawContext)
    {
        final SlotDiff diff = this.entry.diff();

        if (diff != null && mouseX >= this.expectedX)
        {
            final ItemStack stack = mouseX >= this.foundX ? diff.found() : diff.expected();

            if (!stack.isEmpty())
            {
                drawContext.drawItemTooltip(this.textRenderer, stack, mouseX, mouseY);
            }
        }
    }

    private static int color(final Status status)
    {
        return switch (status)
        {
            case WRONG_AMOUNT -> RED;
            case WRONG_ITEM -> YELLOW;
            default -> AQUA;
        };
    }

    private static String bold(final String key)
    {
        return GuiBase.TXT_BOLD + StringUtils.translate(key) + GuiBase.TXT_RST;
    }

    private String fit(final String text, final int room)
    {
        return this.getStringWidth(text) <= room ? text
                : this.textRenderer.trimToWidth(text, Math.max(0, room - this.getStringWidth("..."))) + "...";
    }
}
