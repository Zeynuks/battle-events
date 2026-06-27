package io.github.zeynuks.battleevents.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.zeynuks.battleevents.client.gui.EventEditorScreen;
import io.github.zeynuks.battleevents.client.gui.EventListScreen;
import io.github.zeynuks.battleevents.client.preview.GhostRenderer;
import io.github.zeynuks.battleevents.client.preview.PreviewSession;
import io.github.zeynuks.battleevents.client.selection.SelectionRenderer;
import io.github.zeynuks.battleevents.client.selection.SelectionSession;
import io.github.zeynuks.battleevents.network.EventListPayload;
import io.github.zeynuks.battleevents.network.OpenEditorPayload;
import io.github.zeynuks.battleevents.network.RequestListPayload;
import io.github.zeynuks.battleevents.network.SelectionPos1Payload;
import io.github.zeynuks.battleevents.network.StartPreviewPayload;
import io.github.zeynuks.battleevents.network.StopPreviewPayload;
import io.github.zeynuks.battleevents.network.WandCursorPayload;
import io.github.zeynuks.battleevents.selection.WandItem;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

public class BattleeventsClient implements ClientModInitializer {

  /**
   * Set by EventListScreen before sending "bt edit" — consumed once by the OpenEditorPayload
   * receiver.
   */
  public static EventListPayload pendingListReturn = null;

  public static final KeyMapping.Category BATTLEEVENTS_CATEGORY = KeyMapping.Category.register(
      Identifier.fromNamespaceAndPath("battleevents", "custom_category")
  );

  public static final KeyMapping KEY_OPEN_LIST = KeyBindingHelper.registerKeyBinding(
      new KeyMapping(
          "key.battleevents.open_list",
          InputConstants.Type.KEYSYM,
          GLFW.GLFW_KEY_U,
          BATTLEEVENTS_CATEGORY
      )
  );

  @Override
  public void onInitializeClient() {
    ClientTickEvents.END_CLIENT_TICK.register(client -> {
      while (KEY_OPEN_LIST.consumeClick()) {
        if (client.player != null && client.getConnection() != null) {
          ClientPlayNetworking.send(new RequestListPayload());
        }
      }
    });
    ClientPlayNetworking.registerGlobalReceiver(OpenEditorPayload.ID, (payload, context) -> {
      EventListPayload back = pendingListReturn;
      pendingListReturn = null;
      context.client()
          .execute(() -> context.client().setScreen(new EventEditorScreen(payload, back)));
    });

    ClientPlayNetworking.registerGlobalReceiver(EventListPayload.ID, (payload, context) ->
        context.client().execute(() -> context.client().setScreen(new EventListScreen(payload))));

    ClientPlayNetworking.registerGlobalReceiver(StartPreviewPayload.ID, (payload, context) -> {
      context.client().execute(() -> {
        BlockPos origin = new BlockPos(payload.originX(), payload.originY(), payload.originZ());
        Rotation rotation = Rotation.valueOf(payload.rotation());
        Mirror mirror = Mirror.valueOf(payload.mirror());

        List<PreviewSession.GhostBlock> blocks = payload.blocks().stream()
            .map(e -> {
              BlockState rawState = Block.stateById(e.stateId());
              BlockState transformedState = rawState.mirror(mirror).rotate(rotation);
              BlockPos relPos = transformRelPos(e.rx(), e.ry(), e.rz(), rotation, mirror);
              return new PreviewSession.GhostBlock(relPos, transformedState);
            })
            .toList();

        PreviewSession.CURRENT = new PreviewSession(payload.defId(), origin, blocks);
      });
    });

    ClientPlayNetworking.registerGlobalReceiver(StopPreviewPayload.TYPE, (payload, context) ->
        context.client().execute(() -> PreviewSession.CURRENT = null)
    );

    GhostRenderer.register();
    SelectionRenderer.register();

    // ── Selection payload: pos1 set or cleared by server ─────────────
    ClientPlayNetworking.registerGlobalReceiver(SelectionPos1Payload.ID, (payload, context) ->
        context.client().execute(() ->
            SelectionSession.pos1 = payload.active()
                ? new BlockPos(payload.x(), payload.y(), payload.z())
                : null));

    ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
      SelectionSession.pos1 = null;
      SelectionSession.airDepth = 10;
    });

    // ── LMB in air → pos1 ─────────────────────────────────────────────
    ClientPreAttackCallback.EVENT.register((mc, player, clickCount) -> {
      if (!(player.getMainHandItem().getItem() instanceof WandItem)) {
        return false;
      }
      HitResult hit = mc.hitResult;
      // If pointing at a block, AttackBlockCallback handles it server-side — don't intercept
      if (hit instanceof BlockHitResult && hit.getType() == HitResult.Type.BLOCK) {
        return false;
      }
      // Air: send cursor as pos1
      BlockPos cursor = SelectionRenderer.getCursorPos(mc);
      ClientPlayNetworking.send(
          new WandCursorPayload(true, cursor.getX(), cursor.getY(), cursor.getZ()));
      return true; // cancel vanilla air-attack (no-op anyway, but prevents ghost swing)
    });

    // Scroll-wheel depth adjustment is handled by ScrollDepthMixin.
  }

  private static BlockPos transformRelPos(int rx, int ry, int rz,
      Rotation rotation, Mirror mirror) {
    int mx = rx, mz = rz;
    switch (mirror) {
      case LEFT_RIGHT -> mz = -mz;
      case FRONT_BACK -> mx = -mx;
      default -> {
      }
    }
    return switch (rotation) {
      case COUNTERCLOCKWISE_90 -> new BlockPos(mz, ry, -mx);
      case CLOCKWISE_90 -> new BlockPos(-mz, ry, mx);
      case CLOCKWISE_180 -> new BlockPos(-mx, ry, -mz);
      default -> new BlockPos(mx, ry, mz);
    };
  }
}
