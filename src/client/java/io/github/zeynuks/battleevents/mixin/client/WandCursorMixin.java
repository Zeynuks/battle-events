package io.github.zeynuks.battleevents.mixin.client;

import io.github.zeynuks.battleevents.client.selection.SelectionRenderer;
import io.github.zeynuks.battleevents.client.selection.SelectionSession;
import io.github.zeynuks.battleevents.network.WandCursorPayload;
import io.github.zeynuks.battleevents.selection.WandItem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Intercepts RMB-in-air so the client can send the exact cursor position as pos2,
 * instead of relying on the server to recompute it at a fixed depth.
 */
@Mixin(MultiPlayerGameMode.class)
public class WandCursorMixin {

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void onUseItemInAir(Player player, InteractionHand hand,
                                CallbackInfoReturnable<InteractionResult> ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (hand != InteractionHand.MAIN_HAND) return;
        if (!(mc.player.getMainHandItem().getItem() instanceof WandItem)) return;
        // Only intercept when pos1 is already set (waiting for pos2)
        if (SelectionSession.pos1 == null) return;

        HitResult hit = mc.hitResult;
        // If pointing at a block, useItemOn() handles it — do not intercept here
        if (hit instanceof BlockHitResult && hit.getType() == HitResult.Type.BLOCK) return;

        BlockPos cursor = SelectionRenderer.getCursorPos(mc);
        ClientPlayNetworking.send(new WandCursorPayload(false, cursor.getX(), cursor.getY(), cursor.getZ()));
        ci.setReturnValue(InteractionResult.SUCCESS);
    }
}
