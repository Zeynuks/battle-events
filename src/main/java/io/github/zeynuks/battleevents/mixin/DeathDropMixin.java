package io.github.zeynuks.battleevents.mixin;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import io.github.zeynuks.battleevents.runtime.DeathRestoreData;
import io.github.zeynuks.battleevents.runtime.RegionRuleEnforcer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.*;

/**
 * Intercepts player death inside ACTIVE event regions to apply custom deathDropPercent.
 * Uses HEAD+RETURN injection on ServerPlayer.die():
 *   HEAD  — save + clear inventory (vanilla drops nothing since inventory is empty)
 *   RETURN — apply percent algorithm: drop the calculated fraction, store the rest in
 *            PENDING_RESTORE for Battleevents.COPY_FROM to hand back on respawn.
 */
@Mixin(ServerPlayer.class)
public abstract class DeathDropMixin {

    @Unique private List<ItemStack> battleevents$saved = null;

    @Inject(method = "die", at = @At("HEAD"))
    private void battleevents$captureInventory(DamageSource src, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;

        EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(
            self.level().dimension(), self.blockPosition()).orElse(null);
        if (inst == null) return;

        EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
        if (def == null) return;

        int pct = inst.effectiveDeathDropPercent(def);
        if (pct == 100) return; // let vanilla handle it

        Inventory inv = self.getInventory();
        List<ItemStack> saved = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) saved.add(s.copy());
        }
        inv.clearContent();
        battleevents$saved = saved;
    }

    @Inject(method = "die", at = @At("RETURN"))
    private void battleevents$applyDropPercent(DamageSource src, CallbackInfo ci) {
        if (battleevents$saved == null) return;

        ServerPlayer self   = (ServerPlayer) (Object) this;
        List<ItemStack> all = battleevents$saved;
        battleevents$saved  = null;

        EventInstance inst = RegionRuleEnforcer.findActiveRegionAt(
            self.level().dimension(), self.blockPosition()).orElse(null);
        int pct = 0;
        if (inst != null) {
            EventDefinition def = Battleevents.EVENT_REGISTRY.getDefinition(inst.defId).orElse(null);
            if (def != null) pct = inst.effectiveDeathDropPercent(def);
        }

        // Expand all stacks to unit tokens, shuffle, compute drop/keep split
        record Token(int stackIdx, int unit) {}
        List<Token> tokens = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            for (int u = 0; u < all.get(i).getCount(); u++) tokens.add(new Token(i, u));
        }
        Collections.shuffle(tokens, new Random());

        int dropCount = (int) Math.ceil(tokens.size() * pct / 100.0);
        int[] dropCounts = new int[all.size()];
        for (int i = 0; i < dropCount; i++) dropCounts[tokens.get(i).stackIdx()]++;

        List<ItemStack> toKeep = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            ItemStack s  = all.get(i);
            int dc = dropCounts[i];
            int kc = s.getCount() - dc;
            if (dc > 0) self.drop(s.copyWithCount(dc), true, false);
            if (kc > 0) toKeep.add(s.copyWithCount(kc));
        }

        if (!toKeep.isEmpty()) {
            DeathRestoreData.PENDING_RESTORE.put(self.getUUID(), toKeep);
        }
    }
}
