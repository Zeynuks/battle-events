package io.github.zeynuks.battleevents;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class BattleEventsConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /**
     * Fallback message when a container is opened and no per-container or per-event message is set.
     * Placeholders: %player%, %event%, %container%.
     * If the value starts with '/', it is executed as a server command — this allows raw JSON
     * tellraw/title messages, e.g.:
     *   /tellraw @a ["",{"text":"%player%","bold":true}," opened %container% in %event%!"]
     *   /title %player% title {"text":"Chest opened!","color":"gold"}
     * Leave empty to use the built-in translatable message.
     */
    public String defaultContainerMessage = "";

    /**
     * Broadcast message when all containers in an event are looted.
     * Placeholder: %event%.
     * Supports the same '/' command syntax as defaultContainerMessage.
     * Leave empty to use the built-in translatable message.
     */
    public String completionMessage = "";

    /**
     * Ghost-preview block transparency (0.0 = invisible, 1.0 = fully opaque).
     */
    public float ghostAlpha = 0.45f;

    /**
     * Global default for deathDropPercent (0–100).
     * Overridden per-event or per-instance.
     */
    public int deathDropPercent = 100;

    /**
     * Global defaults for event flags. Overridden per-event or per-instance.
     */
    public boolean defaultAllowBlockEdit = false;
    public boolean defaultAllowExplosions = false;
    public boolean defaultAllowPvp = true;

    /**
     * Extra radius (in blocks) beyond the event bounding box within which PvP rules still apply.
     * 0 = only inside the region. Useful to prevent hit-and-run attacks from just outside the border.
     */
    public int pvpRuleRadius = 0;

    // ---- persistence --------------------------------------------------------

    public static BattleEventsConfig load(Path configDir) {
        Path file = configDir.resolve("config.json");
        if (Files.exists(file)) {
            try {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                BattleEventsConfig cfg = GSON.fromJson(json, BattleEventsConfig.class);
                if (cfg != null) {
                    cfg.save(configDir); // write back to add any new fields
                    return cfg;
                }
            } catch (IOException | JsonSyntaxException e) {
                Battleevents.LOGGER.error("[BattleEvents] Failed to read config.json, using defaults.", e);
            }
        }
        BattleEventsConfig cfg = new BattleEventsConfig();
        cfg.save(configDir);
        return cfg;
    }

    public void save(Path configDir) {
        Path file = configDir.resolve("config.json");
        try {
            Files.createDirectories(configDir);
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Battleevents.LOGGER.error("[BattleEvents] Failed to write config.json.", e);
        }
    }
}
