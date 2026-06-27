package io.github.zeynuks.battleevents.mixin;

import io.github.zeynuks.battleevents.selection.SelectionManager;
import io.github.zeynuks.battleevents.selection.WandItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents the wand from being dropped while the player is in selection or place mode. */
@Mixin(ServerPlayer.class)
public abstract class WandDropMixin {

    @Inject(
        method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
        at = @At("HEAD"),
        cancellable = true
    )
    private void battleevents$preventWandDrop(ItemStack stack, boolean throwRandomly,
                                               boolean retainOwnership,
                                               CallbackInfoReturnable<ItemEntity> cir) {
        if (!(stack.getItem() instanceof WandItem)) return;
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (!SelectionManager.isInAnyMode(self)) return;
        cir.setReturnValue(null);
    }
}
