package io.github.zeynuks.battleevents;

import io.github.zeynuks.battleevents.command.BattleEventsCommand;
import io.github.zeynuks.battleevents.event.EventRegistry;
import io.github.zeynuks.battleevents.network.NetworkInit;
import io.github.zeynuks.battleevents.preview.ServerPreviewManager;
import io.github.zeynuks.battleevents.runtime.InteractionGuard;
import io.github.zeynuks.battleevents.runtime.LootTracker;
import io.github.zeynuks.battleevents.selection.SelectionManager;
import io.github.zeynuks.battleevents.selection.WandItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import io.github.zeynuks.battleevents.runtime.DeathRestoreData;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Battleevents implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("battleevents");
    public static EventRegistry EVENT_REGISTRY;
    public static BattleEventsConfig CONFIG;
    public static WandItem WAND;

    @Override
    public void onInitialize() {
        java.nio.file.Path configDir = FabricLoader.getInstance().getConfigDir().resolve("battleevents");
        CONFIG = BattleEventsConfig.load(configDir);
        EVENT_REGISTRY = new EventRegistry(configDir);
        EVENT_REGISTRY.load();

        ResourceKey<Item> wandKey = ResourceKey.create(
            Registries.ITEM, Identifier.fromNamespaceAndPath("battleevents", "wand"));
        WAND = Registry.register(
            BuiltInRegistries.ITEM,
            wandKey,
            new WandItem(new Item.Properties().setId(wandKey).stacksTo(1))
        );

        // LMB on block with wand → set pos1 (only in selection mode)
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (level.isClientSide()) return InteractionResult.PASS;
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
            if (!(serverPlayer.getMainHandItem().getItem() instanceof WandItem)) return InteractionResult.PASS;
            // In place/preview mode, LMB does nothing (only RMB repositions)
            if (SelectionManager.isInPlaceMode(serverPlayer)) return InteractionResult.FAIL;
            if (ServerPreviewManager.has(serverPlayer)) return InteractionResult.FAIL;
            SelectionManager.setPos1(serverPlayer, pos);
            return InteractionResult.SUCCESS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
            BattleEventsCommand.register(dispatcher)
        );

        NetworkInit.registerPayloads();
        NetworkInit.registerServerHandlers();
        ServerTickEvents.END_SERVER_TICK.register(BattleEventsCommand::tickScheduler);
        InteractionGuard.register();
        LootTracker.register();

        // Restore kept items to the respawned player after deathDropPercent split
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            if (alive) return; // end-portal respawn — vanilla already copied inventory
            java.util.List<net.minecraft.world.item.ItemStack> items =
                DeathRestoreData.PENDING_RESTORE.remove(oldPlayer.getUUID());
            if (items == null) return;
            for (net.minecraft.world.item.ItemStack s : items) {
                if (!s.isEmpty() && !newPlayer.getInventory().add(s)) {
                    newPlayer.drop(s, false);
                }
            }
        });
    }
}
