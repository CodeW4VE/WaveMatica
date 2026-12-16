package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.wavematica.materials.Extras;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import fi.dy.masa.litematica.materials.MaterialListEntry;

/** WaveMatica: a row remembers how many of its items are not blocks. */
@Mixin(value = MaterialListEntry.class, remap = false)
public abstract class MixinMaterialListEntry implements Extras.Holder
{
    @Unique private Extras.Count wavematica$extras;

    @Override
    public Extras.Count wavematica$getExtras() { return this.wavematica$extras; }

    @Override
    public void wavematica$setExtras(final Extras.Count count) { this.wavematica$extras = count; }
}
