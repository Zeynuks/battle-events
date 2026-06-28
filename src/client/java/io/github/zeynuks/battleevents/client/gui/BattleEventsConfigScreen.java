package io.github.zeynuks.battleevents.client.gui;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.BattleEventsConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

public class BattleEventsConfigScreen extends Screen {

    private static final int LABEL_COLOR  = 0xAAAAAA;
    private static final int FIELD_W      = 300;
    private static final int FLAG_BTN_W   = 96;
    private static final int ROW_H        = 24;

    private final Screen parent;

    // live values
    private String  defaultContainerMessage;
    private String  completionMessage;
    private float   ghostAlpha;
    private int     deathDropPercent;
    private boolean defaultAllowBlockEdit;
    private boolean defaultAllowExplosions;
    private boolean defaultAllowPvp;
    private int     pvpRuleRadius;

    public BattleEventsConfigScreen(Screen parent) {
        super(Component.literal("BattleEvents — настройки"));
        this.parent = parent;
        BattleEventsConfig c = Battleevents.CONFIG;
        this.defaultContainerMessage = orEmpty(c.defaultContainerMessage);
        this.completionMessage       = orEmpty(c.completionMessage);
        this.ghostAlpha              = c.ghostAlpha;
        this.deathDropPercent        = c.deathDropPercent;
        this.defaultAllowBlockEdit   = c.defaultAllowBlockEdit;
        this.defaultAllowExplosions  = c.defaultAllowExplosions;
        this.defaultAllowPvp         = c.defaultAllowPvp;
        this.pvpRuleRadius           = c.pvpRuleRadius;
    }

    @Override
    protected void init() {
        super.init();
        int cx = this.width / 2;
        int y  = 30;

        // defaultContainerMessage
        addLabel(cx, y, "Сообщение по умолчанию при открытии контейнера (%player%, %event%, %container%; / = команда):");
        y += 10;
        EditBox dcm = field(cx, y, defaultContainerMessage, 256,
            t -> this.defaultContainerMessage = t);
        addRenderableWidget(dcm);
        y += ROW_H;

        // completionMessage
        addLabel(cx, y, "Сообщение о завершении события (%event%; / = команда):");
        y += 10;
        EditBox cm = field(cx, y, completionMessage, 256,
            t -> this.completionMessage = t);
        addRenderableWidget(cm);
        y += ROW_H;

        // ghostAlpha
        addLabel(cx, y, "Прозрачность превью (0.0 – 1.0):");
        y += 10;
        EditBox alphaBox = new EditBox(this.font, cx - FIELD_W / 2, y, 80, 20, Component.empty());
        alphaBox.setMaxLength(5);
        alphaBox.setFilter(s -> s.isEmpty() || s.matches("0?(\\.[0-9]{0,2})?|1(\\.0{0,2})?"));
        alphaBox.setValue(String.format("%.2f", ghostAlpha));
        alphaBox.setResponder(t -> {
            try { this.ghostAlpha = Math.clamp(Float.parseFloat(t), 0f, 1f); }
            catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(alphaBox);
        y += ROW_H;

        // deathDropPercent
        addLabel(cx, y, "Дроп % при смерти (глобальный; 0 = хранить всё, 100 = дропать всё):");
        y += 10;
        EditBox ddp = new EditBox(this.font, cx - FIELD_W / 2, y, 60, 20, Component.empty());
        ddp.setMaxLength(3);
        ddp.setFilter(s -> s.isEmpty() || s.matches("\\d{1,3}"));
        ddp.setValue(String.valueOf(deathDropPercent));
        ddp.setResponder(t -> {
            try { this.deathDropPercent = Math.clamp(Integer.parseInt(t), 0, 100); }
            catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(ddp);
        y += ROW_H;

        // pvpRuleRadius
        addLabel(cx, y, "Радиус PvP за пределами региона (блоки):");
        y += 10;
        EditBox pvpR = new EditBox(this.font, cx - FIELD_W / 2, y, 60, 20, Component.empty());
        pvpR.setMaxLength(4);
        pvpR.setFilter(s -> s.isEmpty() || s.matches("\\d{1,4}"));
        pvpR.setValue(String.valueOf(pvpRuleRadius));
        pvpR.setResponder(t -> {
            try { this.pvpRuleRadius = Math.max(0, Integer.parseInt(t)); }
            catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(pvpR);
        y += ROW_H + 4;

        // Flags row
        addLabel(cx, y, "Флаги по умолчанию:");
        y += 10;
        int fx = cx - FIELD_W / 2;
        addRenderableWidget(Button.builder(flagLabel("Ломать блоки", defaultAllowBlockEdit), b -> {
            defaultAllowBlockEdit = !defaultAllowBlockEdit;
            b.setMessage(flagLabel("Ломать блоки", defaultAllowBlockEdit));
        }).pos(fx, y).size(FLAG_BTN_W, 20).build());
        addRenderableWidget(Button.builder(flagLabel("Взрывы", defaultAllowExplosions), b -> {
            defaultAllowExplosions = !defaultAllowExplosions;
            b.setMessage(flagLabel("Взрывы", defaultAllowExplosions));
        }).pos(fx + FLAG_BTN_W + 4, y).size(FLAG_BTN_W, 20).build());
        addRenderableWidget(Button.builder(flagLabel("PvP", defaultAllowPvp), b -> {
            defaultAllowPvp = !defaultAllowPvp;
            b.setMessage(flagLabel("PvP", defaultAllowPvp));
        }).pos(fx + (FLAG_BTN_W + 4) * 2, y).size(FLAG_BTN_W, 20).build());
        y += ROW_H + 8;

        // Save / Cancel
        int btnY = this.height - 28;
        addRenderableWidget(Button.builder(Component.literal("Сохранить"), btn -> save())
            .pos(cx - 106, btnY).size(100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Отмена"), btn -> onClose())
            .pos(cx + 6, btnY).size(100, 20).build());
    }

    private void save() {
        BattleEventsConfig c = Battleevents.CONFIG;
        c.defaultContainerMessage = defaultContainerMessage;
        c.completionMessage       = completionMessage;
        c.ghostAlpha              = ghostAlpha;
        c.deathDropPercent        = deathDropPercent;
        c.defaultAllowBlockEdit   = defaultAllowBlockEdit;
        c.defaultAllowExplosions  = defaultAllowExplosions;
        c.defaultAllowPvp         = defaultAllowPvp;
        c.pvpRuleRadius           = pvpRuleRadius;

        Path configDir = FabricLoader.getInstance().getConfigDir().resolve("battleevents");
        c.save(configDir);
        onClose();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(this.font, "BattleEvents — настройки", this.width / 2, 10, 0xFFFFFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private void addLabel(int cx, int y, String text) {
        addRenderableWidget(new StringWidget(
            cx - FIELD_W / 2, y, FIELD_W, 9,
            Component.literal("§7" + text), this.font));
    }

    private EditBox field(int cx, int y, String value, int maxLen, java.util.function.Consumer<String> responder) {
        EditBox box = new EditBox(this.font, cx - FIELD_W / 2, y, FIELD_W, 20, Component.empty());
        box.setMaxLength(maxLen);
        box.setValue(value);
        box.setResponder(responder);
        return box;
    }

    private static Component flagLabel(String name, boolean value) {
        return Component.literal((value ? "§a✓ " : "§c✗ ") + name);
    }

    private static String orEmpty(String s) { return s == null ? "" : s; }
}
