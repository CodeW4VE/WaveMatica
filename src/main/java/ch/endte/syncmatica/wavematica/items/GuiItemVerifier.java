package ch.endte.syncmatica.wavematica.items;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import ch.endte.syncmatica.wavematica.items.ItemVerifier.Source;
import ch.endte.syncmatica.wavematica.items.ItemVerifier.Status;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import fi.dy.masa.litematica.config.Configs;
import fi.dy.masa.litematica.config.Hotkeys;
import fi.dy.masa.litematica.gui.GuiMainMenu.ButtonListenerChangeMenu;
import fi.dy.masa.litematica.gui.GuiSchematicVerifier;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.verifier.SchematicVerifier;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import fi.dy.masa.malilib.config.ConfigManager;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import fi.dy.masa.malilib.util.StringUtils;

/** The "Items" section of the Schematic Verifier: which containers do not hold what the schematic says. */
public class GuiItemVerifier extends GuiListBase<ItemRow, WidgetItemRow, WidgetListItemRows>
{
    private static final long REFRESH_MS = 500;

    public enum Filter
    {
        ALL("all", GuiBase.TXT_WHITE, EnumSet.complementOf(EnumSet.of(Status.OK))),
        AMOUNT("amount", GuiBase.TXT_RED, EnumSet.of(Status.WRONG_AMOUNT)),
        ITEM("item", GuiBase.TXT_YELLOW, EnumSet.of(Status.WRONG_ITEM)),
        UNCHECKED("unchecked", GuiBase.TXT_AQUA, EnumSet.of(Status.NO_ANSWER, Status.NOT_BUILT, Status.WAITING));

        private final String key;
        private final String color;
        public final Set<Status> statuses;

        Filter(final String key, final String color, final Set<Status> statuses)
        {
            this.key = "wavematica.gui.button.items_filter." + key;
            this.color = color;
            this.statuses = statuses;
        }
    }

    // static to remember it over GUI close/open cycles, like Litematica does
    private static Filter filter = Filter.ALL;

    private final SchematicPlacement placement;
    private final SchematicVerifier verifier;
    private int shownRevision = -1;
    private Source shownSource;
    private long lastRefresh;

    public GuiItemVerifier(final SchematicPlacement placement)
    {
        super(10, 60);
        this.title = StringUtils.translate("wavematica.gui.title.items", placement.getName());
        this.placement = placement;
        this.verifier = placement.getSchematicVerifier();
    }

    @Nullable
    public ItemVerifier items()
    {
        return ItemVerifier.get(this.verifier);
    }

    public Filter filter()
    {
        return filter;
    }

    @Override
    protected int getBrowserWidth()
    {
        return this.width - 20;
    }

    @Override
    protected int getBrowserHeight()
    {
        return this.height - 118;
    }

    @Override
    protected WidgetListItemRows createListWidget(final int listX, final int listY)
    {
        return new WidgetListItemRows(listX, listY, this.getBrowserWidth(), this.getBrowserHeight(), this);
    }

    @Override
    public void initGui()
    {
        super.initGui();

        final ItemVerifier items = this.items();
        this.shownRevision = items != null ? items.revision() : -1;
        this.shownSource = ItemVerifier.source();
        this.lastRefresh = System.currentTimeMillis();

        int x = 12;
        x += this.button(x, 20, "wavematica.gui.button.items_blocks", true, "wavematica.gui.hover.items_blocks", this::openBlocks);

        if (items == null)
        {
            x += this.button(x, 20, "litematica.gui.button.schematic_verifier.start", true, null, this::start);
        }
        else
        {
            x += this.button(x, 20, "wavematica.gui.button.items_recheck", items.total() > 0 && this.shownSource.isReady(),
                             "wavematica.gui.hover.items_recheck", items::recheck);
        }

        x += this.button(x, 20, ItemVerifier.isShownInWorld() ? "wavematica.gui.button.items_shown" : "wavematica.gui.button.items_hidden",
                         true, "wavematica.gui.hover.items_shown", this::toggleShown);

        if (this.shownSource == Source.SYNC_OFF)
        {
            this.button(x, 20, "wavematica.gui.button.items_sync_on", true, "wavematica.gui.hover.items_sync_on", this::turnSyncOn);
        }

        x = 12;

        for (final Filter option : Filter.values())
        {
            final int count = items != null ? option.statuses.stream().mapToInt(items::count).sum() : 0;
            final String label = option.color + StringUtils.translate(option.key, count) + GuiBase.TXT_RST;
            x += this.rawButton(x, 42, label, filter != option, null, () -> {
                filter = option;
                this.getListWidget().resetScrollbarPosition();
            });
        }

        int y = this.height - 56;

        for (final String line : this.statusLines(items))
        {
            this.addLabel(12, y, this.width - 24, 10, 0xFFF0F0F0, line);
            y += 11;
        }

        final ButtonListenerChangeMenu.ButtonType type = ButtonListenerChangeMenu.ButtonType.MAIN_MENU;
        final String label = StringUtils.translate(type.getLabelKey());
        final int buttonWidth = this.getStringWidth(label) + 20;
        this.addButton(new ButtonGeneric(this.width - buttonWidth - 10, this.height - 22, buttonWidth, 20, label),
                       new ButtonListenerChangeMenu(type, this.getParent()));
    }

    /** At most 3 lines: how it is going, and whatever keeps it from being complete. */
    private List<String> statusLines(@Nullable final ItemVerifier items)
    {
        final List<String> lines = new ArrayList<>();

        if (items == null)
        {
            lines.add(StringUtils.translate("wavematica.gui.label.items.not_started"));
        }
        else
        {
            final int checked = items.count(Status.OK) + items.count(Status.WRONG_AMOUNT) + items.count(Status.WRONG_ITEM);
            lines.add(StringUtils.translate("wavematica.gui.label.items.progress", checked, items.total(), items.count(Status.OK)));
        }

        if (ItemVerifier.schematicLoadsWithoutItems())
        {
            lines.add(GuiBase.TXT_GOLD + StringUtils.translate("wavematica.gui.label.items.paste_ignores"));
        }
        if (this.shownSource == Source.SYNC_OFF)
        {
            lines.add(GuiBase.TXT_GOLD + StringUtils.translate("wavematica.gui.label.items.sync_off"));
        }
        else if (this.shownSource == Source.NO_SERVUX)
        {
            lines.add(GuiBase.TXT_GOLD + StringUtils.translate("wavematica.gui.label.items.no_servux"));
        }
        else if (items != null && items.chunksLeft() > 0)
        {
            lines.add(GuiBase.TXT_GOLD + StringUtils.translate("wavematica.gui.label.items.chunks_left", items.chunksLeft()));
        }

        return lines;
    }

    private int button(final int x, final int y, final String key, final boolean enabled, @Nullable final String hoverKey, final Runnable action)
    {
        return this.rawButton(x, y, StringUtils.translate(key), enabled, hoverKey, action);
    }

    private int rawButton(final int x, final int y, final String label, final boolean enabled, @Nullable final String hoverKey, final Runnable action)
    {
        final int width = this.getStringWidth(label) + 10;
        final ButtonGeneric button = new ButtonGeneric(x, y, width, 20, label);
        button.setEnabled(enabled);

        if (hoverKey != null)
        {
            button.setHoverStrings(StringUtils.translate(hoverKey));
        }

        final IButtonActionListener listener = (pressed, mouseButton) -> {
            action.run();

            if (this.mc.currentScreen == this)
            {
                this.initGui();
            }
        };
        this.addButton(button, listener);
        return width + 4;
    }

    private void openBlocks()
    {
        final GuiSchematicVerifier screen = new GuiSchematicVerifier(this.placement);
        screen.setParent(this.getParent());
        GuiBase.openGui(screen);
    }

    private void start()
    {
        final WorldSchematic schematicWorld = SchematicWorldHandler.getSchematicWorld();

        if (schematicWorld == null)
        {
            this.addMessage(MessageType.ERROR, "litematica.error.generic.schematic_world_not_loaded");
            return;
        }

        this.verifier.startVerification(this.mc.world, schematicWorld, this.placement, () -> {
            if (MinecraftClient.getInstance().currentScreen instanceof GuiSchematicVerifier screen)
            {
                screen.onTaskCompleted();
            }
        });
    }

    private void toggleShown()
    {
        ItemVerifier.toggleShownInWorld();
        this.warnIfOverlayIsOff();
    }

    private void turnSyncOn()
    {
        Configs.Generic.ENTITY_DATA_SYNC.setBooleanValue(true);
        ConfigManager.getInstance().onConfigsChanged(fi.dy.masa.litematica.Reference.MOD_ID);
    }

    void warnIfOverlayIsOff()
    {
        if (ItemVerifier.isShownInWorld() && !Configs.InfoOverlays.VERIFIER_OVERLAY_ENABLED.getBooleanValue())
        {
            this.addMessage(MessageType.WARNING, "litematica.message.warn.schematic_verifier.overlay_disabled",
                            Configs.InfoOverlays.VERIFIER_OVERLAY_ENABLED.getName(),
                            Hotkeys.TOGGLE_VERIFIER_OVERLAY_RENDERING.getName(),
                            Hotkeys.TOGGLE_VERIFIER_OVERLAY_RENDERING.getKeybind().getKeysDisplayString());
        }
    }

    @Override
    public void drawContents(final DrawContext drawContext, final int mouseX, final int mouseY, final float partialTicks)
    {
        final ItemVerifier items = this.items();
        final int revision = items != null ? items.revision() : -1;

        // Answers keep coming in while the screen is open
        if ((revision != this.shownRevision || ItemVerifier.source() != this.shownSource) && System.currentTimeMillis() - this.lastRefresh > REFRESH_MS)
        {
            this.initGui();
        }

        super.drawContents(drawContext, mouseX, mouseY, partialTicks);
    }
}
