package io.github.zeynuks.battleevents.event;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import java.util.HashSet;
import java.util.Set;

public class EventInstance {
    public final String instanceId;
    public final String defId;
    public final ResourceKey<Level> dimension;
    public BlockPos origin;
    public Rotation rotation;
    public Mirror mirror;
    public final Set<BlockPos> lootedContainers = new HashSet<>();
    public EventStatus status = EventStatus.DRAFT;

    // Per-instance flag overrides; null means inherit from EventDefinition
    public Boolean allowBlockEdit;
    public Boolean allowExplosions;
    public Boolean allowPvp;
    public Integer deathDropPercent;

    public EventInstance(String instanceId, String defId, ResourceKey<Level> dimension,
                         BlockPos origin, Rotation rotation, Mirror mirror) {
        this.instanceId = instanceId;
        this.defId = defId;
        this.dimension = dimension;
        this.origin = origin;
        this.rotation = rotation;
        this.mirror = mirror;
    }

    public boolean effectiveAllowBlockEdit(EventDefinition def) {
        return allowBlockEdit != null ? allowBlockEdit : def.allowBlockEdit;
    }

    public boolean effectiveAllowExplosions(EventDefinition def) {
        return allowExplosions != null ? allowExplosions : def.allowExplosions;
    }

    public boolean effectiveAllowPvp(EventDefinition def) {
        return allowPvp != null ? allowPvp : def.allowPvp;
    }

    public int effectiveDeathDropPercent(EventDefinition def) {
        return deathDropPercent != null ? deathDropPercent : def.deathDropPercent;
    }
}
