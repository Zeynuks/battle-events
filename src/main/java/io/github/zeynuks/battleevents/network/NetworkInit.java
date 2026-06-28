package io.github.zeynuks.battleevents.network;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.command.BattleEventsCommand;
import io.github.zeynuks.battleevents.event.ContainerEntry;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import io.github.zeynuks.battleevents.preview.ServerPreviewManager;
import io.github.zeynuks.battleevents.runtime.LootTracker;
import io.github.zeynuks.battleevents.selection.SelectionManager;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;

public final class NetworkInit {

    private NetworkInit() {}

    /** Register payload types — must be called on both sides (from onInitialize). */
    public static void registerPayloads() {
        PayloadTypeRegistry.playS2C().register(OpenEditorPayload.ID, OpenEditorPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveEditorPayload.ID, SaveEditorPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(FindContainerPayload.ID, FindContainerPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StartPreviewPayload.ID, StartPreviewPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StopPreviewPayload.TYPE, StopPreviewPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SelectionPos1Payload.ID, SelectionPos1Payload.CODEC);
        PayloadTypeRegistry.playC2S().register(WandCursorPayload.ID, WandCursorPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(EventListPayload.ID, EventListPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(DeleteEventPayload.ID, DeleteEventPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PreviewMessagePayload.ID, PreviewMessagePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestListPayload.ID, RequestListPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestInstancesPayload.ID, RequestInstancesPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(InstanceListPayload.ID, InstanceListPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestInstanceEditorPayload.ID, RequestInstanceEditorPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenInstanceEditorPayload.ID, OpenInstanceEditorPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveInstanceEditorPayload.ID, SaveInstanceEditorPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ClearHighlightPayload.ID, ClearHighlightPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ForceStartPayload.ID, ForceStartPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(MovePreviewPayload.ID, MovePreviewPayload.CODEC);
    }

    /** Register server-side receivers — called from onInitialize (server/common side). */
    public static void registerServerHandlers() {
        ServerPlayNetworking.registerGlobalReceiver(SaveEditorPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> handleSave(payload, player));
        });

        ServerPlayNetworking.registerGlobalReceiver(PreviewMessagePayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) return;
                // Replace @a / @p with @s so only this player receives the preview
                String raw = payload.resolvedCommand()
                    .replace("@a", "@s")
                    .replace("@p", "@s");
                String cmd = raw.startsWith("/") ? raw.substring(1) : raw;
                try {
                    context.server().getCommands().getDispatcher().execute(
                        cmd, player.createCommandSourceStack().withSuppressedOutput());
                } catch (Exception e) {
                    player.sendSystemMessage(Component.literal(
                        "§c[Preview] Command error: " + e.getMessage()));
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(RequestListPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
                    player.sendSystemMessage(Component.literal("§c[BattleEvents] No permission."));
                    return;
                }

                ServerPlayNetworking.send(player, buildListPayload());
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(DeleteEventPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
                    player.sendSystemMessage(Component.literal("§c[BattleEvents] No permission."));
                    return;
                }
                if (Battleevents.EVENT_REGISTRY.getDefinition(payload.defId()).isEmpty()) {
                    player.sendSystemMessage(Component.literal("§c[BattleEvents] Unknown event: " + payload.defId()));
                    return;
                }
                Battleevents.EVENT_REGISTRY.deleteDefinition(payload.defId());
                player.sendSystemMessage(Component.literal("§a[BattleEvents] Event §e#" + payload.defId() + " §adeleted."));
                // Re-send updated list so the GUI refreshes
                ServerPlayNetworking.send(player, buildListPayload());
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(WandCursorPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            BlockPos pos = new BlockPos(payload.x(), payload.y(), payload.z());
            context.server().execute(() -> {
                if (!SelectionManager.isInSelectionMode(player)) return;
                if (payload.isPos1()) {
                    SelectionManager.setPos1(player, pos);
                } else {
                    SelectionManager.setPos2(player, pos);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(FindContainerPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> handleFind(payload, player));
        });

        ServerPlayNetworking.registerGlobalReceiver(RequestInstancesPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
                    player.sendSystemMessage(Component.literal("§c[BattleEvents] No permission."));
                    return;
                }
                ServerPlayNetworking.send(player, buildInstanceListPayload(context.server()));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(RequestInstanceEditorPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) return;
                EventInstance inst = Battleevents.EVENT_REGISTRY.getInstance(payload.instanceId()).orElse(null);
                if (inst == null) {
                    player.sendSystemMessage(Component.literal("§c[BattleEvents] Unknown instance: " + payload.instanceId()));
                    return;
                }
                EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
                if (def == null) return;
                java.util.List<OpenInstanceEditorPayload.ContainerInfo> infos = def.containers.stream()
                    .map(c -> {
                        BlockPos wp = LootTracker.containerWorldPos(inst, c);
                        return new OpenInstanceEditorPayload.ContainerInfo(
                            wp.getX(), wp.getY(), wp.getZ(),
                            c.blockType,
                            inst.lootedContainers.contains(wp),
                            c.ignored
                        );
                    }).toList();
                ServerPlayNetworking.send(player, new OpenInstanceEditorPayload(
                    inst.instanceId, inst.defId, def.name, inst.status.name(),
                    inst.origin.getX(), inst.origin.getY(), inst.origin.getZ(),
                    inst.dimension.identifier().toString(),
                    infos,
                    inst.effectiveAllowBlockEdit(def),
                    inst.effectiveAllowExplosions(def),
                    inst.effectiveAllowPvp(def),
                    inst.effectiveDeathDropPercent(def)
                ));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(SaveInstanceEditorPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) return;
                Battleevents.EVENT_REGISTRY.getInstance(payload.instanceId()).ifPresent(inst -> {
                    inst.allowBlockEdit    = payload.allowBlockEdit();
                    inst.allowExplosions   = payload.allowExplosions();
                    inst.allowPvp          = payload.allowPvp();
                    inst.deathDropPercent  = payload.deathDropPercent();
                    Battleevents.EVENT_REGISTRY.saveInstance(inst);
                    player.sendSystemMessage(Component.literal(
                        "§a[BattleEvents] Instance §e" + payload.instanceId() + " §asaved."));
                });
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(ForceStartPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) return;
                BattleEventsCommand.cancelPending(payload.instanceId());
                BattleEventsCommand.executeStart(context.server(), payload.instanceId());
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(MovePreviewPayload.ID, (payload, context) -> {
            ServerPlayer player = context.player();
            context.server().execute(() -> {
                if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) return;
                ServerPreviewManager.get(player).ifPresent(prev -> {
                    EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(prev.defId()).orElse(null);
                    if (def == null) return;

                    // Keep the double-precision centre as canonical reference to avoid rounding drift.
                    double cx = prev.cx() + payload.dx();
                    double cz = prev.cz() + payload.dz();
                    int    y  = prev.origin().getY() + payload.dy();

                    Rotation newRot = payload.rotate() ? stepRotation(prev.rotation()) : prev.rotation();

                    // Derive the integer corner origin from the centre + new rotation.
                    double w = def.size.getX() - 1.0;
                    double d = def.size.getZ() - 1.0;
                    double[] off = centerOffsetXZ(newRot, w, d);
                    BlockPos newOrigin = new BlockPos(
                            (int) Math.round(cx - off[0]),
                            y,
                            (int) Math.round(cz - off[1]));

                    SelectionManager.setRotation(player, newRot);
                    ServerPreviewManager.startPreviewMoved(player, prev.defId(), newOrigin, cx, cz, newRot, true);
                });
            });
        });
    }

    private static Rotation stepRotation(Rotation r) {
        return switch (r) {
            case NONE                -> Rotation.CLOCKWISE_90;
            case CLOCKWISE_90        -> Rotation.CLOCKWISE_180;
            case CLOCKWISE_180       -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.NONE;
        };
    }

    /**
     * Centre offset from the corner origin for each rotation (derived from transformRelPos):
     *   NONE   → (+½(W-1),  +½(D-1))
     *   CW90   → (-½(D-1),  +½(W-1))   [block (rx,rz)→(-rz,rx)]
     *   CW180  → (-½(W-1),  -½(D-1))
     *   CCW90  → (+½(D-1),  -½(W-1))
     */
    private static double[] centerOffsetXZ(Rotation rot, double w, double d) {
        return switch (rot) {
            case NONE                -> new double[]{ w / 2.0,  d / 2.0};
            case CLOCKWISE_90        -> new double[]{-d / 2.0,  w / 2.0};
            case CLOCKWISE_180       -> new double[]{-w / 2.0, -d / 2.0};
            case COUNTERCLOCKWISE_90 -> new double[]{ d / 2.0, -w / 2.0};
        };
    }

    public static InstanceListPayload buildInstanceListPayload(net.minecraft.server.MinecraftServer server) {
        return new InstanceListPayload(
            Battleevents.EVENT_REGISTRY.getAllInstances().stream()
                .sorted((a, b) -> {
                    int so = statusOrder(a.status.name()) - statusOrder(b.status.name());
                    return so != 0 ? so : a.instanceId.compareTo(b.instanceId);
                })
                .map(inst -> {
                    EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
                    String defName = def != null ? def.name : inst.defId;
                    int total  = def != null ? (int) def.containers.stream().filter(c -> !c.ignored).count() : 0;
                    int looted = def != null ? (int) def.containers.stream()
                        .filter(c -> !c.ignored && inst.lootedContainers.contains(LootTracker.containerWorldPos(inst, c)))
                        .count() : 0;
                    long pending = BattleEventsCommand.pendingTicksFor(inst.instanceId, server);
                    return new InstanceListPayload.InstEntry(
                        inst.instanceId, inst.defId, defName,
                        inst.status.name(),
                        inst.dimension.identifier().toString(),
                        inst.origin.getX(), inst.origin.getY(), inst.origin.getZ(),
                        total, looted, (int) pending
                    );
                })
                .toList()
        );
    }

    private static int statusOrder(String status) {
        return switch (status) {
            case "ACTIVE"    -> 0;
            case "BUILT"     -> 1;
            case "COMPLETED" -> 2;
            default          -> 3;
        };
    }

    public static EventListPayload buildListPayload() {
        return new EventListPayload(
            Battleevents.EVENT_REGISTRY.getAllDefinitions().stream()
                .map(def -> new EventListPayload.DefEntry(
                    def.id, def.name, def.containers.size(),
                    Battleevents.EVENT_REGISTRY.getInstancesForDefinition(def.id).stream()
                        .map(inst -> new EventListPayload.InstEntry(inst.instanceId, inst.status.name()))
                        .toList()
                ))
                .toList()
        );
    }

    private static void handleSave(SaveEditorPayload payload, ServerPlayer player) {
        if (!net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS)
                .test(player.createCommandSourceStack())) {
            player.sendSystemMessage(Component.literal("§c[BattleEvents] No permission."));
            return;
        }
        Battleevents.EVENT_REGISTRY.getDefinition(payload.defId()).ifPresentOrElse(def -> {
            if (payload.defName() != null && !payload.defName().isBlank()) def.name = payload.defName();
            def.startMessage      = payload.startMessage().isBlank()      ? null : payload.startMessage();
            def.countdownMessage  = payload.countdownMessage().isBlank()  ? null : payload.countdownMessage();
            def.defaultMessage    = payload.defDefaultMessage().isBlank() ? null : payload.defDefaultMessage();
            def.completionMessage = payload.completionMessage().isBlank() ? null : payload.completionMessage();
            def.allowBlockEdit    = payload.allowBlockEdit();
            def.allowExplosions   = payload.allowExplosions();
            def.allowPvp          = payload.allowPvp();
            def.deathDropPercent  = payload.deathDropPercent();
            var containers = def.containers;
            var messages   = payload.containerMessages();
            var ignored    = payload.ignoredContainers();
            for (int i = 0; i < containers.size() && i < messages.size(); i++) {
                String m = messages.get(i);
                containers.get(i).customMessage = m.isBlank() ? null : m;
                containers.get(i).ignored = i < ignored.size() && Boolean.TRUE.equals(ignored.get(i));
            }
            Battleevents.EVENT_REGISTRY.saveDefinition(def);
            player.sendSystemMessage(Component.literal(
                "§a[BattleEvents] Event '§e" + def.name + "§a' saved."));
            if (payload.returnToList()) {
                ServerPlayNetworking.send(player, buildListPayload());
            }
        }, () -> player.sendSystemMessage(Component.literal(
            "§c[BattleEvents] Unknown event id: " + payload.defId())));
    }

    private static void handleFind(FindContainerPayload payload, ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        BlockPos pos = new BlockPos(payload.x(), payload.y(), payload.z());
        for (int burst = 0; burst < 4; burst++) {
            level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, true, false,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                8, 0.4, 0.4, 0.4, 0.0);
        }
    }
}
