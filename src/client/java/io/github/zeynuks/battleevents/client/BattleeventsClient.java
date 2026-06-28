package io.github.zeynuks.battleevents.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.zeynuks.battleevents.client.gui.EventEditorScreen;
import io.github.zeynuks.battleevents.client.gui.EventListScreen;
import io.github.zeynuks.battleevents.client.gui.InstanceEditorScreen;
import io.github.zeynuks.battleevents.client.gui.InstanceListScreen;
import io.github.zeynuks.battleevents.client.highlight.ContainerHighlight;
import io.github.zeynuks.battleevents.client.preview.GhostRenderer;
import io.github.zeynuks.battleevents.client.preview.PreviewSession;
import io.github.zeynuks.battleevents.client.selection.SelectionRenderer;
import io.github.zeynuks.battleevents.client.selection.SelectionSession;
import io.github.zeynuks.battleevents.network.ClearHighlightPayload;
import io.github.zeynuks.battleevents.network.EventListPayload;
import io.github.zeynuks.battleevents.network.InstanceListPayload;
import io.github.zeynuks.battleevents.network.MovePreviewPayload;
import io.github.zeynuks.battleevents.network.OpenEditorPayload;
import io.github.zeynuks.battleevents.network.OpenInstanceEditorPayload;
import io.github.zeynuks.battleevents.network.RequestInstancesPayload;
import io.github.zeynuks.battleevents.network.RequestListPayload;
import io.github.zeynuks.battleevents.network.SelectionPos1Payload;
import io.github.zeynuks.battleevents.network.StartPreviewPayload;
import io.github.zeynuks.battleevents.network.StopPreviewPayload;
import io.github.zeynuks.battleevents.network.WandCursorPayload;
import io.github.zeynuks.battleevents.selection.WandItem;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.commands.Commands;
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
  public static EventListPayload    pendingListReturn      = null;
  public static InstanceListPayload pendingInstancesReturn = null;

  // ── Preview keyboard controls ─────────────────────────────────────────────
  // Indices: 0=UP 1=DOWN 2=LEFT 3=RIGHT 4=PLUS(=) 5=MINUS 6=R
  private static final int[] PREVIEW_GLFW_KEYS = {
      GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN,
      GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT,
      GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_MINUS,
      GLFW.GLFW_KEY_R
  };
  private static final int   PREVIEW_INITIAL_DELAY = 12; // ticks before hold-repeat
  private static final int   PREVIEW_REPEAT_RATE   = 3;  // ticks per repeat when held
  private static final int[] previewKeyTicks   = new int[7];
  private static final boolean[] previewKeyHeld = new boolean[7];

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

  public static final KeyMapping KEY_OPEN_INSTANCES = KeyBindingHelper.registerKeyBinding(
      new KeyMapping(
          "key.battleevents.open_instances",
          InputConstants.Type.KEYSYM,
          GLFW.GLFW_KEY_I,
          BATTLEEVENTS_CATEGORY
      )
  );

  @Override
  public void onInitializeClient() {
    ClientTickEvents.END_CLIENT_TICK.register(client -> {
      while (KEY_OPEN_LIST.consumeClick()) {
        if (client.player != null && client.getConnection() != null
            && Commands.LEVEL_GAMEMASTERS.check(client.player.permissions())) {
          ClientPlayNetworking.send(new RequestListPayload());
        }
      }
      while (KEY_OPEN_INSTANCES.consumeClick()) {
        if (client.player != null && client.getConnection() != null
            && Commands.LEVEL_GAMEMASTERS.check(client.player.permissions())) {
          ClientPlayNetworking.send(new RequestInstancesPayload());
        }
      }
      tickPreviewKeys(client);
    });
    ClientPlayNetworking.registerGlobalReceiver(OpenEditorPayload.ID, (payload, context) -> {
      EventListPayload back = pendingListReturn;
      pendingListReturn = null;
      context.client()
          .execute(() -> context.client().setScreen(new EventEditorScreen(payload, back)));
    });

    ClientPlayNetworking.registerGlobalReceiver(EventListPayload.ID, (payload, context) ->
        context.client().execute(() -> context.client().setScreen(new EventListScreen(payload))));

    ClientPlayNetworking.registerGlobalReceiver(InstanceListPayload.ID, (payload, context) ->
        context.client().execute(() -> context.client().setScreen(new InstanceListScreen(payload))));

    ClientPlayNetworking.registerGlobalReceiver(OpenInstanceEditorPayload.ID, (payload, context) -> {
      InstanceListPayload back = pendingInstancesReturn;
      pendingInstancesReturn = null;
      context.client().execute(() ->
          context.client().setScreen(new InstanceEditorScreen(payload, back)));
    });

    ClientPlayNetworking.registerGlobalReceiver(ClearHighlightPayload.ID, (payload, context) ->
        context.client().execute(() -> ContainerHighlight.highlighted = null));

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
    ContainerHighlight.register();

    // ── Selection payload: pos1 set or cleared by server ─────────────
    ClientPlayNetworking.registerGlobalReceiver(SelectionPos1Payload.ID, (payload, context) ->
        context.client().execute(() ->
            SelectionSession.pos1 = payload.active()
                ? new BlockPos(payload.x(), payload.y(), payload.z())
                : null));

    ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
      SelectionSession.pos1 = null;
      SelectionSession.airDepth = 10;
      ContainerHighlight.highlighted = null;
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

  /**
   * Camera-relative arrow-key / +/- / R controls for the active placement preview.
   * Only fires when a preview is shown and no screen is open.
   */
  private static void tickPreviewKeys(net.minecraft.client.Minecraft client) {
    if (PreviewSession.CURRENT == null || client.player == null
        || client.screen != null || client.getConnection() == null) {
      Arrays.fill(previewKeyTicks, 0);
      Arrays.fill(previewKeyHeld, false);
      return;
    }

    long window = client.getWindow().handle();

    // Snap player yaw to nearest cardinal direction.
    // Minecraft yaw: 0=South(+Z), 90=West(-X), 180=North(-Z), 270=East(+X)
    float yawRaw = client.player.getYRot();
    float yaw    = ((yawRaw % 360) + 360) % 360;
    int   snap   = ((int) Math.round(yaw / 90)) % 4; // 0=S 1=W 2=N 3=E

    // Forward and right vectors in [dx, dz] per snapped cardinal
    int[][] FWD = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
    int[][] RGT = {{-1, 0}, {0, 1}, {1, 0}, {0, -1}};

    for (int i = 0; i < PREVIEW_GLFW_KEYS.length; i++) {
      boolean down = GLFW.glfwGetKey(window, PREVIEW_GLFW_KEYS[i]) == GLFW.GLFW_PRESS;
      if (!down) {
        previewKeyTicks[i] = 0;
        previewKeyHeld[i]  = false;
        continue;
      }

      boolean fire;
      if (!previewKeyHeld[i]) {
        fire = true;
        previewKeyTicks[i] = 0;
      } else {
        previewKeyTicks[i]++;
        int t = previewKeyTicks[i];
        fire = t >= PREVIEW_INITIAL_DELAY && (t - PREVIEW_INITIAL_DELAY) % PREVIEW_REPEAT_RATE == 0;
      }
      previewKeyHeld[i] = true;

      if (fire) {
        int dx = 0, dy = 0, dz = 0;
        boolean rotate = false;
        switch (i) {
          case 0 -> { dx = FWD[snap][0]; dz = FWD[snap][1]; }   // UP    → forward
          case 1 -> { dx = -FWD[snap][0]; dz = -FWD[snap][1]; } // DOWN  → backward
          case 2 -> { dx = -RGT[snap][0]; dz = -RGT[snap][1]; } // LEFT
          case 3 -> { dx = RGT[snap][0];  dz = RGT[snap][1];  } // RIGHT
          case 4 -> dy =  1;   // = / +
          case 5 -> dy = -1;   // -
          case 6 -> rotate = true; // R
        }
        ClientPlayNetworking.send(new MovePreviewPayload(dx, dy, dz, rotate));
      }
    }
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
