package ch.endte.syncmatica.wavematica.items;

import java.util.List;
import ch.endte.syncmatica.wavematica.items.ItemVerifier.Status;
import net.minecraft.client.gui.DrawContext;

import fi.dy.masa.litematica.gui.GuiSchematicVerifier;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;

/** The way into the Items section from the Schematic Verifier. Shows how many containers are wrong as they come in. */
public class ItemsButton extends ButtonGeneric
{
    private static final int CATEGORY_ROW_Y = 42; // the row of Litematica's category buttons

    private final SchematicPlacement placement;

    private ItemsButton(final int x, final int y, final SchematicPlacement placement)
    {
        super(x, y, 20, 20, "");
        this.placement = placement;
        this.setHoverStrings(StringUtils.translate("wavematica.gui.hover.items"));
        this.updateLabel();
    }

    public static void addTo(final GuiSchematicVerifier gui, final List<ButtonBase> buttons, final SchematicPlacement placement)
    {
        int x = 12;

        for (final ButtonBase button : buttons)
        {
            if (button.getY() == CATEGORY_ROW_Y)
            {
                x = Math.max(x, button.getX() + button.getWidth() + 4);
            }
        }

        final ItemsButton items = new ItemsButton(x, CATEGORY_ROW_Y, placement);

        if (x + items.getWidth() > gui.getScreenWidth() - 4)
        {
            // Small window: next to "Main menu" at the bottom instead
            final ButtonBase menu = buttons.getLast();
            items.setPosition(menu.getX() - items.getWidth() - 4, menu.getY());
        }

        gui.addButton(items, (button, mouseButton) -> {
            final GuiItemVerifier screen = new GuiItemVerifier(placement);
            screen.setParent(gui.getParent());
            GuiBase.openGui(screen);
        });
    }

    private void updateLabel()
    {
        final ItemVerifier verifier = this.placement.hasVerifier() ? ItemVerifier.get(this.placement.getSchematicVerifier()) : null;
        final int red = verifier != null ? verifier.count(Status.WRONG_AMOUNT) : 0;
        final int yellow = verifier != null ? verifier.count(Status.WRONG_ITEM) : 0;
        String label = StringUtils.translate("wavematica.gui.button.items");

        if (red + yellow > 0)
        {
            label += " " + (red > 0 ? GuiBase.TXT_RED : GuiBase.TXT_YELLOW) + "(" + (red + yellow) + ")" + GuiBase.TXT_RST;
        }
        if (!label.equals(this.displayString))
        {
            this.setDisplayString(label);
            this.setWidth(this.getStringWidth(label) + 10);
        }
    }

    @Override
    public void render(final int mouseX, final int mouseY, final boolean selected, final DrawContext drawContext)
    {
        this.updateLabel();
        super.render(mouseX, mouseY, selected, drawContext);
    }
}
