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

    public record PreviewData(String defId, BlockPos origin, Rotation rotation, Mirror mirror) {}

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

    /** Loads event data, sends StartPreviewPayload to client, and stores server-side preview state. */
    public static void startPreview(ServerPlayer player, String defId, BlockPos origin) {
        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(defId).orElse(null);
        CompoundTag structureNbt = Battleevents.EVENT_REGISTRY.loadStructure(defId).orElse(null);
        if (def == null || structureNbt == null) {
            player.sendSystemMessage(Component.literal("§c[BattleEvents] Event data not found: " + defId));
            return;
        }

        Rotation rotation = SelectionManager.getRotation(player);
        Mirror   mirror   = SelectionManager.getMirror(player);

        try {
            List<StartPreviewPayload.BlockEntry> blocks = GhostBlockParser.fromStructureNbt(structureNbt);
            set(player, new PreviewData(defId, origin, rotation, mirror));
            ServerPlayNetworking.send(player, new StartPreviewPayload(
                defId,
                origin.getX(), origin.getY(), origin.getZ(),
                rotation.name(), mirror.name(),
                blocks
            ));
            player.sendSystemMessage(Component.literal(
                "§6[BattleEvents] Preview for §e'" + def.name + "' §6at "
                + origin.getX() + "," + origin.getY() + "," + origin.getZ()
                + ".\n§7Use §e/bt confirm §7to build or §e/bt cancel §7to abort."
            ));
        } catch (Exception e) {
            Battleevents.LOGGER.error("[BattleEvents] startPreview failed for '{}' at {}", defId, origin, e);
            player.sendSystemMessage(Component.literal("§c[BattleEvents] Preview failed: " + e.getMessage()));
        }
    }
}
