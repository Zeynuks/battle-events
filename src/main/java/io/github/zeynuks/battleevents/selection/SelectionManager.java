package io.github.zeynuks.battleevents.selection;

import io.github.zeynuks.battleevents.network.SelectionPos1Payload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public class SelectionManager {

    public record FullSelection(BlockPos pos1, BlockPos pos2, ResourceKey<Level> dimension) {}
    private record PosEntry(BlockPos pos, ResourceKey<Level> dimension) {}

    private static final Map<UUID, PosEntry>              pos1Map           = new HashMap<>();
    private static final Map<UUID, PosEntry>              pos2Map           = new HashMap<>();
    private static final Map<UUID, Rotation>              rotationMap       = new HashMap<>();
    private static final Map<UUID, Mirror>                mirrorMap         = new HashMap<>();
    private static final Map<UUID, Consumer<FullSelection>> selectionCallbacks = new HashMap<>();
    private static final Map<UUID, String>                pendingPlaceMap   = new HashMap<>();

    private static final DustParticleOptions DUST_POS1 = new DustParticleOptions(0xFFB200, 1.2f);
    private static final DustParticleOptions DUST_POS2 = new DustParticleOptions(0x00E519, 1.2f);
    private static final DustParticleOptions DUST_EDGE = new DustParticleOptions(0xE5E5E5, 0.7f);

    // ── Selection mode (for /bt create) ─────────────────────────────────

    /** Clears any existing selection, registers callback, and gives wand. */
    public static void startSelectionMode(ServerPlayer player, Consumer<FullSelection> onComplete) {
        clearSelection(player);
        selectionCallbacks.put(player.getUUID(), onComplete);
        giveWandIfAbsent(player);
        player.sendSystemMessage(Component.literal(
            "§6[BattleEvents] LMB = pos1  |  RMB = pos2. Select two corners of the region."));
    }

    public static boolean isInSelectionMode(ServerPlayer player) {
        return selectionCallbacks.containsKey(player.getUUID());
    }

    public static void cancelSelectionMode(ServerPlayer player) {
        selectionCallbacks.remove(player.getUUID());
        clearSelection(player);
        removeWandFromInventory(player);
    }

    // ── Place mode (for /bt place) ───────────────────────────────────────

    /** Registers pending placement and gives wand. */
    public static void startPlaceMode(ServerPlayer player, String defId) {
        pendingPlaceMap.put(player.getUUID(), defId);
        giveWandIfAbsent(player);
    }

    public static boolean isInPlaceMode(ServerPlayer player) {
        return pendingPlaceMap.containsKey(player.getUUID());
    }

    public static Optional<String> getAndClearPendingPlace(ServerPlayer player) {
        return Optional.ofNullable(pendingPlaceMap.remove(player.getUUID()));
    }

    // ── Combined mode check ──────────────────────────────────────────────

    public static boolean isInAnyMode(ServerPlayer player) {
        return isInSelectionMode(player) || isInPlaceMode(player);
    }

    // ── Position setters ─────────────────────────────────────────────────

    public static void setPos1(ServerPlayer player, BlockPos pos) {
        pos1Map.put(player.getUUID(), new PosEntry(pos.immutable(), player.level().dimension()));
        player.sendSystemMessage(Component.literal("§6Pos1: " + fmt(pos)));
        burst(player, pos, DUST_POS1);
        drawOutlineIfReady(player);
        ServerPlayNetworking.send(player, new SelectionPos1Payload(pos.getX(), pos.getY(), pos.getZ(), true));
        tryFireCallback(player);
    }

    public static void setPos2(ServerPlayer player, BlockPos pos) {
        pos2Map.put(player.getUUID(), new PosEntry(pos.immutable(), player.level().dimension()));
        player.sendSystemMessage(Component.literal("§aPos2: " + fmt(pos)));
        burst(player, pos, DUST_POS2);
        drawOutlineIfReady(player);
        tryFireCallback(player);
    }

    private static void tryFireCallback(ServerPlayer player) {
        Consumer<FullSelection> cb = selectionCallbacks.get(player.getUUID());
        if (cb == null) return;
        FullSelection sel = getSelection(player).orElse(null);
        if (sel == null) return;
        selectionCallbacks.remove(player.getUUID());
        clearSelection(player);
        removeWandFromInventory(player);
        cb.accept(sel);
    }

    // ── Getters ──────────────────────────────────────────────────────────

    public static Optional<BlockPos> getPos1(ServerPlayer player) {
        PosEntry e = pos1Map.get(player.getUUID());
        return e == null ? Optional.empty() : Optional.of(e.pos());
    }

    public static Optional<BlockPos> getPos2(ServerPlayer player) {
        PosEntry e = pos2Map.get(player.getUUID());
        return e == null ? Optional.empty() : Optional.of(e.pos());
    }

    public static Optional<FullSelection> getSelection(ServerPlayer player) {
        PosEntry e1 = pos1Map.get(player.getUUID());
        PosEntry e2 = pos2Map.get(player.getUUID());
        if (e1 == null || e2 == null) return Optional.empty();
        if (!e1.dimension().equals(e2.dimension())) return Optional.empty();
        return Optional.of(new FullSelection(e1.pos(), e2.pos(), e1.dimension()));
    }

    public static boolean hasCrossDimensionSelection(ServerPlayer player) {
        PosEntry e1 = pos1Map.get(player.getUUID());
        PosEntry e2 = pos2Map.get(player.getUUID());
        return e1 != null && e2 != null && !e1.dimension().equals(e2.dimension());
    }

    public static void clearSelection(ServerPlayer player) {
        pos1Map.remove(player.getUUID());
        pos2Map.remove(player.getUUID());
        ServerPlayNetworking.send(player, new SelectionPos1Payload(0, 0, 0, false));
    }

    // ── Rotation / Mirror ────────────────────────────────────────────────

    public static Rotation getRotation(ServerPlayer player) {
        return rotationMap.getOrDefault(player.getUUID(), Rotation.NONE);
    }

    public static void setRotation(ServerPlayer player, Rotation rotation) {
        rotationMap.put(player.getUUID(), rotation);
    }

    public static Mirror getMirror(ServerPlayer player) {
        return mirrorMap.getOrDefault(player.getUUID(), Mirror.NONE);
    }

    public static void setMirror(ServerPlayer player, Mirror mirror) {
        mirrorMap.put(player.getUUID(), mirror);
    }

    // ── Wand helpers ─────────────────────────────────────────────────────

    public static void giveWandIfAbsent(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof WandItem) return;
        }
        ItemStack wand = new ItemStack(io.github.zeynuks.battleevents.Battleevents.WAND);
        if (!player.getInventory().add(wand)) player.drop(wand, false);
    }

    public static void removeWandFromInventory(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof WandItem) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                return;
            }
        }
    }

    // ── Particles ────────────────────────────────────────────────────────

    private static void drawOutlineIfReady(ServerPlayer player) {
        PosEntry e1 = pos1Map.get(player.getUUID());
        PosEntry e2 = pos2Map.get(player.getUUID());
        if (e1 == null || e2 == null || !e1.dimension().equals(e2.dimension())) return;

        BlockPos min = new BlockPos(
            Math.min(e1.pos().getX(), e2.pos().getX()),
            Math.min(e1.pos().getY(), e2.pos().getY()),
            Math.min(e1.pos().getZ(), e2.pos().getZ())
        );
        BlockPos max = new BlockPos(
            Math.max(e1.pos().getX(), e2.pos().getX()),
            Math.max(e1.pos().getY(), e2.pos().getY()),
            Math.max(e1.pos().getZ(), e2.pos().getZ())
        );
        drawBox(player, min, max);
    }

    private static void drawBox(ServerPlayer player, BlockPos min, BlockPos max) {
        ServerLevel level = (ServerLevel) player.level();
        double x0 = min.getX(), y0 = min.getY(), z0 = min.getZ();
        double x1 = max.getX() + 1, y1 = max.getY() + 1, z1 = max.getZ() + 1;

        edge(player, level, x0, x1, y0, z0, 'x');
        edge(player, level, x0, x1, y1, z0, 'x');
        edge(player, level, x0, x1, y0, z1, 'x');
        edge(player, level, x0, x1, y1, z1, 'x');
        edge(player, level, y0, y1, x0, z0, 'y');
        edge(player, level, y0, y1, x1, z0, 'y');
        edge(player, level, y0, y1, x0, z1, 'y');
        edge(player, level, y0, y1, x1, z1, 'y');
        edge(player, level, z0, z1, x0, y0, 'z');
        edge(player, level, z0, z1, x1, y0, 'z');
        edge(player, level, z0, z1, x0, y1, 'z');
        edge(player, level, z0, z1, x1, y1, 'z');
    }

    private static void edge(ServerPlayer player, ServerLevel level,
                              double from, double to, double fix1, double fix2, char axis) {
        double step = Math.max(0.5, (to - from) / 50.0);
        for (double t = from; t <= to + 0.01; t += step) {
            double x, y, z;
            switch (axis) {
                case 'x' -> { x = t; y = fix1; z = fix2; }
                case 'y' -> { x = fix1; y = t; z = fix2; }
                default  -> { x = fix1; y = fix2; z = t; }
            }
            level.sendParticles(player, DUST_EDGE, true, false, x, y, z, 1, 0, 0, 0, 0);
        }
    }

    private static void burst(ServerPlayer player, BlockPos pos, DustParticleOptions dust) {
        ((ServerLevel) player.level()).sendParticles(player, dust, true, false,
            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
            12, 0.3, 0.3, 0.3, 0.0);
    }

    private static String fmt(BlockPos p) {
        return p.getX() + ", " + p.getY() + ", " + p.getZ();
    }
}
