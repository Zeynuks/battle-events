package io.github.zeynuks.battleevents.client.gui;

import io.github.zeynuks.battleevents.client.highlight.ContainerHighlight;
import io.github.zeynuks.battleevents.network.DeleteEventPayload;
import io.github.zeynuks.battleevents.network.EventListPayload;
import io.github.zeynuks.battleevents.network.FindContainerPayload;
import io.github.zeynuks.battleevents.network.OpenEditorPayload;
import io.github.zeynuks.battleevents.network.PreviewMessagePayload;
import io.github.zeynuks.battleevents.network.SaveEditorPayload;
import net.minecraft.core.BlockPos;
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
  private static final int FLAG_BTN_W = 92;
  private static final int TEST_BTN_W = 44;
  private static final int IGNORE_BTN_W = 52;
  private static final int ROW_H = 38;

  private static final int P0_NAME_LBL = 22;
  private static final int P0_NAME_BOX = 32;
  private static final int P0_START_LBL = 54;
  private static final int P0_START_BOX = 64;
  private static final int P0_DEF_LBL = 87;
  private static final int P0_DEF_BOX = 97;
  private static final int P0_COMP_LBL = 120;
  private static final int P0_COMP_BOX = 130;
  private static final int P0_FLAGS_LBL = 153;
  private static final int P0_FLAGS_ROW = 163;
  private static final int P0_DROP_LBL = 187;
  private static final int P0_DROP_BOX = 197;

  private static final int PC_HEADER_Y = 35;
  private static final int PC_START_Y = 50;

  private final OpenEditorPayload data;
  private final EventListPayload backPayload;

  private String name;
  private String startMessage;
  private String defaultMessage;
  private String completionMessage;
  private final String[] messages;
  private final boolean[] ignored;
  private boolean flagAllowBlockEdit;
  private boolean flagAllowExplosions;
  private boolean flagAllowPvp;
  private int deathDropPercent;

  private int page = 0;
  private boolean pendingDelete = false;

  public EventEditorScreen(OpenEditorPayload data) {
    this(data, null);
  }

  public EventEditorScreen(OpenEditorPayload data, EventListPayload backPayload) {
    super(Component.literal("Event #" + data.defId()));
    this.data = data;
    this.backPayload = backPayload;
    this.name = data.defName();
    this.startMessage = data.defStartMessage();
    this.defaultMessage = data.defDefaultMessage();
    this.completionMessage = data.defCompletionMessage();
    this.flagAllowBlockEdit = data.defAllowBlockEdit();
    this.flagAllowExplosions = data.defAllowExplosions();
    this.flagAllowPvp = data.defAllowPvp();
    this.deathDropPercent = data.defDeathDropPercent();

    this.messages = new String[data.containers().size()];
    this.ignored  = new boolean[data.containers().size()];
    for (int i = 0; i < messages.length; i++) {
      messages[i] = data.containers().get(i).message();
      ignored[i]  = data.containers().get(i).ignored();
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
    int navY = this.height - 46;
    int actY = this.height - 24;

    if (pendingDelete) {
      buildDeleteConfirmation(cx, navY, actY);
      return;
    }

    if (page == 0) {
      buildSettingsPage(cx);
    } else {
      buildContainerPage(cx, page - 1);
    }

    int totalPages = totalPages();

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

    addRenderableWidget(Button.builder(Component.literal("§cDelete"), btn -> {
      pendingDelete = true;
      buildWidgets();
    }).pos(cx - FIELD_HALF_W, actY).size(60, 20).build());

    addRenderableWidget(
        Button.builder(Component.literal("Save"), btn -> save()).pos(cx - 54, actY).size(52, 20)
            .build());
    addRenderableWidget(
        Button.builder(Component.literal("Cancel"), btn -> cancel()).pos(cx + 2, actY).size(52, 20)
            .build());
  }

  private void buildSettingsPage(int cx) {
    int boxW = FIELD_HALF_W * 2 - TEST_BTN_W - 4;
    int testX = cx + FIELD_HALF_W - TEST_BTN_W;

    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_NAME_LBL, FIELD_HALF_W * 2, 10,
        Component.literal("§7Event name:"), this.font));
    EditBox nameBox = new EditBox(this.font, cx - FIELD_HALF_W, P0_NAME_BOX, FIELD_HALF_W * 2, 20,
        Component.empty());
    nameBox.setMaxLength(64);
    nameBox.setValue(name);
    nameBox.setResponder(t -> this.name = t);
    addRenderableWidget(nameBox);

    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_START_LBL, FIELD_HALF_W * 2, 10,
        Component.literal("§7Start message:"), this.font));
    EditBox startBox = new EditBox(this.font, cx - FIELD_HALF_W, P0_START_BOX, boxW, 20,
        Component.empty());
    startBox.setMaxLength(2048);
    startBox.setValue(startMessage);
    setBoundedHint(startBox, boxW, "§8Broadcast on §e/bt start §8— %event%");
    startBox.setResponder(t -> this.startMessage = t);
    addRenderableWidget(startBox);
    addRenderableWidget(testButton(testX, P0_START_BOX, () -> previewMessage(startMessage, "")));

    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_DEF_LBL, FIELD_HALF_W * 2, 10,
        Component.literal("§7Default container message:"), this.font));
    EditBox defBox = new EditBox(this.font, cx - FIELD_HALF_W, P0_DEF_BOX, boxW, 20,
        Component.empty());
    defBox.setMaxLength(2048);
    defBox.setValue(defaultMessage);
    setBoundedHint(defBox, boxW, "§8Fallback for all containers — %player% %event% %container%");
    defBox.setResponder(t -> this.defaultMessage = t);
    addRenderableWidget(defBox);
    addRenderableWidget(
        testButton(testX, P0_DEF_BOX, () -> previewMessage(defaultMessage, "Chest")));

    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_COMP_LBL, FIELD_HALF_W * 2, 10,
        Component.literal("§7Completion message:"), this.font));
    EditBox compBox = new EditBox(this.font, cx - FIELD_HALF_W, P0_COMP_BOX, boxW, 20,
        Component.empty());
    compBox.setMaxLength(2048);
    compBox.setValue(completionMessage);
    setBoundedHint(compBox, boxW, "§8Broadcast when all containers looted — %event%");
    compBox.setResponder(t -> this.completionMessage = t);
    addRenderableWidget(compBox);
    addRenderableWidget(
        testButton(testX, P0_COMP_BOX, () -> previewMessage(completionMessage, "")));

    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_FLAGS_LBL, FIELD_HALF_W * 2, 10,
        Component.literal("§7Flags:"), this.font));
    int flagX = cx - FIELD_HALF_W;
    addRenderableWidget(Button.builder(flagLabel("Block Edit", flagAllowBlockEdit), b -> {
      flagAllowBlockEdit = !flagAllowBlockEdit;
      b.setMessage(flagLabel("Block Edit", flagAllowBlockEdit));
    }).pos(flagX, P0_FLAGS_ROW).size(FLAG_BTN_W, 20).build());
    addRenderableWidget(Button.builder(flagLabel("Explosions", flagAllowExplosions), b -> {
      flagAllowExplosions = !flagAllowExplosions;
      b.setMessage(flagLabel("Explosions", flagAllowExplosions));
    }).pos(flagX + FLAG_BTN_W + 2, P0_FLAGS_ROW).size(FLAG_BTN_W, 20).build());
    addRenderableWidget(Button.builder(flagLabel("PvP", flagAllowPvp), b -> {
      flagAllowPvp = !flagAllowPvp;
      b.setMessage(flagLabel("PvP", flagAllowPvp));
    }).pos(flagX + (FLAG_BTN_W + 2) * 2, P0_FLAGS_ROW).size(FLAG_BTN_W, 20).build());

    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_DROP_LBL, FIELD_HALF_W * 2, 10,
        Component.literal("§7Drop % on death §8(0 = keep all, 100 = drop all):"), this.font));
    EditBox dropBox = new EditBox(this.font, cx - FIELD_HALF_W, P0_DROP_BOX, 60, 20,
        Component.empty());
    dropBox.setMaxLength(3);
    dropBox.setFilter(s -> s.isEmpty() || s.matches("\\d{1,3}"));
    dropBox.setValue(String.valueOf(deathDropPercent));
    dropBox.setResponder(text -> {
      if (!text.isEmpty()) {
        try {
          this.deathDropPercent = Math.clamp(Integer.parseInt(text), 0, 100);
        } catch (NumberFormatException ignored) {
        }
      }
    });
    addRenderableWidget(dropBox);
  }

  private void buildContainerPage(int cx, int containerPage) {
    // Layout (300px total, right to left): Find(44) | gap(4) | Ignore(52) | gap(4) | Test(44) | gap(4) | EditBox
    int findX   = cx + FIELD_HALF_W - 44;
    int ignoreX = findX - IGNORE_BTN_W - 4;
    int testX   = ignoreX - TEST_BTN_W - 4;
    int boxW    = testX - 4 - (cx - FIELD_HALF_W);

    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, PC_HEADER_Y, FIELD_HALF_W * 2, 10,
        Component.literal("§7Containers:"), this.font));

    int from = containerPage * PER_PAGE;
    int total = data.containers().size();

    for (int i = 0; i < PER_PAGE; i++) {
      int idx = from + i;
      if (idx >= total) break;

      OpenEditorPayload.ContainerInfo ci = data.containers().get(idx);
      int rowY = PC_START_Y + i * ROW_H;

      String labelStr =
          (idx + 1) + ". §e" + prettifyBlock(ci.blockType()) + " §7@(" + ci.rx() + "," + ci.ry()
              + "," + ci.rz() + ")";
      addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, rowY, FIELD_HALF_W * 2, 10,
          Component.literal(labelStr), this.font));

      EditBox box = new EditBox(this.font, cx - FIELD_HALF_W, rowY + 14, boxW, 20,
          Component.empty());
      box.setMaxLength(2048);
      box.setValue(messages[idx]);
      setBoundedHint(box, boxW, "§8Custom message (empty = use default)");
      final int finalIdx = idx;
      box.setResponder(text -> messages[finalIdx] = text);
      addRenderableWidget(box);

      final int capturedIdx = idx;
      addRenderableWidget(testButton(testX, rowY + 14,
          () -> previewMessage(messages[capturedIdx], prettifyBlock(ci.blockType()))));

      // Ignore toggle — §a✓ Track (active) / §c✗ Skip (ignored)
      Button[] ignoreRef = new Button[1];
      ignoreRef[0] = Button.builder(ignoreLabel(ignored[capturedIdx]), btn -> {
        ignored[capturedIdx] = !ignored[capturedIdx];
        btn.setMessage(ignoreLabel(ignored[capturedIdx]));
      }).pos(ignoreX, rowY + 14).size(IGNORE_BTN_W, 20).build();
      addRenderableWidget(ignoreRef[0]);

      int ax = data.originX() + ci.rx();
      int ay = data.originY() + ci.ry();
      int az = data.originZ() + ci.rz();
      BlockPos containerPos = new BlockPos(ax, ay, az);
      boolean currentlyHighlighted = containerPos.equals(ContainerHighlight.highlighted);
      addRenderableWidget(Button.builder(findLabel(currentlyHighlighted), btn -> {
        if (containerPos.equals(ContainerHighlight.highlighted)) {
          ContainerHighlight.highlighted = null;
          btn.setMessage(findLabel(false));
        } else {
          ContainerHighlight.highlighted = containerPos;
          ClientPlayNetworking.send(new FindContainerPayload(ax, ay, az));
          btn.setMessage(findLabel(true));
        }
      }).pos(findX, rowY + 14).size(44, 20).build());
    }
  }

  private void buildDeleteConfirmation(int cx, int navY, int actY) {
    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, navY - 10, FIELD_HALF_W * 2, 10,
        Component.literal("§cDelete event §e#" + data.defId() + " — " + data.defName() + "§c?"),
        this.font));
    addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, navY + 2, FIELD_HALF_W * 2, 10,
        Component.literal("§7All instances and the structure file will also be removed."),
        this.font));

    addRenderableWidget(Button.builder(Component.literal("§cConfirm Delete"), btn -> {
      ClientPlayNetworking.send(new DeleteEventPayload(data.defId()));
      onClose();
    }).pos(cx - 110, actY).size(108, 20).build());

    addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> {
      pendingDelete = false;
      buildWidgets();
    }).pos(cx + 2, actY).size(108, 20).build());
  }

  private int totalPages() {
    int containerPages = (int) Math.ceil((double) data.containers().size() / PER_PAGE);
    return 1 + Math.max(0, containerPages);
  }

  private Button testButton(int x, int y, Runnable action) {
    return Button.builder(Component.literal("§dTest"), btn -> action.run()).pos(x, y)
        .size(TEST_BTN_W, 20).build();
  }

  private void setBoundedHint(EditBox box, int width, String hintText) {
    int innerWidth = width - 12;
    if (this.font.width(hintText) > innerWidth) {
      String truncated =
          this.font.plainSubstrByWidth(hintText, innerWidth - this.font.width("...")) + "...";
      box.setHint(Component.literal(truncated));
    } else {
      box.setHint(Component.literal(hintText));
    }
  }

  private void previewMessage(String template, String containerType) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player == null) {
      return;
    }

    if (template == null || template.isBlank()) {
      mc.player.displayClientMessage(Component.literal("§8[Preview] §7(empty — will use fallback)"),
          false);
      return;
    }

    String playerName = mc.player.getName().getString();
    String eventName = (name != null && !name.isBlank()) ? name : data.defName();
    String resolved = template.replace("%player%", playerName).replace("%event%", eventName)
        .replace("%container%", containerType.isEmpty() ? "Container" : containerType);

    if (resolved.startsWith("/")) {
      ClientPlayNetworking.send(new PreviewMessagePayload(resolved));
    } else {
      mc.player.displayClientMessage(Component.literal("§8[Preview] §r" + resolved), false);
    }
  }

  private void cancel() {
    if (backPayload != null) {
      Minecraft.getInstance().setScreen(new EventListScreen(backPayload));
    } else {
      onClose();
    }
  }

  private void save() {
    List<Boolean> ignoredList = new java.util.ArrayList<>(ignored.length);
    for (boolean b : ignored) ignoredList.add(b);
    ClientPlayNetworking.send(
        new SaveEditorPayload(data.defId(), name, startMessage, defaultMessage, completionMessage,
            List.of(messages), ignoredList, flagAllowBlockEdit, flagAllowExplosions, flagAllowPvp,
            deathDropPercent, backPayload != null));
    onClose();
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
    super.render(g, mouseX, mouseY, delta);
    int cx = this.width / 2;

    String titleStr =
        "§eEvent §f#" + data.defId() + " — §b" + ((name != null && !name.isBlank()) ? name
            : data.defName());
    g.drawCenteredString(this.font, titleStr, cx, 10, 0xFFFFFF);

    if (!pendingDelete) {
      g.drawCenteredString(this.font, "Page " + (page + 1) + " / " + totalPages(), cx,
          this.height - 49, 0x888888);
    }

    if (pendingDelete) {
      int navY = this.height - 46;
      g.fill(cx - FIELD_HALF_W - 6, navY - 18, cx + FIELD_HALF_W + 6, navY + 30, 0xCC000000);
    }
  }

  @Override
  public void removed() {
    ContainerHighlight.highlighted = null;
    super.removed();
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private static Component flagLabel(String name, boolean value) {
    return Component.literal((value ? "§a✓ " : "§c✗ ") + name);
  }

  private static Component ignoreLabel(boolean isIgnored) {
    return Component.literal(isIgnored ? "§c✗ Skip" : "§a✓ Track");
  }

  private static Component findLabel(boolean isHighlighted) {
    return Component.literal(isHighlighted ? "§7Hide" : "§eFind");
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
}