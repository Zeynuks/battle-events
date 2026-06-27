package io.github.zeynuks.battleevents.mixin;

import io.github.zeynuks.battleevents.runtime.RegionRuleEnforcer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class BoundaryGuardMixin {

    @Shadow public ServerPlayer player;

    @Shadow public abstract void teleport(PositionMoveRotation change, Set<Relative> relatives);

    /** Last time (ms) each player received an actionbar barrier notification. */
    private static final Map<UUID, Long> lastNotify = new HashMap<>();

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void battleevents$onMovePlayer(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (player.isCreative() || player.isSpectator()) return;
        if (!packet.hasPosition()) return;

        double nx = packet.getX(player.getX());
        double ny = packet.getY(player.getY());
        double nz = packet.getZ(player.getZ());

        ResourceKey<Level> dim = player.level().dimension();

        boolean enteringBuilt = RegionRuleEnforcer.isInsideBuiltRegion(dim, nx, ny, nz)
                && !RegionRuleEnforcer.isInsideBuiltRegion(dim, player.getX(), player.getY(), player.getZ());

        if (!enteringBuilt) return;

        // Rubber-band the client back to the current safe position.
        teleport(PositionMoveRotation.of(player), Set.of());
        ci.cancel();

        // Throttled actionbar feedback — once per 2 seconds.
        UUID id = player.getUUID();
        long now = System.currentTimeMillis();
        if (now - lastNotify.getOrDefault(id, 0L) >= 2000L) {
            lastNotify.put(id, now);
            player.displayClientMessage(
                    Component.translatable("battleevents.guard.barrier"), true);
        }
    }
}
