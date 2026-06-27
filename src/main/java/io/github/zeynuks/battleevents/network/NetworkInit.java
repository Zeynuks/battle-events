package io.github.zeynuks.battleevents.network;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.selection.SelectionManager;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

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
                String cmd = payload.resolvedCommand()
                    .replace("@a", "@s")
                    .replace("@p", "@s");
                try {
                    // performPrefixedCommand strips the leading '/' and runs as the given source
                    context.server().getCommands().performPrefixedCommand(
                        player.createCommandSourceStack().withSuppressedOutput(), cmd);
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
            def.defaultMessage    = payload.defDefaultMessage().isBlank() ? null : payload.defDefaultMessage();
            def.completionMessage = payload.completionMessage().isBlank() ? null : payload.completionMessage();
            def.allowBlockEdit    = payload.allowBlockEdit();
            def.allowExplosions   = payload.allowExplosions();
            def.allowPvp          = payload.allowPvp();
            def.deathDropPercent  = payload.deathDropPercent();
            var containers = def.containers;
            var messages   = payload.containerMessages();
            for (int i = 0; i < containers.size() && i < messages.size(); i++) {
                String m = messages.get(i);
                containers.get(i).customMessage = m.isBlank() ? null : m;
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
