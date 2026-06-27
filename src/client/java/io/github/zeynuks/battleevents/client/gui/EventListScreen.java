package io.github.zeynuks.battleevents.client.gui;

import io.github.zeynuks.battleevents.client.BattleeventsClient;
import io.github.zeynuks.battleevents.network.DeleteEventPayload;
import io.github.zeynuks.battleevents.network.EventListPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class EventListScreen extends Screen {

    private static final int PER_PAGE  = 5;
    private static final int CARD_H    = 28;   // px per definition card
    private static final int LIST_TOP  = 28;   // y where cards start
    private static final int HALF_W    = 200;  // half the list width

    // Button widths
    private static final int BTN_EDIT_W   = 46;
    private static final int BTN_DELETE_W = 54;

    private final List<EventListPayload.DefEntry> entries; // mutable for optimistic removal
    private int page = 0;

    // Deletion confirmation state (null = normal list mode)
    private String pendingDeleteId   = null;
    private String pendingDeleteName = null;

    public EventListScreen(EventListPayload payload) {
        super(Component.literal("Battle Events"));
        this.entries = new ArrayList<>(payload.defs()); // mutable copy
    }

    @Override
    protected void init() {
        super.init();
        buildWidgets();
    }

    // ── Widget construction ───────────────────────────────────────────────

    private void buildWidgets() {
        clearWidgets();
        if (pendingDeleteId != null) {
            buildConfirmation();
        } else {
            buildList();
        }
    }

    private void buildList() {
        int cx    = this.width / 2;
        int totalPages = Math.max(1, (int) Math.ceil((double) entries.size() / PER_PAGE));
        int from  = page * PER_PAGE;
        int to    = Math.min(from + PER_PAGE, entries.size());

        if (entries.isEmpty()) {
            addRenderableWidget(new StringWidget(
                cx - HALF_W, LIST_TOP, HALF_W * 2, 10,
                Component.literal("§7No events defined. Use §e/bt create §7to add one."),
                this.font));
        }

        for (int i = 0; i < (to - from); i++) {
            EventListPayload.DefEntry def = entries.get(from + i);
            int cardY = LIST_TOP + i * CARD_H;

            // Line 1: #id — Name
            addRenderableWidget(new StringWidget(
                cx - HALF_W, cardY + 2, HALF_W + 90, 10,
                Component.literal("§e#" + def.id() + " §f— §b" + def.name()),
                this.font));

            // Line 2: containers + instance status summary
            addRenderableWidget(new StringWidget(
                cx - HALF_W, cardY + 14, HALF_W + 90, 10,
                Component.literal(instanceSummary(def)),
                this.font));

            // [Edit] button — sends command which triggers OpenEditorPayload from server
            String defId = def.id();
            addRenderableWidget(Button.builder(Component.literal("Edit"), btn -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null) return;
                // Store current list so EventEditorScreen can return here on Cancel
                BattleeventsClient.pendingListReturn = new EventListPayload(List.copyOf(entries));
                mc.player.connection.sendCommand("bt edit " + defId);
            }).pos(cx + HALF_W - BTN_EDIT_W - BTN_DELETE_W - 2, cardY).size(BTN_EDIT_W, 20).build());

            // [Delete] button — enters confirmation mode
            String defName = def.name();
            addRenderableWidget(Button.builder(Component.literal("§cDelete"), btn -> {
                pendingDeleteId   = defId;
                pendingDeleteName = defName;
                buildWidgets();
            }).pos(cx + HALF_W - BTN_DELETE_W, cardY).size(BTN_DELETE_W, 20).build());
        }

        // ── Navigation ────────────────────────────────────────────────────
        int navY  = this.height - 46;
        int actY  = this.height - 24;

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

    private void buildConfirmation() {
        int cx = this.width / 2;
        int cy = this.height / 2;

        int instCount = entries.stream()
            .filter(e -> e.id().equals(pendingDeleteId))
            .mapToInt(e -> e.instances().size())
            .sum();

        addRenderableWidget(new StringWidget(
            cx - HALF_W, cy - 32, HALF_W * 2, 10,
            Component.literal("§cDelete event §e#" + pendingDeleteId + " — " + pendingDeleteName + "§c?"),
            this.font));

        String warn = instCount > 0
            ? "§7Removes §e" + instCount + " §7instance(s) and the structure file."
            : "§7The structure file will also be deleted.";
        addRenderableWidget(new StringWidget(cx - HALF_W, cy - 18, HALF_W * 2, 10,
            Component.literal(warn), this.font));

        addRenderableWidget(Button.builder(Component.literal("§cConfirm Delete"), btn -> confirmDelete())
            .pos(cx - 110, cy + 4).size(104, 20).build());

        addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> {
            pendingDeleteId   = null;
            pendingDeleteName = null;
            buildWidgets();
        }).pos(cx + 6, cy + 4).size(104, 20).build());
    }

    private void confirmDelete() {
        String id = pendingDeleteId;
        pendingDeleteId   = null;
        pendingDeleteName = null;
        // Optimistic remove from local list; server will also delete + broadcast nothing back
        entries.removeIf(e -> e.id().equals(id));
        int maxPage = Math.max(0, (entries.size() - 1) / PER_PAGE);
        if (page > maxPage) page = maxPage;
        ClientPlayNetworking.send(new DeleteEventPayload(id));
        buildWidgets();
    }

    // ── Rendering ─────────────────────────────────────────────────────────

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFF55);

        if (pendingDeleteId != null) {
            // Darken confirmation area
            int cx = this.width / 2;
            int cy = this.height / 2;
            g.fill(cx - HALF_W - 6, cy - 42, cx + HALF_W + 6, cy + 30, 0xCC000000);
        } else {
            // Draw subtle separators between cards
            int from = page * PER_PAGE;
            int to   = Math.min(from + PER_PAGE, entries.size());
            for (int i = 0; i < (to - from - 1); i++) {
                int lineY = LIST_TOP + (i + 1) * CARD_H - 2;
                g.fill(this.width / 2 - HALF_W, lineY, this.width / 2 + HALF_W, lineY + 1, 0x44FFFFFF);
            }
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ── Helpers ───────────────────────────────────────────────────────────

    private static String instanceSummary(EventListPayload.DefEntry def) {
        String base = "§7" + def.containerCount() + " containers";
        if (def.instances().isEmpty()) return base + " • no instances";

        Map<String, Long> counts = def.instances().stream()
            .collect(Collectors.groupingBy(EventListPayload.InstEntry::status, Collectors.counting()));

        StringBuilder sb = new StringBuilder(base).append(" •");
        long active    = counts.getOrDefault("ACTIVE",    0L);
        long built     = counts.getOrDefault("BUILT",     0L);
        long completed = counts.getOrDefault("COMPLETED", 0L);

        if (active    > 0) sb.append(" §a").append(active).append(" ACTIVE");
        if (built     > 0) sb.append(" §6").append(built).append(" BUILT");
        if (completed > 0) sb.append(" §7").append(completed).append(" done");

        return sb.toString();
    }
}
