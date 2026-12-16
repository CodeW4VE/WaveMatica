package ch.endte.syncmatica.litematica_mixin;

import ch.endte.syncmatica.wavematica.items.ItemVerifier;
import ch.endte.syncmatica.wavematica.materials.PlacementExtras;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import fi.dy.masa.litematica.data.EntitiesDataStorage;

/** WaveMatica: every container the server tells Litematica about also reaches the item check and the material list. */
@Mixin(value = EntitiesDataStorage.class, remap = false)
public abstract class MixinEntitiesDataStorage
{
    @Inject(method = "handleBlockEntityData", at = @At("HEAD"))
    private void wavematica$onData(final BlockPos pos, final NbtCompound nbt, final Identifier type, final CallbackInfoReturnable<BlockEntity> cir)
    {
        ItemVerifier.onBlockEntityData(pos, nbt);
        PlacementExtras.onBlockEntityData(pos, nbt);
    }

    @Inject(method = "handleEntityData", at = @At("HEAD"))
    private void wavematica$onEntityData(final int id, final NbtCompound nbt, final CallbackInfoReturnable<Entity> cir)
    {
        PlacementExtras.onEntityData(id, nbt);
    }
}
