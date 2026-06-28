package io.github.zeynuks.battleevents.event;

import net.minecraft.core.Vec3i;

import java.util.List;

public class EventDefinition {
    public final String id;
    public String name;
    public Vec3i size;
    public String defaultMessage;
    public List<ContainerEntry> containers;

    public String startMessage;
    public String countdownMessage;
    public String completionMessage;

    // Flags — defaults intentionally conservative
    public boolean allowBlockEdit = false;
    public boolean allowExplosions = false;
    public boolean allowPvp = true;
    public int deathDropPercent = 100;

    public EventDefinition(String id, String name, Vec3i size, List<ContainerEntry> containers) {
        this.id = id;
        this.name = name;
        this.size = size;
        this.containers = containers;
    }
}
