package io.github.zeynuks.battleevents.runtime;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.BattleEventsConfig;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import io.github.zeynuks.battleevents.event.EventStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;

import java.util.Optional;

/**
 * Single lookup point for "is this position inside an active event region?".
 * All guards and callbacks query this — never access EventRegistry directly.
 */
public final class RegionRuleEnforcer {

    private RegionRuleEnforcer() {}

    /**
     * Like {@link #findActiveRegionAt} but also matches positions within {@code radius} blocks
     * outside the region bounding box. Used for PvP rule enforcement.
     */
    public static Optional<EventInstance> findActiveRegionNear(ResourceKey<Level> dim, BlockPos pos, int radius) {
        if (radius <= 0) return findActiveRegionAt(dim, pos);
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        for (EventInstance inst : Battleevents.EVENT_REGISTRY.getAllInstances()) {
            if (inst.status != EventStatus.ACTIVE) continue;
            if (!inst.dimension.equals(dim)) continue;
            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            if (def == null) continue;
            if (bounds(inst, def).inflate(radius).contains(x, y, z)) return Optional.of(inst);
        }
        return Optional.empty();
    }

    /** Returns the EventInstance of the ACTIVE region containing the given block position, if any. */
    public static Optional<EventInstance> findActiveRegionAt(ResourceKey<Level> dim, BlockPos pos) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        for (EventInstance inst : Battleevents.EVENT_REGISTRY.getAllInstances()) {
            if (inst.status != EventStatus.ACTIVE) continue;
            if (!inst.dimension.equals(dim)) continue;
            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            if (def == null) continue;
            if (bounds(inst, def).contains(x, y, z)) return Optional.of(inst);
        }
        return Optional.empty();
    }

    /**
     * Returns the EventInstance whose BUILT region the given position enters,
     * or empty if the position is not inside any BUILT region.
     */
    public static Optional<EventInstance> findBuiltRegionAt(ResourceKey<Level> dim, double x, double y, double z) {
        for (EventInstance inst : Battleevents.EVENT_REGISTRY.getAllInstances()) {
            if (inst.status != EventStatus.BUILT) continue;
            if (!inst.dimension.equals(dim)) continue;
            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            if (def == null) continue;
            if (bounds(inst, def).inflate(1.0).contains(x, y, z)) return Optional.of(inst);
        }
        return Optional.empty();
    }

    public static boolean isInsideBuiltRegion(ResourceKey<Level> dim, double x, double y, double z) {
        return findBuiltRegionAt(dim, x, y, z).isPresent();
    }

    public static boolean isInsideBuiltRegion(ResourceKey<Level> dim, BlockPos pos) {
        return isInsideBuiltRegion(dim, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    /** Computes the structure's world-space AABB accounting for rotation (not mirror — extents are unchanged by mirror). */
    public static AABB bounds(EventInstance inst, EventDefinition def) {
        int sx = def.size.getX(), sy = def.size.getY(), sz = def.size.getZ();
        boolean rotated90 = inst.rotation == Rotation.CLOCKWISE_90
                || inst.rotation == Rotation.COUNTERCLOCKWISE_90;
        int wx = rotated90 ? sz : sx;
        int wz = rotated90 ? sx : sz;
        return new AABB(
                inst.origin.getX(), inst.origin.getY(), inst.origin.getZ(),
                inst.origin.getX() + wx, inst.origin.getY() + sy, inst.origin.getZ() + wz
        );
    }
}
