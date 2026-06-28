package io.github.zeynuks.battleevents.client.gui;

import io.github.zeynuks.battleevents.client.highlight.ContainerHighlight;
import io.github.zeynuks.battleevents.network.FindContainerPayload;
import io.github.zeynuks.battleevents.network.InstanceListPayload;
import io.github.zeynuks.battleevents.network.OpenInstanceEditorPayload;
import io.github.zeynuks.battleevents.network.SaveInstanceEditorPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

public class InstanceEditorScreen extends Screen {

    private static final int PER_PAGE    = 5;
    private static final int FIELD_HALF_W = 150;
    private static final int FLAG_BTN_W  = 92;
    private static final int FIND_BTN_W  = 44;
    private static final int ROW_H       = 22;

    // Page 0 Y layout
    private static final int P0_INFO_Y    = 28;
    private static final int P0_FLAGS_LBL = 52;
    private static final int P0_FLAGS_ROW = 62;
    private static final int P0_DROP_LBL  = 88;
    private static final int P0_DROP_BOX  = 98;

    // Container page Y layout
    private static final int PC_HEADER_Y = 28;
    private static final int PC_START_Y  = 42;

    private final OpenInstanceEditorPayload data;
    private final InstanceListPayload backPayload;

    private boolean flagAllowBlockEdit;
    private boolean flagAllowExplosions;
    private boolean flagAllowPvp;
    private int deathDropPercent;

    private int page = 0;

    public InstanceEditorScreen(OpenInstanceEditorPayload data, InstanceListPayload backPayload) {
        super(Component.literal("Instance #" + data.instanceId()));
        this.data = data;
        this.backPayload = backPayload;
        this.flagAllowBlockEdit  = data.allowBlockEdit();
        this.flagAllowExplosions = data.allowExplosions();
        this.flagAllowPvp        = data.allowPvp();
        this.deathDropPercent    = data.deathDropPercent();
    }

    @Override
    protected void init() {
        super.init();
        buildWidgets();
    }

    private void buildWidgets() {
        clearWidgets();
        int cx   = this.width / 2;
        int navY = this.height - 46;
        int actY = this.height - 24;

        if (page == 0) {
            buildSettingsPage(cx);
        } else {
            buildContainerPage(cx, page - 1);
        }

        int totalPages = totalPages();

        Button prev = Button.builder(Component.literal("◀ Prev"), btn -> { page--; buildWidgets(); })
            .pos(cx - FIELD_HALF_W, navY).size(58, 20).build();
        prev.active = page > 0;
        addRenderableWidget(prev);

        Button next = Button.builder(Component.literal("Next ▶"), btn -> { page++; buildWidgets(); })
            .pos(cx + FIELD_HALF_W - 58, navY).size(58, 20).build();
        next.active = page < totalPages - 1;
        addRenderableWidget(next);

        addRenderableWidget(Button.builder(Component.literal("Save"), btn -> save())
            .pos(cx - 54, actY).size(52, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> cancel())
            .pos(cx + 2, actY).size(52, 20).build());
    }

    private void buildSettingsPage(int cx) {
        // Instance info line
        String statusCol = switch (data.status()) {
            case "ACTIVE"    -> "§a";
            case "BUILT"     -> "§6";
            case "COMPLETED" -> "§7";
            default          -> "§8";
        };
        String dimShort = data.dimensionId().contains(":")
            ? data.dimensionId().substring(data.dimensionId().indexOf(':') + 1)
            : data.dimensionId();

        addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_INFO_Y, FIELD_HALF_W * 2, 10,
            Component.literal(statusCol + data.status() + " §7@ "
                + data.originX() + ", " + data.originY() + ", " + data.originZ()
                + " (" + dimShort + ")"),
            this.font));

        // Flags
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

        // Drop %
        addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, P0_DROP_LBL, FIELD_HALF_W * 2, 10,
            Component.literal("§7Drop % on death §8(0 = keep all, 100 = drop all):"), this.font));
        EditBox dropBox = new EditBox(this.font, cx - FIELD_HALF_W, P0_DROP_BOX, 60, 20,
            Component.empty());
        dropBox.setMaxLength(3);
        dropBox.setFilter(s -> s.isEmpty() || s.matches("\\d{1,3}"));
        dropBox.setValue(String.valueOf(deathDropPercent));
        dropBox.setResponder(text -> {
            if (!text.isEmpty()) {
                try { this.deathDropPercent = Math.clamp(Integer.parseInt(text), 0, 100); }
                catch (NumberFormatException ignored) {}
            }
        });
        addRenderableWidget(dropBox);
    }

    private void buildContainerPage(int cx, int containerPage) {
        // Count tracked (non-ignored) containers for header
        long tracked = data.containers().stream().filter(c -> !c.ignored()).count();
        long looted  = data.containers().stream().filter(c -> !c.ignored() && c.looted()).count();

        addRenderableWidget(new StringWidget(cx - FIELD_HALF_W, PC_HEADER_Y, FIELD_HALF_W * 2, 10,
            Component.literal("§7Containers: §e" + looted + "/" + tracked + " §7looted"),
            this.font));

        int from  = containerPage * PER_PAGE;
        int total = data.containers().size();

        for (int i = 0; i < PER_PAGE; i++) {
            int idx = from + i;
            if (idx >= total) break;

            OpenInstanceEditorPayload.ContainerInfo ci = data.containers().get(idx);
            int rowY = PC_START_Y + i * ROW_H;

            // Label: index. BlockType @(x,y,z) [looted/ignored]
            String suffix = ci.ignored() ? " §8[ignored]" : (ci.looted() ? " §a[looted]" : "");
            String label = (idx + 1) + ". §e" + prettifyBlock(ci.blockType())
                + " §7@(" + ci.wx() + "," + ci.wy() + "," + ci.wz() + ")" + suffix;
            addRenderableWidget(new StringWidget(
                cx - FIELD_HALF_W, rowY + 4, FIELD_HALF_W * 2 - FIND_BTN_W - 4, 10,
                Component.literal(label), this.font));

            BlockPos pos = new BlockPos(ci.wx(), ci.wy(), ci.wz());
            boolean highlighted = pos.equals(ContainerHighlight.highlighted);
            addRenderableWidget(Button.builder(findLabel(highlighted), btn -> {
                if (pos.equals(ContainerHighlight.highlighted)) {
                    ContainerHighlight.highlighted = null;
                    btn.setMessage(findLabel(false));
                } else {
                    ContainerHighlight.highlighted = pos;
                    ClientPlayNetworking.send(new FindContainerPayload(ci.wx(), ci.wy(), ci.wz()));
                    btn.setMessage(findLabel(true));
                }
            }).pos(cx + FIELD_HALF_W - FIND_BTN_W, rowY).size(FIND_BTN_W, 20).build());
        }
    }

    private int totalPages() {
        int containerPages = (int) Math.ceil((double) data.containers().size() / PER_PAGE);
        return 1 + Math.max(0, containerPages);
    }

    private void save() {
        ClientPlayNetworking.send(new SaveInstanceEditorPayload(
            data.instanceId(),
            flagAllowBlockEdit, flagAllowExplosions, flagAllowPvp, deathDropPercent
        ));
        cancel();
    }

    private void cancel() {
        if (backPayload != null) {
            net.minecraft.client.Minecraft.getInstance().setScreen(new InstanceListScreen(backPayload));
        } else {
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int cx = this.width / 2;
        g.drawCenteredString(this.font,
            "§eInstance §f#" + data.instanceId() + " §7— §b" + data.defName(),
            cx, 10, 0xFFFFFF);
        g.drawCenteredString(this.font,
            "Page " + (page + 1) + " / " + totalPages(),
            cx, this.height - 49, 0x888888);
    }

    @Override
    public void removed() {
        ContainerHighlight.highlighted = null;
        super.removed();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static Component flagLabel(String name, boolean value) {
        return Component.literal((value ? "§a✓ " : "§c✗ ") + name);
    }

    private static Component findLabel(boolean highlighted) {
        return Component.literal(highlighted ? "§7Hide" : "§eFind");
    }

    private static String prettifyBlock(String blockType) {
        int colon = blockType.indexOf(':');
        String raw = colon >= 0 ? blockType.substring(colon + 1) : blockType;
        StringBuilder sb = new StringBuilder();
        for (String part : raw.split("_")) {
            if (!part.isEmpty())
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
        }
        return sb.toString().trim();
    }
}
