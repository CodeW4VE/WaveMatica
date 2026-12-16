package ch.endte.syncmatica.wavematica.materials;

import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import fi.dy.masa.litematica.gui.GuiMaterialList;
import fi.dy.masa.litematica.materials.MaterialListAreaAnalyzer;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonOnOff;

/** What WaveMatica draws on Litematica's material list: the two switches, and where the extra items of a row go. */
public final class MaterialButtons
{
    private static final ItemStack CHEST = new ItemStack(Items.CHEST);
    private static final ItemStack MINECART = new ItemStack(Items.MINECART);

    private MaterialButtons() { }

    public static void addTo(final GuiMaterialList gui, final List<ButtonBase> buttons)
    {
        if (gui.getMaterialList() instanceof MaterialListAreaAnalyzer)
        {
            return; // that one counts the world, not a schematic
        }

        final ButtonOnOff containers = button("containers", MaterialOptions.containers());
        final ButtonOnOff entities = button("entities", MaterialOptions.entities());
        final int width = containers.getWidth() + 1 + entities.getWidth();

        // The bottom row is free in a wide window. In a narrow one Litematica uses it too: then up, next to the title.
        int y = gui.getScreenHeight() - 22;
        int x = 12;
        int right = gui.getScreenWidth() - 12;

        for (final ButtonBase button : buttons)
        {
            if (button.getY() == y)
            {
                x = Math.max(x, button.getX() + button.getWidth() + 1);
            }
            else if (button.getY() > y - 20)
            {
                right = Math.min(right, button.getX() - 2); // "Main menu"
            }
        }
        if (x + width > right)
        {
            x = gui.getScreenWidth() - 28 - width;
            y = 2;
        }

        containers.setPosition(x, y);
        entities.setPosition(x + containers.getWidth() + 1, y);
        gui.addButton(containers, (button, mouseButton) -> {
            MaterialOptions.toggleContainers();
            refresh(gui);
        });
        gui.addButton(entities, (button, mouseButton) -> {
            MaterialOptions.toggleEntities();
            refresh(gui);
        });
    }

    private static ButtonOnOff button(final String name, final boolean on)
    {
        final ButtonOnOff button = new ButtonOnOff(0, 0, -1, false, "wavematica.gui.button.materials_" + name, on);
        button.setHoverStrings("wavematica.gui.hover.materials_" + name);
        return button;
    }

    private static void refresh(final GuiMaterialList gui)
    {
        gui.getMaterialList().reCreateMaterialList();
        gui.initGui();
    }

    /** A chest with how many go inside containers, and a minecart with how many go as entities. */
    public static void drawExtras(final DrawContext context, final TextRenderer font, final Extras.Count count, final int x, final int y, final int right)
    {
        final int next = drawCount(context, font, CHEST, count.inContainers(), x, y, right);
        drawCount(context, font, MINECART, count.asEntities(), next, y, right);
    }

    private static int drawCount(final DrawContext context, final TextRenderer font, final ItemStack icon, final int count, final int x, final int y, final int right)
    {
        final String text = String.valueOf(count);
        final int end = x + 18 + font.getWidth(text);

        if (count == 0 || end > right)
        {
            return x;
        }

        context.drawItem(icon, x, y + 3);
        context.drawText(font, text, x + 18, y + 7, 0xFFAAAAAA, false);
        return end + 8;
    }
}
