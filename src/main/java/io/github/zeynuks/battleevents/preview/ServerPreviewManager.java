package io.github.zeynuks.battleevents.preview;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.network.StartPreviewPayload;
import io.github.zeynuks.battleevents.selection.SelectionManager;
import io.github.zeynuks.battleevents.structure.GhostBlockParser;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Holds the active ghost preview state per player on the server side. */
public final class ServerPreviewManager {

    private ServerPreviewManager() {}

    /**
     * @param cx  world-space X centre of the structure (double to avoid rounding drift)
     * @param cz  world-space Z centre of the structure
     */
    public record PreviewData(
            String defId,
            BlockPos origin,
            Rotation rotation,
            Mirror mirror,
            double cx,
            double cz) {}

    private static final Map<UUID, PreviewData> previews = new HashMap<>();

    public static void set(ServerPlayer player, PreviewData data) {
        previews.put(player.getUUID(), data);
    }

    public static Optional<PreviewData> get(ServerPlayer player) {
        return Optional.ofNullable(previews.get(player.getUUID()));
    }

    public static boolean has(ServerPlayer player) {
        return previews.containsKey(player.getUUID());
    }

    public static void clear(ServerPlayer player) {
        previews.remove(player.getUUID());
    }

    // ── Public entry points ───────────────────────────────────────────────────

    /** Initial placement (RMB on block / in air). Computes centre from origin + structure size. */
    public static void startPreview(ServerPlayer player, String defId, BlockPos origin) {
        startPreview(player, defId, origin, false);
    }

    /** Same as above with optional quiet mode (no chat hint). */
    public static void startPreview(ServerPlayer player, String defId, BlockPos origin, boolean quiet) {
        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(defId).orElse(null);
        if (def == null) {
            player.sendSystemMessage(Component.literal("§c[BattleEvents] Event data not found: " + defId));
            return;
        }
        double cx = origin.getX() + (def.size.getX() - 1) / 2.0;
        double cz = origin.getZ() + (def.size.getZ() - 1) / 2.0;
        sendPreview(player, def, origin, SelectionManager.getRotation(player),
                SelectionManager.getMirror(player), cx, cz, quiet);
    }

    /**
     * Move / rotate path: caller maintains cx/cz precisely so rotations don't drift.
     * The origin has already been computed from (cx, cz) by the caller.
     */
    public static void startPreviewMoved(ServerPlayer player, String defId,
                                         BlockPos origin, double cx, double cz,
                                         Rotation rotation, boolean quiet) {
        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(defId).orElse(null);
        if (def == null) return;
        sendPreview(player, def, origin, rotation, SelectionManager.getMirror(player), cx, cz, quiet);
    }

    // ── Internal ──────────────────────────────────────────────────────────────

    private static void sendPreview(ServerPlayer player, EventDefinition def,
                                    BlockPos origin, Rotation rotation, Mirror mirror,
                                    double cx, double cz, boolean quiet) {
        CompoundTag structureNbt = Battleevents.EVENT_REGISTRY.loadStructure(def.id).orElse(null);
        if (structureNbt == null) {
            player.sendSystemMessage(Component.literal("§c[BattleEvents] No structure NBT for: " + def.id));
            return;
        }
        try {
            List<StartPreviewPayload.BlockEntry> blocks = GhostBlockParser.fromStructureNbt(structureNbt);
            set(player, new PreviewData(def.id, origin, rotation, mirror, cx, cz));
            ServerPlayNetworking.send(player, new StartPreviewPayload(
                    def.id,
                    origin.getX(), origin.getY(), origin.getZ(),
                    rotation.name(), mirror.name(),
                    blocks));
            if (!quiet) {
                player.sendSystemMessage(Component.literal(
                        "§6[BattleEvents] Preview for §e'" + def.name + "' §6at "
                        + origin.getX() + "," + origin.getY() + "," + origin.getZ()
                        + ".\n§7Arrows=move, §e+/-§7=height, §eR§7=rotate, §e/bt confirm§7=build, §e/bt cancel§7=abort."));
            }
        } catch (Exception e) {
            Battleevents.LOGGER.error("[BattleEvents] preview failed for '{}' at {}", def.id, origin, e);
            player.sendSystemMessage(Component.literal("§c[BattleEvents] Preview failed: " + e.getMessage()));
        }
    }
}
