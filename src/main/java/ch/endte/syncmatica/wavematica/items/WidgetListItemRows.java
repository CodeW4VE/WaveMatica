package ch.endte.syncmatica.wavematica.items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.math.Vec3d;

import fi.dy.masa.malilib.gui.widgets.WidgetListBase;

public class WidgetListItemRows extends WidgetListBase<ItemRow, WidgetItemRow>
{
    private final GuiItemVerifier gui;

    public WidgetListItemRows(final int x, final int y, final int width, final int height, final GuiItemVerifier gui)
    {
        super(x, y, width, height, null);
        this.browserEntryHeight = 20;
        this.gui = gui;
    }

    @Override
    protected Collection<ItemRow> getAllEntries()
    {
        final ItemVerifier items = this.gui.items();
        final List<ItemRow> rows = new ArrayList<>();

        if (items != null && this.mc.player != null)
        {
            final Vec3d player = this.mc.player.getPos();
            items.entries().stream()
                    .filter(entry -> this.gui.filter().statuses.contains(entry.status()))
                    .sorted(Comparator.comparing(ItemVerifier.Entry::status)
                                      .thenComparingDouble(entry -> entry.pos.getSquaredDistance(player)))
                    .forEach(entry -> {
                        rows.add(new ItemRow(entry, null));
                        entry.diffs().forEach(diff -> rows.add(new ItemRow(entry, diff)));
                    });
        }

        return rows;
    }

    @Override
    protected WidgetItemRow createHeaderWidget(final int x, final int y, final int listIndexStart, final int usableHeight, final int usedHeight)
    {
        return this.browserEntryHeight > usableHeight ? null : this.createListEntryWidget(x, y, -1, true, ItemRow.TITLES);
    }

    @Override
    protected WidgetItemRow createListEntryWidget(final int x, final int y, final int listIndex, final boolean isOdd, final ItemRow row)
    {
        return new WidgetItemRow(x, y, this.browserEntryWidth, this.browserEntryHeight, row, listIndex, this.gui);
    }
}
