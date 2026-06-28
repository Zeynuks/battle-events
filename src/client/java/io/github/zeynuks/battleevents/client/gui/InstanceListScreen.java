package io.github.zeynuks.battleevents.client.gui;

import io.github.zeynuks.battleevents.client.BattleeventsClient;
import io.github.zeynuks.battleevents.network.ForceStartPayload;
import io.github.zeynuks.battleevents.network.InstanceListPayload;
import io.github.zeynuks.battleevents.network.RequestInstanceEditorPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class InstanceListScreen extends Screen {

    private static final int PER_PAGE    = 5;
    private static final int CARD_H      = 30;
    private static final int LIST_TOP    = 28;
    private static final int HALF_W      = 200;
    private static final int BTN_EDIT_W  = 46;
    private static final int BTN_NOW_W   = 46;

    private final List<InstanceListPayload.InstEntry> entries;
    private int page = 0;

    public InstanceListScreen(InstanceListPayload payload) {
        super(Component.literal("Battle Events — Instances"));
        this.entries = new ArrayList<>(payload.instances());
    }

    @Override
    protected void init() {
        super.init();
        buildWidgets();
    }

    private void buildWidgets() {
        clearWidgets();
        int cx = this.width / 2;
        int totalPages = Math.max(1, (int) Math.ceil((double) entries.size() / PER_PAGE));
        int from = page * PER_PAGE;
        int to   = Math.min(from + PER_PAGE, entries.size());

        if (entries.isEmpty()) {
            addRenderableWidget(new StringWidget(
                cx - HALF_W, LIST_TOP, HALF_W * 2, 10,
                Component.literal("§7No instances found."),
                this.font));
        }

        for (int i = 0; i < (to - from); i++) {
            InstanceListPayload.InstEntry e = entries.get(from + i);
            int cardY = LIST_TOP + i * CARD_H;

            // Line 1: #instId — defName [STATUS]
            String statusCol = switch (e.status()) {
                case "ACTIVE"    -> "§a";
                case "BUILT"     -> "§6";
                case "COMPLETED" -> "§7";
                default          -> "§8";
            };
            addRenderableWidget(new StringWidget(
                cx - HALF_W, cardY + 2, HALF_W + 90, 10,
                Component.literal("§e#" + e.instanceId() + " §f— §b" + e.defName()
                    + " " + statusCol + "[" + e.status() + "§r" + statusCol + "]"),
                this.font));

            // Line 2: location + loot + optional countdown
            String dimShort = e.dim().contains(":") ? e.dim().substring(e.dim().indexOf(':') + 1) : e.dim();
            String loot = e.containerCount() > 0
                ? " | " + e.lootedCount() + "/" + e.containerCount() + " looted"
                : "";
            String countdown = e.pendingTicks() >= 0
                ? " | §e⏱ " + formatCountdown(e.pendingTicks())
                : "";
            addRenderableWidget(new StringWidget(
                cx - HALF_W, cardY + 14, HALF_W + 90, 10,
                Component.literal("§7@ " + e.ox() + ", " + e.oy() + ", " + e.oz()
                    + " (" + dimShort + ")" + loot + countdown),
                this.font));

            String instId = e.instanceId();
            boolean hasPending = e.pendingTicks() >= 0;

            if (hasPending) {
                addRenderableWidget(Button.builder(Component.literal("§a▶ Now"), btn -> {
                    ClientPlayNetworking.send(new ForceStartPayload(instId));
                    onClose();
                }).pos(cx + HALF_W - BTN_EDIT_W - BTN_NOW_W - 4, cardY).size(BTN_NOW_W, 20).build());
            }
            addRenderableWidget(Button.builder(Component.literal("Edit"), btn -> {
                BattleeventsClient.pendingInstancesReturn = new InstanceListPayload(List.copyOf(entries));
                ClientPlayNetworking.send(new RequestInstanceEditorPayload(instId));
            }).pos(cx + HALF_W - BTN_EDIT_W, cardY).size(BTN_EDIT_W, 20).build());
        }

        // ── Navigation ────────────────────────────────────────────────────
        int navY = this.height - 46;
        int actY = this.height - 24;

        addRenderableWidget(new StringWidget(cx - 50, navY, 100, 10,
            Component.literal("Page " + (page + 1) + " / " + totalPages)
                .withStyle(s -> s.withColor(0x888888)), this.font));

        Button prev = Button.builder(Component.literal("◀ Prev"), btn -> { page--; buildWidgets(); })
            .pos(cx - HALF_W, navY + 12).size(58, 20).build();
        prev.active = page > 0;
        addRenderableWidget(prev);

        Button next = Button.builder(Component.literal("Next ▶"), btn -> { page++; buildWidgets(); })
            .pos(cx + HALF_W - 58, navY + 12).size(58, 20).build();
        next.active = page < totalPages - 1;
        addRenderableWidget(next);

        addRenderableWidget(Button.builder(Component.literal("Close"), btn -> onClose())
            .pos(cx - 26, actY).size(52, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFF55);

        int from = page * PER_PAGE;
        int to   = Math.min(from + PER_PAGE, entries.size());
        for (int i = 0; i < (to - from - 1); i++) {
            int lineY = LIST_TOP + (i + 1) * CARD_H - 2;
            g.fill(this.width / 2 - HALF_W, lineY, this.width / 2 + HALF_W, lineY + 1, 0x44FFFFFF);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static String formatCountdown(int ticks) {
        int totalSec = ticks / 20;
        int min = totalSec / 60;
        int sec = totalSec % 60;
        if (min > 0 && sec > 0) return min + " мин " + sec + " сек";
        if (min > 0)            return min + " мин";
        return sec + " сек";
    }
}
