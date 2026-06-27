package io.github.zeynuks.battleevents.mixin.client;

import io.github.zeynuks.battleevents.client.selection.SelectionSession;
import io.github.zeynuks.battleevents.selection.WandItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ScrollWheelHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Intercepts mouse-wheel scroll while holding the wand after pos1 is set and
 * the cursor is in air, adjusting the air-projection depth instead of changing
 * the hotbar selection.
 */
@Mixin(ScrollWheelHandler.class)
public class ScrollDepthMixin {

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void onScroll(double xScroll, double yScroll, CallbackInfoReturnable<Vector2i> ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        if (!(mc.player.getMainHandItem().getItem() instanceof WandItem)) return;
        if (SelectionSession.pos1 == null) return; // only after pos1 is set

        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult && hit.getType() == HitResult.Type.BLOCK) return;

        int delta = yScroll > 0 ? 1 : -1;
        SelectionSession.airDepth = Math.max(1, Math.min(64, SelectionSession.airDepth + delta));
        mc.player.displayClientMessage(
            Component.literal("§e[BattleEvents] §fDepth: " + SelectionSession.airDepth + " blocks"),
            true);
        ci.setReturnValue(new Vector2i(0, 0)); // suppress hotbar change
    }
}
