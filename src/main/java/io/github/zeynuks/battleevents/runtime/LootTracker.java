package io.github.zeynuks.battleevents.runtime;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.ContainerEntry;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import io.github.zeynuks.battleevents.event.EventStatus;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;

import java.util.List;

public final class LootTracker {

    private LootTracker() {}

    public static void register() {
        // Breaking a tracked container counts as looting it (when allowBlockEdit=true lets the break through)
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level.isClientSide()) return;
            if (!(player instanceof ServerPlayer serverPlayer)) return;

            EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(level.dimension(), pos).orElse(null);
            if (inst == null) return;

            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            if (def == null) return;

            // For a double chest, always use the LEFT half as the canonical entry
            BlockPos canonical = canonicalContainerPos(state, pos);

            ContainerEntry entry = findContainerEntry(inst, def, canonical);
            if (entry == null || entry.ignored) return;

            if (inst.lootedContainers.contains(canonical)) return;

            inst.lootedContainers.add(canonical);
            // Block is already gone — use state from the AFTER callback for the name
            String blockName = state.getBlock().getName().getString();
            String template = resolveTemplate(entry, def);
            if (template != null) {
                String resolved = template
                    .replace("%player%", serverPlayer.getName().getString())
                    .replace("%event%", def.name)
                    .replace("%container%", blockName);
                dispatchMessage(resolved, serverPlayer, (ServerLevel) level);
            } else {
                serverPlayer.sendSystemMessage(Component.translatable(
                    "battleevents.container.opened",
                    serverPlayer.getName().getString(), blockName, def.name));
            }
            Battleevents.EVENT_REGISTRY.saveInstance(inst);
            checkCompletion(inst, def, (ServerLevel) level);
        });

        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (level.isClientSide()) return InteractionResult.PASS;
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;

            BlockPos pos = hitResult.getBlockPos();
            ResourceKey<Level> dim = level.dimension();

            EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(dim, pos).orElse(null);
            if (inst == null) return InteractionResult.PASS;

            if (!(level.getBlockEntity(pos) instanceof Container)) return InteractionResult.PASS;

            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            if (def == null) return InteractionResult.PASS;

            // For a double chest, always use the LEFT half as the canonical entry
            BlockPos canonical = canonicalContainerPos(level.getBlockState(pos), pos);

            ContainerEntry entry = findContainerEntry(inst, def, canonical);
            if (entry == null || entry.ignored) return InteractionResult.PASS;

            if (inst.lootedContainers.contains(canonical)) return InteractionResult.PASS;

            inst.lootedContainers.add(canonical);

            ServerLevel serverLevel = (ServerLevel) level;
            sendContainerMessage(entry, def, serverPlayer, level, pos, serverLevel);

            Battleevents.EVENT_REGISTRY.saveInstance(inst);
            checkCompletion(inst, def, serverLevel);

            return InteractionResult.PASS;
        });
    }

    // -------------------------------------------------------------------------

    /**
     * Double chests consist of two BlockEntities. We canonicalize to the LEFT half so that
     * opening or breaking either half maps to the same ContainerEntry.
     * For single-block containers (barrel, shulker, single chest …) returns pos unchanged.
     */
    private static BlockPos canonicalContainerPos(BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof ChestBlock
                && state.getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
            return ChestBlock.getConnectedBlockPos(pos, state);
        }
        return pos;
    }

    private static ContainerEntry findContainerEntry(EventInstance inst, EventDefinition def, BlockPos worldPos) {
        for (ContainerEntry entry : def.containers) {
            if (containerWorldPos(inst, entry).equals(worldPos)) return entry;
        }
        return null;
    }

    /**
     * Computes the absolute world position of a ContainerEntry.
     * Uses the same pivot=(0,0,0) transform as StructurePlacer and BattleeventsClient.
     */
    public static BlockPos containerWorldPos(EventInstance inst, ContainerEntry entry) {
        int rx = entry.relPos.getX(), ry = entry.relPos.getY(), rz = entry.relPos.getZ();
        int mx = rx, mz = rz;
        switch (inst.mirror) {
            case LEFT_RIGHT -> mz = -mz;
            case FRONT_BACK -> mx = -mx;
            default -> {}
        }
        int tx, tz;
        switch (inst.rotation) {
            case COUNTERCLOCKWISE_90 -> { tx = mz;  tz = -mx; }
            case CLOCKWISE_90        -> { tx = -mz; tz =  mx; }
            case CLOCKWISE_180       -> { tx = -mx; tz = -mz; }
            default                  -> { tx = mx;  tz =  mz; }
        }
        return inst.origin.offset(tx, ry, tz);
    }

    // -------------------------------------------------------------------------

    private static void sendContainerMessage(ContainerEntry entry, EventDefinition def,
                                              ServerPlayer player, Level level,
                                              BlockPos pos, ServerLevel serverLevel) {
        String template = resolveTemplate(entry, def);
        if (template == null) {
            // Built-in translatable default
            String blockName = level.getBlockState(pos).getBlock().getName().getString();
            player.sendSystemMessage(Component.translatable(
                "battleevents.container.opened",
                player.getName().getString(), blockName, def.name));
            return;
        }

        String blockName = level.getBlockState(pos).getBlock().getName().getString();
        String resolved = template
            .replace("%player%", player.getName().getString())
            .replace("%event%", def.name)
            .replace("%container%", blockName);

        dispatchMessage(resolved, player, serverLevel);
    }

    /** Chooses the right template from the three-level hierarchy; returns null to fall back to translatable. */
    private static String resolveTemplate(ContainerEntry entry, EventDefinition def) {
        if (entry.customMessage != null && !entry.customMessage.isBlank()) return entry.customMessage;
        if (def.defaultMessage != null && !def.defaultMessage.isBlank()) return def.defaultMessage;
        if (!Battleevents.CONFIG.defaultContainerMessage.isBlank()) return Battleevents.CONFIG.defaultContainerMessage;
        return null;
    }

    /**
     * Either executes the string as a server command (if it starts with '/') or sends it
     * as a chat message to the triggering player.
     */
    private static void dispatchMessage(String resolved, ServerPlayer player, ServerLevel level) {
        if (isCommand(resolved, level.getServer())) {
            executeCommand(resolved, level.getServer());
        } else {
            player.sendSystemMessage(Component.literal(resolved));
        }
    }

    // -------------------------------------------------------------------------

    private static void checkCompletion(EventInstance inst, EventDefinition def, ServerLevel level) {
        // Only tracked (non-ignored) containers count toward completion
        List<ContainerEntry> tracked = def.containers.stream()
            .filter(e -> !e.ignored).toList();
        if (tracked.isEmpty()) return;

        boolean allLooted = tracked.stream()
            .allMatch(e -> inst.lootedContainers.contains(containerWorldPos(inst, e)));
        if (!allLooted) return;

        inst.status = EventStatus.COMPLETED;
        Battleevents.EVENT_REGISTRY.saveInstance(inst);

        MinecraftServer server = level.getServer();
        broadcastCompletion(def, inst, server);

        Battleevents.LOGGER.info("[BattleEvents] Instance {} ('{}') completed — all {} containers looted.",
            inst.instanceId, def.name, def.containers.size());
    }

    private static void broadcastCompletion(EventDefinition def, EventInstance inst, MinecraftServer server) {
        // Priority: per-event completion message, then global config, then built-in translatable
        String template = (def.completionMessage != null && !def.completionMessage.isBlank())
            ? def.completionMessage
            : Battleevents.CONFIG.completionMessage;

        if (template != null && !template.isBlank()) {
            String resolved = template.replace("%event%", def.name);
            if (isCommand(resolved, server)) {
                executeCommand(resolved, server);
            } else {
                Component msg = Component.literal(resolved);
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (p.level().dimension().equals(inst.dimension)) p.sendSystemMessage(msg);
                }
            }
        } else {
            Component msg = Component.translatable("battleevents.event.completed", def.name);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.level().dimension().equals(inst.dimension)) p.sendSystemMessage(msg);
            }
        }
    }

    /**
     * Returns true if the text should be executed as a server command.
     * Accepts both "/tellraw ..." and "tellraw ..." forms by checking whether the first
     * word (minus any leading '/') is a registered command in Brigadier's root.
     */
    private static boolean isCommand(String text, MinecraftServer server) {
        String first = text.trim().split("\\s+", 2)[0];
        if (first.startsWith("/")) first = first.substring(1);
        return !first.isEmpty()
            && server.getCommands().getDispatcher().getRoot().getChild(first) != null;
    }

    /**
     * Executes a command string (with or without a leading '/') from the server's op-level source.
     */
    private static void executeCommand(String text, MinecraftServer server) {
        String cmd = text.startsWith("/") ? text.substring(1) : text;
        try {
            CommandSourceStack source = server.createCommandSourceStack().withSuppressedOutput();
            server.getCommands().getDispatcher().execute(cmd, source);
        } catch (Exception e) {
            Battleevents.LOGGER.error("[BattleEvents] Failed to execute message command: {}", text, e);
        }
    }
}
