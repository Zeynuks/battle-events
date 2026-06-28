package io.github.zeynuks.battleevents.runtime;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;

/**
 * Enforces interaction rules inside event regions:
 *  - BUILT: blocks ALL block interactions for all players.
 *  - ACTIVE: enforces per-event flags (allowBlockEdit, allowPvp, allowExplosions).
 */
public final class InteractionGuard {

    private InteractionGuard() {}

    private static final Component BLOCKED_MSG =
        Component.translatable("battleevents.guard.interaction_blocked");

    private static final Component BLOCK_EDIT_BLOCKED_MSG =
        Component.translatable("battleevents.guard.block_edit_blocked");

    private static final Component PVP_BLOCKED_MSG =
        Component.translatable("battleevents.guard.pvp_blocked");

    private static final Component CONTAINER_BLOCKED_MSG =
        Component.literal("§c[BattleEvents] Cannot break tracked containers.");

    public static void register() {

        // ── UseBlockCallback: block use/placement in BUILT, check edit flag in ACTIVE ──────
        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide()) return InteractionResult.PASS;
            ResourceKey<Level> dim = level.dimension();

            if (RegionRuleEnforcer.isInsideBuiltRegion(dim, hitResult.getBlockPos())) {
                // Admins can freely use and place blocks in BUILT regions
                if (player instanceof ServerPlayer sp && isAdmin(sp)) {
                    return InteractionResult.PASS;
                }
                player.displayClientMessage(BLOCKED_MSG, true);
                return InteractionResult.FAIL;
            }

            // Block placement in ACTIVE region without allowBlockEdit
            if (player.getItemInHand(hand).getItem() instanceof BlockItem) {
                BlockPos placePos = hitResult.getBlockPos().relative(hitResult.getDirection());
                EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(dim, placePos).orElse(null);
                if (inst != null) {
                    EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
                    if (def != null && !inst.effectiveAllowBlockEdit(def)) {
                        player.displayClientMessage(BLOCK_EDIT_BLOCKED_MSG, true);
                        return InteractionResult.FAIL;
                    }
                }
            }
            return InteractionResult.PASS;
        });

        // ── AttackBlockCallback: early cancel for mining start in BUILT region ────────────
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (level.isClientSide()) return InteractionResult.PASS;
            ResourceKey<Level> dim = level.dimension();
            if (RegionRuleEnforcer.isInsideBuiltRegion(dim, pos)) {
                if (player instanceof ServerPlayer sp && isAdmin(sp)) {
                    // Admins can't break tracked containers
                    if (isTrackedContainer(dim, pos)) return InteractionResult.FAIL;
                    return InteractionResult.PASS;
                }
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        // ── PlayerBlockBreakEvents.BEFORE: authoritative cancel in BUILT; flag check in ACTIVE ──
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (level.isClientSide()) return true;
            ResourceKey<Level> dim = level.dimension();

            if (RegionRuleEnforcer.isInsideBuiltRegion(dim, pos)) {
                if (player instanceof ServerPlayer sp && isAdmin(sp)) {
                    if (isTrackedContainer(dim, pos)) {
                        player.displayClientMessage(CONTAINER_BLOCKED_MSG, true);
                        return false;
                    }
                    return true;
                }
                player.displayClientMessage(BLOCKED_MSG, true);
                return false;
            }

            EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(dim, pos).orElse(null);
            if (inst != null) {
                EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
                if (def != null && !inst.effectiveAllowBlockEdit(def)) {
                    player.displayClientMessage(BLOCK_EDIT_BLOCKED_MSG, true);
                    return false;
                }
            }
            return true;
        });

        // ── AttackEntityCallback: block PvP inside ACTIVE regions (+ pvpRuleRadius) ──────────
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide()) return InteractionResult.PASS;
            if (!(entity instanceof Player)) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer)) return InteractionResult.PASS;
            ResourceKey<Level> dim = level.dimension();
            int radius = Battleevents.CONFIG != null ? Battleevents.CONFIG.pvpRuleRadius : 0;

            EventInstance inst = RegionRuleEnforcer.findActiveRegionNear(dim, entity.blockPosition(), radius)
                .or(() -> RegionRuleEnforcer.findActiveRegionNear(dim, player.blockPosition(), radius))
                .orElse(null);
            if (inst == null) return InteractionResult.PASS;

            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            if (def != null && !inst.effectiveAllowPvp(def)) {
                player.displayClientMessage(PVP_BLOCKED_MSG, true);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        // ── ServerLivingEntityEvents.ALLOW_DAMAGE: block explosion damage in ACTIVE regions ─
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!source.is(DamageTypeTags.IS_EXPLOSION)) return true;
            EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(
                entity.level().dimension(), entity.blockPosition()).orElse(null);
            if (inst == null) return true;
            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            return def == null || inst.effectiveAllowExplosions(def);
        });
    }

    private static boolean isAdmin(ServerPlayer player) {
        return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)
            .test(player.createCommandSourceStack());
    }

    /** Returns true if the block at {@code pos} is a tracked container of a BUILT event instance. */
    private static boolean isTrackedContainer(ResourceKey<Level> dim, BlockPos pos) {
        EventInstance inst = RegionRuleEnforcer.findBuiltRegionAt(
            dim, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5).orElse(null);
        if (inst == null) return false;
        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
        if (def == null) return false;
        return def.containers.stream()
            .anyMatch(e -> LootTracker.containerWorldPos(inst, e).equals(pos));
    }
}
