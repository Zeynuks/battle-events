package io.github.zeynuks.battleevents.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.ContainerEntry;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import io.github.zeynuks.battleevents.event.EventStatus;
import io.github.zeynuks.battleevents.network.ClearHighlightPayload;
import io.github.zeynuks.battleevents.network.EventListPayload;
import io.github.zeynuks.battleevents.network.NetworkInit;
import io.github.zeynuks.battleevents.network.OpenEditorPayload;
import io.github.zeynuks.battleevents.network.StopPreviewPayload;
import io.github.zeynuks.battleevents.preview.ServerPreviewManager;
import io.github.zeynuks.battleevents.selection.SelectionManager;
import io.github.zeynuks.battleevents.structure.StructureCapture;
import io.github.zeynuks.battleevents.structure.StructurePlacer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BattleEventsCommand {

    /** instanceId → server tick at which to execute the delayed start */
    private static final Map<String, Long> PENDING_STARTS = new ConcurrentHashMap<>();

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            Commands.literal("bt")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))

                .then(Commands.literal("create")
                    .then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(BattleEventsCommand::cmdCreate)))

                .then(Commands.literal("place")
                    .then(Commands.argument("event_id", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            Battleevents.EVENT_REGISTRY.getAllDefinitions()
                                .forEach(d -> builder.suggest(d.id));
                            return builder.buildFuture();
                        })
                        .executes(BattleEventsCommand::cmdPlace)))

                .then(Commands.literal("confirm")
                    .executes(BattleEventsCommand::cmdConfirm))

                .then(Commands.literal("cancel")
                    .executes(BattleEventsCommand::cmdCancel))

                .then(Commands.literal("start")
                    .then(Commands.argument("instance_id", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            Battleevents.EVENT_REGISTRY.getAllInstances().stream()
                                .filter(i -> i.status == EventStatus.BUILT)
                                .forEach(i -> builder.suggest(i.instanceId));
                            return builder.buildFuture();
                        })
                        .executes(ctx -> cmdStart(ctx, 0))
                        .then(Commands.argument("delay", IntegerArgumentType.integer(1))
                            .executes(ctx -> cmdStart(ctx, IntegerArgumentType.getInteger(ctx, "delay"))))))

                .then(Commands.literal("end")
                    .then(Commands.argument("instance_id", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            Battleevents.EVENT_REGISTRY.getAllInstances().stream()
                                .filter(i -> i.status == EventStatus.ACTIVE)
                                .forEach(i -> builder.suggest(i.instanceId));
                            return builder.buildFuture();
                        })
                        .executes(BattleEventsCommand::cmdEnd)))

                .then(Commands.literal("edit")
                    .then(Commands.argument("event_id", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            Battleevents.EVENT_REGISTRY.getAllDefinitions()
                                .forEach(d -> builder.suggest(d.id));
                            return builder.buildFuture();
                        })
                        .executes(BattleEventsCommand::cmdEdit)))

                .then(Commands.literal("list")
                    .executes(BattleEventsCommand::cmdList))

                .then(Commands.literal("init")
                    .then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(BattleEventsCommand::cmdInit)))
        );
    }

    // ── Commands ──────────────────────────────────────────────────────────────

    private static int cmdWand(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        SelectionManager.giveWandIfAbsent(player);
        ctx.getSource().sendSuccess(() -> Component.literal("§6[BattleEvents] Wand given."), false);
        return 1;
    }

    private static int cmdCreate(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name            = StringArgumentType.getString(ctx, "name");
        ServerPlayer player    = ctx.getSource().getPlayerOrException();
        MinecraftServer server = ctx.getSource().getServer();

        SelectionManager.startSelectionMode(player, sel -> {
            try {
                ServerLevel selLevel = server.getLevel(sel.dimension());
                if (selLevel == null) {
                    player.sendSystemMessage(Component.literal("§c[BattleEvents] Dimension not available."));
                    return;
                }
                StructureCapture.CaptureResult result =
                    StructureCapture.capture(server, selLevel, sel.pos1(), sel.pos2());

                String id = Battleevents.EVENT_REGISTRY.generateDefinitionId(name);
                EventDefinition def = new EventDefinition(id, name, result.size(), result.containers());
                Battleevents.EVENT_REGISTRY.saveDefinition(def);
                Battleevents.EVENT_REGISTRY.saveStructure(id, result.structureNbt());

                List<OpenEditorPayload.ContainerInfo> containerInfos = result.containers().stream()
                    .map(c -> new OpenEditorPayload.ContainerInfo(
                        c.relPos.getX(), c.relPos.getY(), c.relPos.getZ(),
                        c.blockType,
                        c.customMessage != null ? c.customMessage : "",
                        c.ignored))
                    .toList();

                ServerPlayNetworking.send(player, new OpenEditorPayload(
                    id, name, "", "", "", "",
                    result.minPos().getX(), result.minPos().getY(), result.minPos().getZ(),
                    sel.dimension().identifier().toString(),
                    containerInfos,
                    false, false, true, 100
                ));

                player.sendSystemMessage(Component.literal(
                    "§a[BattleEvents] Event §e#" + id + " '" + name + "' §acaptured ("
                    + result.containers().size() + " containers). Opening editor..."
                ));
            } catch (Exception e) {
                Battleevents.LOGGER.error("[BattleEvents] /bt create failed for name='{}'", name, e);
                player.sendSystemMessage(Component.literal(
                    "§c[BattleEvents] Capture failed: " + e.getClass().getSimpleName() + ": " + e.getMessage()
                ));
            }
        });
        return 1;
    }

    private static int cmdPlace(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String eventId      = StringArgumentType.getString(ctx, "event_id");
        ServerPlayer player = ctx.getSource().getPlayerOrException();

        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(eventId).orElse(null);
        if (def == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown event id: §e" + eventId));
            return 0;
        }
        if (Battleevents.EVENT_REGISTRY.loadStructure(eventId).isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("No structure NBT for: §e" + eventId));
            return 0;
        }

        SelectionManager.startPlaceMode(player, eventId);

        ctx.getSource().sendSuccess(() -> Component.literal(
            "§6[BattleEvents] Right-click to place §e#" + eventId + " '" + def.name + "' §6(block or air)."
            + "\n§7Arrows=move, §e+/-§7=height, §eR§7=rotate, §e/bt cancel§7=abort."
        ), false);
        return 1;
    }

    private static int cmdConfirm(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();

        ServerPreviewManager.PreviewData preview = ServerPreviewManager.get(player).orElse(null);
        if (preview == null) {
            ctx.getSource().sendFailure(Component.literal("No active preview. Use §e/bt place <id>§c first."));
            return 0;
        }

        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(preview.defId()).orElse(null);
        if (def == null) {
            ctx.getSource().sendFailure(Component.literal("Event definition no longer exists: §e" + preview.defId()));
            ServerPreviewManager.clear(player);
            return 0;
        }

        MinecraftServer server = ctx.getSource().getServer();
        ServerLevel level      = (ServerLevel) player.level();

        try {
            EventInstance instance = StructurePlacer.place(
                server, level, def, preview.origin(), preview.rotation(), preview.mirror());

            ServerPreviewManager.clear(player);
            ServerPlayNetworking.send(player, new StopPreviewPayload());
            SelectionManager.removeWandFromInventory(player);

            ctx.getSource().sendSuccess(() -> Component.literal(
                "§a[BattleEvents] Event §e#" + def.id + " '" + def.name + "' §aplaced. Instance: §e" + instance.instanceId
            ), true);
        } catch (Exception e) {
            Battleevents.LOGGER.error("Failed to place event {}", preview.defId(), e);
            ctx.getSource().sendFailure(Component.literal("Failed to place event: " + e.getMessage()));
            return 0;
        }
        return 1;
    }

    private static int cmdCancel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player      = ctx.getSource().getPlayerOrException();
        boolean hadPreview       = ServerPreviewManager.has(player);
        boolean hadPlaceMode     = SelectionManager.isInPlaceMode(player);
        boolean hadSelectMode    = SelectionManager.isInSelectionMode(player);

        if (!hadPreview && !hadPlaceMode && !hadSelectMode) {
            ctx.getSource().sendFailure(Component.literal("Nothing active to cancel."));
            return 0;
        }

        if (hadPlaceMode) {
            SelectionManager.getAndClearPendingPlace(player);
            SelectionManager.removeWandFromInventory(player);
        }
        if (hadSelectMode) {
            SelectionManager.cancelSelectionMode(player);
        }
        if (hadPreview) {
            ServerPreviewManager.clear(player);
            ServerPlayNetworking.send(player, new StopPreviewPayload());
            SelectionManager.removeWandFromInventory(player);
        }

        ctx.getSource().sendSuccess(() -> Component.literal("§6[BattleEvents] Cancelled."), false);
        return 1;
    }

    private static int cmdStart(CommandContext<CommandSourceStack> ctx, int delayMinutes)
            throws CommandSyntaxException {
        String instanceId = StringArgumentType.getString(ctx, "instance_id");
        MinecraftServer server = ctx.getSource().getServer();

        EventInstance inst = Battleevents.EVENT_REGISTRY.getInstance(instanceId).orElse(null);
        if (inst == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown instance: §e" + instanceId));
            return 0;
        }
        if (inst.status != EventStatus.BUILT) {
            ctx.getSource().sendFailure(Component.literal(
                "Instance §e" + instanceId + "§c must be BUILT to start (currently §e" + inst.status.name() + "§c)."));
            return 0;
        }
        boolean alreadyActive = Battleevents.EVENT_REGISTRY.getInstancesForDefinition(inst.defId).stream()
            .anyMatch(i -> i.status == EventStatus.ACTIVE && !i.instanceId.equals(instanceId));
        if (alreadyActive) {
            ctx.getSource().sendFailure(Component.literal(
                "§cEvent §e#" + inst.defId + "§c already has an ACTIVE instance running. End it first."));
            return 0;
        }

        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);

        if (delayMinutes > 0) {
            // Broadcast countdown message and schedule the actual start
            PENDING_STARTS.put(instanceId, server.getTickCount() + (long) delayMinutes * 1200);
            if (def != null && def.countdownMessage != null && !def.countdownMessage.isBlank()) {
                String timeStr = pluralMinutes(delayMinutes);
                broadcastMessage(server, inst, def, def.countdownMessage
                    .replace("%event%", def.name)
                    .replace("%time%", timeStr));
            }
            ctx.getSource().sendSuccess(() -> Component.literal(
                "§6[BattleEvents] §e'" + (def != null ? def.name : instanceId)
                + "' §6starts in §e" + delayMinutes + " §6min."), true);
        } else {
            executeStart(server, instanceId);
        }
        return 1;
    }

    /** Called by the scheduler (tick) and directly for immediate starts. */
    public static void executeStart(MinecraftServer server, String instanceId) {
        EventInstance inst = Battleevents.EVENT_REGISTRY.getInstance(instanceId).orElse(null);
        if (inst == null || inst.status != EventStatus.BUILT) return;

        boolean alreadyActive = Battleevents.EVENT_REGISTRY.getInstancesForDefinition(inst.defId).stream()
            .anyMatch(i -> i.status == EventStatus.ACTIVE && !i.instanceId.equals(instanceId));
        if (alreadyActive) return;

        inst.status = EventStatus.ACTIVE;
        Battleevents.EVENT_REGISTRY.saveInstance(inst);

        ClearHighlightPayload clearPkt = new ClearHighlightPayload();
        server.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, clearPkt));

        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
        if (def != null && def.startMessage != null && !def.startMessage.isBlank()) {
            broadcastMessage(server, inst, def, def.startMessage.replace("%event%", def.name));
        }
    }

    /** Returns remaining ticks until scheduled start, or -1 if not pending. */
    public static long pendingTicksFor(String instanceId, MinecraftServer server) {
        Long at = PENDING_STARTS.get(instanceId);
        if (at == null) return -1L;
        return Math.max(0L, at - server.getTickCount());
    }

    /** Removes instanceId from the pending-starts queue (used by force-start). */
    public static void cancelPending(String instanceId) {
        PENDING_STARTS.remove(instanceId);
    }

    /** Tick hook — called from Battleevents via ServerTickEvents. */
    public static void tickScheduler(MinecraftServer server) {
        if (PENDING_STARTS.isEmpty()) return;
        long now = server.getTickCount();
        PENDING_STARTS.entrySet().removeIf(e -> {
            if (e.getValue() <= now) {
                executeStart(server, e.getKey());
                return true;
            }
            return false;
        });
    }

    private static void broadcastMessage(MinecraftServer server, EventInstance inst,
            EventDefinition def, String resolved) {
        if (resolved.startsWith("/")) {
            try {
                server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withSuppressedOutput(), resolved);
            } catch (Exception e) {
                Battleevents.LOGGER.error("[BattleEvents] Failed to execute command: {}", resolved, e);
            }
        } else {
            Component msg = Component.literal(resolved);
            server.getPlayerList().getPlayers().stream()
                .filter(p -> p.level().dimension().equals(inst.dimension))
                .forEach(p -> p.sendSystemMessage(msg));
        }
    }

    private static String pluralMinutes(int n) {
        int mod10 = n % 10, mod100 = n % 100;
        String form = (mod100 >= 11 && mod100 <= 19) ? "минут"
            : mod10 == 1 ? "минуту"
            : (mod10 >= 2 && mod10 <= 4) ? "минуты"
            : "минут";
        return n + " " + form;
    }

    private static int cmdEnd(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String instanceId = StringArgumentType.getString(ctx, "instance_id");

        EventInstance inst = Battleevents.EVENT_REGISTRY.getInstance(instanceId).orElse(null);
        if (inst == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown instance: §e" + instanceId));
            return 0;
        }
        if (inst.status != EventStatus.ACTIVE) {
            ctx.getSource().sendFailure(Component.literal(
                "Instance §e" + instanceId + "§c must be ACTIVE to end (currently §e" + inst.status.name() + "§c)."));
            return 0;
        }

        inst.status = EventStatus.COMPLETED;
        Battleevents.EVENT_REGISTRY.saveInstance(inst);

        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
        String defName  = def != null ? def.name : inst.defId;
        int looted = def != null ? (int) def.containers.stream()
            .filter(e -> inst.lootedContainers.contains(
                io.github.zeynuks.battleevents.runtime.LootTracker.containerWorldPos(inst, e)))
            .count() : 0;
        int total = def != null ? def.containers.size() : 0;

        ctx.getSource().sendSuccess(() -> Component.literal(
            "§6[BattleEvents] §e'" + defName + "' §6ended manually. Looted: §e" + looted + "/" + total + "§6 containers."
        ), true);
        return 1;
    }

    private static int cmdEdit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String eventId      = StringArgumentType.getString(ctx, "event_id");
        ServerPlayer player = ctx.getSource().getPlayerOrException();

        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(eventId).orElse(null);
        if (def == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown event id: §e" + eventId));
            return 0;
        }

        // Find a placed instance to drive the "Find" button origin coordinates
        EventInstance refInst = Battleevents.EVENT_REGISTRY.getInstancesForDefinition(eventId).stream()
            .filter(i -> i.status == EventStatus.BUILT || i.status == EventStatus.ACTIVE)
            .findFirst().orElse(null);

        int ox = 0, oy = 0, oz = 0;
        String dimId = "minecraft:overworld";
        if (refInst != null) {
            ox    = refInst.origin.getX();
            oy    = refInst.origin.getY();
            oz    = refInst.origin.getZ();
            dimId = refInst.dimension.identifier().toString();
        }

        List<OpenEditorPayload.ContainerInfo> containerInfos = def.containers.stream()
            .map(c -> new OpenEditorPayload.ContainerInfo(
                c.relPos.getX(), c.relPos.getY(), c.relPos.getZ(),
                c.blockType,
                c.customMessage != null ? c.customMessage : "",
                c.ignored))
            .toList();

        final int fox = ox, foy = oy, foz = oz;
        final String fdimId = dimId;
        ServerPlayNetworking.send(player, new OpenEditorPayload(
            eventId, def.name,
            def.startMessage      != null ? def.startMessage      : "",
            def.countdownMessage  != null ? def.countdownMessage  : "",
            def.defaultMessage    != null ? def.defaultMessage    : "",
            def.completionMessage != null ? def.completionMessage : "",
            fox, foy, foz, fdimId, containerInfos,
            def.allowBlockEdit, def.allowExplosions, def.allowPvp, def.deathDropPercent));

        ctx.getSource().sendSuccess(() -> Component.literal(
            "§6[BattleEvents] Opening editor for §e#" + eventId + " '" + def.name + "'..."), false);
        return 1;
    }

    private static int cmdList(CommandContext<CommandSourceStack> ctx) {
        // If called by a player: open GUI
        ServerPlayer player;
        try {
            player = ctx.getSource().getPlayerOrException();
        } catch (CommandSyntaxException e) {
            // Console fallback — plain text
            return cmdListText(ctx);
        }
        ServerPlayNetworking.send(player, NetworkInit.buildListPayload());
        return 1;
    }

    private static int cmdListText(CommandContext<CommandSourceStack> ctx) {
        Collection<EventDefinition> defs  = Battleevents.EVENT_REGISTRY.getAllDefinitions();
        Collection<EventInstance>   insts = Battleevents.EVENT_REGISTRY.getAllInstances();

        if (defs.isEmpty() && insts.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.literal("§7No events defined."), false);
            return 1;
        }
        StringBuilder sb = new StringBuilder();
        for (EventDefinition def : defs) {
            sb.append("§e#").append(def.id).append(" §f— §b").append(def.name)
              .append(" §7(").append(def.containers.size()).append(" containers)\n");
            Battleevents.EVENT_REGISTRY.getInstancesForDefinition(def.id).forEach(inst -> {
                String col = switch (inst.status) {
                    case ACTIVE    -> "§a";
                    case BUILT     -> "§6";
                    case COMPLETED -> "§7";
                    default        -> "§8";
                };
                sb.append("  ").append(col).append(inst.instanceId)
                  .append(" §8[").append(col).append(inst.status.name()).append("§8]")
                  .append(" §7@ ").append(inst.origin.getX()).append(",")
                  .append(inst.origin.getY()).append(",").append(inst.origin.getZ()).append("\n");
            });
        }
        String msg = sb.toString().stripTrailing();
        ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private static int cmdInit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name            = StringArgumentType.getString(ctx, "name");
        ServerPlayer player    = ctx.getSource().getPlayerOrException();
        MinecraftServer server = ctx.getSource().getServer();

        SelectionManager.startSelectionMode(player, sel -> {
            try {
                ServerLevel selLevel = server.getLevel(sel.dimension());
                if (selLevel == null) {
                    player.sendSystemMessage(Component.literal("§c[BattleEvents] Dimension not available."));
                    return;
                }

                BlockPos minPos = new BlockPos(
                    Math.min(sel.pos1().getX(), sel.pos2().getX()),
                    Math.min(sel.pos1().getY(), sel.pos2().getY()),
                    Math.min(sel.pos1().getZ(), sel.pos2().getZ())
                );
                BlockPos maxPos = new BlockPos(
                    Math.max(sel.pos1().getX(), sel.pos2().getX()),
                    Math.max(sel.pos1().getY(), sel.pos2().getY()),
                    Math.max(sel.pos1().getZ(), sel.pos2().getZ())
                );
                Vec3i size = new Vec3i(
                    maxPos.getX() - minPos.getX() + 1,
                    maxPos.getY() - minPos.getY() + 1,
                    maxPos.getZ() - minPos.getZ() + 1
                );

                // Scan only non-empty containers; skip RIGHT halves of double chests
                List<ContainerEntry> containers =
                    StructureCapture.scanContainers(selLevel, minPos, maxPos);

                String id = Battleevents.EVENT_REGISTRY.generateDefinitionId(name);
                EventDefinition def = new EventDefinition(id, name, size, containers);
                Battleevents.EVENT_REGISTRY.saveDefinition(def);

                // Create an instance pointing at the existing structure, ready for /bt start
                String instId = Battleevents.EVENT_REGISTRY.generateInstanceId(id);
                EventInstance inst = new EventInstance(
                    instId, id, sel.dimension(), minPos, Rotation.NONE, Mirror.NONE);
                inst.status = EventStatus.BUILT;
                Battleevents.EVENT_REGISTRY.saveInstance(inst);

                // Open editor GUI so the operator can set messages / flags
                List<OpenEditorPayload.ContainerInfo> containerInfos = containers.stream()
                    .map(c -> new OpenEditorPayload.ContainerInfo(
                        c.relPos.getX(), c.relPos.getY(), c.relPos.getZ(),
                        c.blockType,
                        c.customMessage != null ? c.customMessage : "",
                        c.ignored))
                    .toList();

                ServerPlayNetworking.send(player, new OpenEditorPayload(
                    id, name, "", "", "", "",
                    minPos.getX(), minPos.getY(), minPos.getZ(),
                    sel.dimension().identifier().toString(),
                    containerInfos,
                    false, false, true, 100
                ));

                player.sendSystemMessage(Component.literal(
                    "§a[BattleEvents] §e#" + id + " '" + name + "' §ainit'd with §e"
                    + containers.size() + " §acontainers. Instance §e" + instId
                    + " §ais BUILT — use §e/bt start " + instId + " §ato begin."));
            } catch (Exception e) {
                Battleevents.LOGGER.error("[BattleEvents] /bt init failed for name='{}'", name, e);
                player.sendSystemMessage(Component.literal(
                    "§c[BattleEvents] Init failed: " + e.getClass().getSimpleName() + ": " + e.getMessage()));
            }
        });
        return 1;
    }
}
