package ch.endte.syncmatica.litematica.gui;

import java.util.ArrayList;
import ch.endte.syncmatica.Context;
import ch.endte.syncmatica.Syncmatica;
import ch.endte.syncmatica.communication.ClientCommunicationManager;
import ch.endte.syncmatica.communication.ExchangeTarget;
import ch.endte.syncmatica.data.ServerPlacement;
import ch.endte.syncmatica.litematica.LitematicManager;
import ch.endte.syncmatica.network.PacketType;
import ch.endte.syncmatica.wavematica.WaveMatica;
import io.netty.buffer.Unpooled;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.network.PacketByteBuf;

import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.gui.widgets.WidgetListEntryBase;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.StringUtils;


public class WidgetSyncmaticaServerPlacementEntry extends WidgetListEntryBase<ServerPlacement> {

    private final ServerPlacement placement;
    private final boolean isOdd;
    // Left edge of the leftmost button: the name is cut there so no button covers it
    private final int buttonsLeft;

    public WidgetSyncmaticaServerPlacementEntry(final int x, int y, final int width, final int height, final ServerPlacement entry,
                                                final int listIndex) {
        super(x, y, width, height, entry, listIndex);
        placement = entry;
        isOdd = (listIndex % 2 == 1);
        y += 1;

        int posX = x + width;
        int len;
        ButtonListener listener;
        String text;

        text = StringUtils.translate("syncmatica.gui.button.remove");
        len = getStringWidth(text) + 10;
        posX -= (len + 2);
        listener = new ButtonListener(ButtonListener.Type.REMOVE, this);
        addButton(new ButtonGeneric(posX, y, len, 20, text), listener);

        // WaveMatica: "Materials" opens the shared material list of this schematic in MankeList (checklist,
        // claims, Discord board). Only when the server runs MankeList; upstream it never did anything.
        if (WaveMatica.serverHasMaterialLists())
        {
            text = StringUtils.translate("syncmatica.gui.button.material_gathering_placement");
            len = getStringWidth(text) + 10;
            posX -= (len + 2);
            final ButtonGeneric materials = new ButtonGeneric(posX, y, len, 20, text);
            materials.setHoverStrings(StringUtils.translate("wavematica.gui.hover.materials"));
            addButton(materials, new ButtonListener(ButtonListener.Type.MATERIAL_GATHERING, this));
        }

        // WaveMatica: "Download" saves a real copy into schematics/ (off when you already have that exact file)
        text = StringUtils.translate("syncmatica.gui.button.download");
        len = getStringWidth(text) + 10;
        posX -= (len + 2);
        final ButtonGeneric download = new ButtonGeneric(posX, y, len, 20, text);
        final boolean haveIt = WaveMatica.hasOwnCopy(placement);
        download.setEnabled(!haveIt && !WaveMatica.isFetching(placement));
        download.setHoverStrings(StringUtils.translate(haveIt ? "wavematica.gui.hover.download_have" : "wavematica.gui.hover.download"));
        addButton(download, new ButtonListener(ButtonListener.Type.DOWNLOAD, this));

        // "Load" shows it right away, fetching the file into WaveMatica's hidden cache first if needed
        final ArrayList<IButtonType> multi = new ArrayList<>();
        multi.add(new BaseButtonType("syncmatica.gui.button.downloading"
                , () -> WaveMatica.isFetching(placement)
                , null));
        multi.add(new BaseButtonType("syncmatica.gui.button.load",
                () -> !LitematicManager.getInstance().isRendered(placement),
                new ButtonListener(ButtonListener.Type.LOAD, this)));
        multi.add(new BaseButtonType("syncmatica.gui.button.unload",
                () -> LitematicManager.getInstance().isRendered(placement),
                new ButtonListener(ButtonListener.Type.UNLOAD, this)));

        final ButtonGeneric button = new MultiTypeButton(posX, y, true, multi);
        addButton(button, null);
        buttonsLeft = button.getX();
    }

    @Override
    public void render(int mouseX, int mouseY, boolean selected, DrawContext drawContext) {
        // Source: WidgetSchematicEntry
        RenderUtils.color(1f, 1f, 1f, 1f);

        // Draw a lighter background for the hovered and the selected entry
        if (selected || isMouseOver(mouseX, mouseY)) {
            RenderUtils.drawRect(x, y, width, height, 0x70FFFFFF);
        } else if (isOdd) {
            RenderUtils.drawRect(x, y, width, height, 0x20FFFFFF);
        }
        // Draw a slightly lighter background for even entries
        else {
            RenderUtils.drawRect(x, y, width, height, 0x50FFFFFF);
        }

        String schematicName = placement.getName();
        final int room = buttonsLeft - 4 - (x + 20);
        if (getStringWidth(schematicName) > room)
        {
            while (!schematicName.isEmpty() && getStringWidth(schematicName + "...") > room)
            {
                schematicName = schematicName.substring(0, schematicName.length() - 1);
            }
            schematicName = schematicName + "...";
        }
        drawString(x + 20, y + 7, 0xFFFFFFFF, schematicName, drawContext);
        drawSubWidgets(mouseX, mouseY, drawContext);
    }

    private static class ButtonListener implements IButtonActionListener {

        Type type;
        WidgetSyncmaticaServerPlacementEntry placement;

        public ButtonListener(final Type type, final WidgetSyncmaticaServerPlacementEntry placement) {
            this.type = type;
            this.placement = placement;
        }

        @Override
        public void actionPerformedWithButton(final ButtonBase button, final int arg1) {
            if (type == null) {
                return;
            }
            button.setEnabled(false);
            type.onAction(placement);
        }

        public enum Type {
            LOAD() {
                @Override
                void onAction(final WidgetSyncmaticaServerPlacementEntry placement) {
                    WaveMatica.load(placement.placement);
                }
            },
            UNLOAD() {
                @Override
                void onAction(final WidgetSyncmaticaServerPlacementEntry placement) {
                    LitematicManager.getInstance().unrenderSyncmatic(placement.placement);
                }
            },
            DOWNLOAD() {
                @Override
                void onAction(final WidgetSyncmaticaServerPlacementEntry placement) {
                    WaveMatica.saveCopy(placement.placement);
                }
            },
            REMOVE() {
                @Override
                void onAction(final WidgetSyncmaticaServerPlacementEntry placement) {
                    final Context con = LitematicManager.getInstance().getActiveContext();
                    final ExchangeTarget server = ((ClientCommunicationManager) con.getCommunicationManager()).getServer();
                    final PacketByteBuf packetBuf = new PacketByteBuf(Unpooled.buffer());
                    packetBuf.writeUuid(placement.placement.getId());
                    server.sendPacket(PacketType.REMOVE_SYNCMATIC, packetBuf, LitematicManager.getInstance().getActiveContext());
                }
            },
            MATERIAL_GATHERING() {
                @Override
                void onAction(final WidgetSyncmaticaServerPlacementEntry placement) {
                    WaveMatica.openMaterials(placement.placement);
                }
            };

            abstract void onAction(WidgetSyncmaticaServerPlacementEntry placement);
        }

    }
}
