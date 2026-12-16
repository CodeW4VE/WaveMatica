package ch.endte.syncmatica.litematica_mixin;

import java.util.List;
import ch.endte.syncmatica.wavematica.materials.PlacementExtras;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.util.math.ChunkPos;

import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.scheduler.tasks.TaskCountBlocksBase;
import fi.dy.masa.litematica.scheduler.tasks.TaskCountBlocksPlacement;
import fi.dy.masa.litematica.scheduler.tasks.TaskProcessChunkBase;

/** WaveMatica: container items and entities in the material list of a placement, counted along with its blocks. */
@Mixin(value = TaskCountBlocksBase.class, remap = false)
public abstract class MixinTaskCountBlocksBase extends TaskProcessChunkBase
{
    @Unique private PlacementExtras wavematica$extras;

    private MixinTaskCountBlocksBase(final String name) { super(name); }

    @Inject(method = "processChunk", at = @At("RETURN"))
    private void wavematica$countChunk(final ChunkPos pos, final CallbackInfoReturnable<Boolean> cir)
    {
        if ((Object) this instanceof TaskCountBlocksPlacement)
        {
            if (this.wavematica$extras == null)
            {
                this.wavematica$extras = new PlacementExtras(this.clientWorld, this.schematicWorld);
            }

            this.wavematica$extras.countChunk(pos, this.getBoxesInChunk(pos));
        }
    }

    /** The list is not ready until the server has said what the containers hold. */
    @Override
    public boolean execute()
    {
        this.finished = super.execute() && (this.wavematica$extras == null || this.wavematica$extras.isDone());
        return this.finished;
    }

    @ModifyArg(method = "onStop", at = @At(value = "INVOKE", target = "Lfi/dy/masa/litematica/materials/IMaterialList;setMaterialListEntries(Ljava/util/List;)V"))
    private List<MaterialListEntry> wavematica$addExtras(final List<MaterialListEntry> list)
    {
        return this.wavematica$extras == null ? list : this.wavematica$extras.result().addTo(list);
    }

    @Inject(method = "onStop", at = @At("RETURN"))
    private void wavematica$stop(final CallbackInfo ci)
    {
        if (this.wavematica$extras != null)
        {
            this.wavematica$extras.stop();
        }
    }
}
