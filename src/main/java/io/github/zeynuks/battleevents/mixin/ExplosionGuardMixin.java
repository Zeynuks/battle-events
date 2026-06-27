package io.github.zeynuks.battleevents.mixin;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import io.github.zeynuks.battleevents.runtime.RegionRuleEnforcer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Removes blocks in ACTIVE event regions from the explosion's block-destruction list. */
@Mixin(ServerExplosion.class)
public class ExplosionGuardMixin {

    @Shadow
    private ServerLevel level;

    @Inject(method = "interactWithBlocks", at = @At("HEAD"))
    private void battleevents$filterProtectedBlocks(List<BlockPos> positions, CallbackInfo ci) {
        positions.removeIf(pos -> {
            EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(level.dimension(), pos).orElse(null);
            if (inst == null) return false;
            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            return def != null && !inst.effectiveAllowExplosions(def);
        });
    }
}
