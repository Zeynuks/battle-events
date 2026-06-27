package io.github.zeynuks.battleevents.client.gui;

import io.github.zeynuks.battleevents.network.EventListPayload;
import io.github.zeynuks.battleevents.network.FindContainerPayload;
import io.github.zeynuks.battleevents.network.OpenEditorPayload;
import io.github.zeynuks.battleevents.network.SaveEditorPayload;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class EventEditorScreen extends Screen {

  private static final int PER_PAGE = 4;
  private static final int FIELD_HALF_W = 150;

  private static final int DEFAULT_LABEL_Y = 28;
  private static final int DEFAULT_BOX_Y = 38;
  private static final int COMPLETION_LABEL_Y = 62;
  private static final int COMPLETION_BOX_Y = 72;
  private static final int FLAGS_LABEL_Y = 98;
  private static final int FLAGS_ROW_Y = 108;
  private static final int DROP_LABEL_Y = 133;
  private static final int DROP_BOX_Y = 143;

  private static final int CONTAINER_LABEL_Y = 35;
  private static final int CONTAINER_START_Y = 50;
  private static final int ROW_H = 38;
  private static final int FLAG_BTN_W = 92;

  private final OpenEditorPayload data;
  private final EventListPayload backPayload; // null when opened via command, non-null from list GUI
  private final String[] messages;
  private String defaultMessage;
  private String completionMessage;
  private int page = 0;

  private boolean flagAllowBlockEdit;
  private boolean flagAllowExplosions;
  private boolean flagAllowPvp;
  private int deathDropPercent;

  public EventEditorScreen(OpenEditorPayload data) {
    this(data, null);
  }

  public EventEditorScreen(OpenEditorPayload data, EventListPayload backPayload) {
    super(Component.literal("Event #" + data.defId() + " — " + data.defName()));
    this.data = data;
    this.backPayload = backPayload;
    this.defaultMessage = data.defDefaultMessage();
    this.completionMessage = data.defCompletionMessage();
    this.flagAllowBlockEdit = data.defAllowBlockEdit();
    this.flagAllowExplosions = data.defAllowExplosions();
    this.flagAllowPvp = data.defAllowPvp();
    this.deathDropPercent = data.defDeathDropPercent();

    this.messages = new String[data.containers().size()];
    for (int i = 0; i < messages.length; i++) {
      messages[i] = data.containers().get(i).message();
    }
  }

  @Override
  protected void init() {
    super.init();
    buildWidgets();
  }

  private void buildWidgets() {
    clearWidgets();
    int cx = this.width / 2;
    int totalContainers = data.containers().size();

    if (page == 0) {
      addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, DEFAULT_LABEL_Y, FIELD_HALF_W * 2, 10,
          Component.literal("Default message:"), this.font));

      EditBox defaultMsgBox = new EditBox(this.font, cx - FIELD_HALF_W, DEFAULT_BOX_Y,
          FIELD_HALF_W * 2, 20, Component.literal("Default message"));
      defaultMsgBox.setMaxLength(256);
      defaultMsgBox.setValue(defaultMessage);
      defaultMsgBox.setHint(Component.literal("§8Default message — %player% %event% %container%"));
      defaultMsgBox.setResponder(text -> this.defaultMessage = text);
      addRenderableWidget(defaultMsgBox);

      addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, COMPLETION_LABEL_Y, FIELD_HALF_W * 2, 10,
          Component.literal("Completion message:"), this.font));

      EditBox completionMsgBox = new EditBox(this.font, cx - FIELD_HALF_W, COMPLETION_BOX_Y,
          FIELD_HALF_W * 2, 20, Component.literal("Completion message"));
      completionMsgBox.setMaxLength(256);
      completionMsgBox.setValue(completionMessage);
      completionMsgBox.setHint(Component.literal("§8Completion message — %event% (empty = use global config)"));
      completionMsgBox.setResponder(text -> this.completionMessage = text);
      addRenderableWidget(completionMsgBox);

      addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, FLAGS_LABEL_Y, FIELD_HALF_W * 2, 10,
          Component.literal("§7Flags:"), this.font));
      int flagStartX = cx - FIELD_HALF_W;

      addRenderableWidget(Button.builder(flagLabel("Block Edit", flagAllowBlockEdit), b -> {
        flagAllowBlockEdit = !flagAllowBlockEdit;
        b.setMessage(flagLabel("Block Edit", flagAllowBlockEdit));
      }).pos(flagStartX, FLAGS_ROW_Y).size(FLAG_BTN_W, 20).build());

      addRenderableWidget(Button.builder(flagLabel("Explosions", flagAllowExplosions), b -> {
        flagAllowExplosions = !flagAllowExplosions;
        b.setMessage(flagLabel("Explosions", flagAllowExplosions));
      }).pos(flagStartX + FLAG_BTN_W + 2, FLAGS_ROW_Y).size(FLAG_BTN_W, 20).build());

      addRenderableWidget(Button.builder(flagLabel("PvP", flagAllowPvp), b -> {
        flagAllowPvp = !flagAllowPvp;
        b.setMessage(flagLabel("PvP", flagAllowPvp));
      }).pos(flagStartX + (FLAG_BTN_W + 2) * 2, FLAGS_ROW_Y).size(FLAG_BTN_W, 20).build());

      addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, DROP_LABEL_Y, FIELD_HALF_W * 2, 10,
          Component.literal("§7Drop % on death §8(0–100):"), this.font));

      EditBox dropPctBox = new EditBox(this.font, cx - FIELD_HALF_W, DROP_BOX_Y, 60, 20,
          Component.empty());
      dropPctBox.setMaxLength(3);
      dropPctBox.setFilter(s -> s.isEmpty() || s.matches("\\d{1,3}"));
      dropPctBox.setValue(String.valueOf(deathDropPercent));
      dropPctBox.setResponder(text -> {
        if (!text.isEmpty()) {
          try {
            this.deathDropPercent = Math.clamp(Integer.parseInt(text), 0, 100);
          } catch (NumberFormatException ignored) {
          }
        }
      });
      addRenderableWidget(dropPctBox);

    } else {
      addRenderableWidget(
          new StringWidget(cx - FIELD_HALF_W, CONTAINER_LABEL_Y, FIELD_HALF_W * 2, 10,
              Component.literal("§7Containers:"), this.font));

      int from = (page - 1) * PER_PAGE;

      for (int i = 0; i < PER_PAGE; i++) {
        int idx = from + i;
        if (idx >= totalContainers) {
          break;
        }

        OpenEditorPayload.ContainerInfo ci = data.containers().get(idx);
        int rowY = CONTAINER_START_Y + i * ROW_H;

        String labelStr =
            (idx + 1) + ". §e" + prettifyBlock(ci.blockType()) + " §7@(" + ci.rx() + "," + ci.ry()
                + "," + ci.rz() + ")";
        addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, rowY, FIELD_HALF_W * 2, 10,
            Component.literal(labelStr), this.font));

        EditBox box = new EditBox(this.font, cx - FIELD_HALF_W, rowY + 14, FIELD_HALF_W * 2 - 48,
            20, Component.empty());
        box.setMaxLength(256);
        box.setValue(messages[idx]);
        box.setHint(Component.literal("§8Custom message (empty = use default)"));
        final int finalIdx = idx;
        box.setResponder(text -> messages[finalIdx] = text);
        addRenderableWidget(box);

        addRenderableWidget(Button.builder(Component.literal("Find"), btn -> {
          int ax = data.originX() + ci.rx();
          int ay = data.originY() + ci.ry();
          int az = data.originZ() + ci.rz();
          ClientPlayNetworking.send(new FindContainerPayload(ax, ay, az));
        }).pos(cx + FIELD_HALF_W - 44, rowY + 14).size(44, 20).build());
      }
    }

    int navY = this.height - 46;
    int actY = this.height - 24;

    int containerPages = (int) Math.ceil((double) totalContainers / PER_PAGE);
    int totalPages = 1 + Math.max(0, containerPages);

    addRenderableWidget(new StringWidget(cx - 50, this.height - 49, 100, 10,
        Component.literal("Page " + (page + 1) + " / " + totalPages)
            .withStyle(s -> s.withColor(0x888888)), this.font));

    Button prev = Button.builder(Component.literal("◀ Prev"), btn -> {
      page--;
      buildWidgets();
    }).pos(cx - FIELD_HALF_W, navY).size(58, 20).build();
    prev.active = page > 0;
    addRenderableWidget(prev);

    Button next = Button.builder(Component.literal("Next ▶"), btn -> {
      page++;
      buildWidgets();
    }).pos(cx + FIELD_HALF_W - 58, navY).size(58, 20).build();
    next.active = page < totalPages - 1;
    addRenderableWidget(next);

    addRenderableWidget(Button.builder(Component.literal("Save"), btn -> save())
        .pos(cx - 54, actY).size(52, 20).build());
    addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> cancel())
        .pos(cx + 2, actY).size(52, 20).build());
  }

  private static Component flagLabel(String name, boolean value) {
    return Component.literal((value ? "§a✓ " : "§c✗ ") + name);
  }

  private void cancel() {
    if (backPayload != null) {
      Minecraft.getInstance().setScreen(new EventListScreen(backPayload));
    } else {
      onClose();
    }
  }

  private void save() {
    ClientPlayNetworking.send(new SaveEditorPayload(
        data.defId(),
        defaultMessage,
        completionMessage,
        List.of(messages),
        flagAllowBlockEdit,
        flagAllowExplosions,
        flagAllowPvp,
        deathDropPercent,
        backPayload != null  // server will reply with a fresh EventListPayload
    ));
    // If opened from list: close editor now; fresh list arrives from server and reopens the screen
    // If opened directly: close as usual
    onClose();
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
    super.render(g, mouseX, mouseY, delta);
    int cx = this.width / 2;
    g.drawCenteredString(this.font, this.title, cx, 10, 0xFFFF55);
  }

  private static String prettifyBlock(String blockType) {
    int colon = blockType.indexOf(':');
    String raw = colon >= 0 ? blockType.substring(colon + 1) : blockType;
    StringBuilder sb = new StringBuilder();
    for (String part : raw.split("_")) {
      if (!part.isEmpty()) {
        sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
      }
    }
    return sb.toString().trim();
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }
}