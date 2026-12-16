package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.wavematica.materials.Extras;
import ch.endte.syncmatica.wavematica.materials.MaterialButtons;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.DrawContext;

import fi.dy.masa.litematica.gui.widgets.WidgetMaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.malilib.gui.widgets.WidgetListEntrySortable;

/** WaveMatica: next to the counts of a row, how many of them go in containers and how many are entities. */
@Mixin(value = WidgetMaterialListEntry.class, remap = false)
public abstract class MixinWidgetMaterialListEntry extends WidgetListEntrySortable<MaterialListEntry>
{
    @Shadow @Final private MaterialListEntry entry;

    private MixinWidgetMaterialListEntry() { super(0, 0, 0, 0, null, 0); }

    @Inject(method = "render", at = @At("TAIL"))
    private void wavematica$drawExtras(final int mouseX, final int mouseY, final boolean selected, final DrawContext context, final CallbackInfo ci)
    {
        final Extras.Count count = this.entry != null ? ((Extras.Holder) this.entry).wavematica$getExtras() : null;

        if (count != null)
        {
            final int right = this.subWidgets.isEmpty() ? this.x + this.width : this.subWidgets.getFirst().getX();
            MaterialButtons.drawExtras(context, this.textRenderer, count, this.getColumnPosX(4), this.y, right - 2);
        }
    }
}
