package io.github.zeynuks.battleevents.runtime;

import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DeathRestoreData {

    private DeathRestoreData() {}

    /** Items to restore to the new player entity on COPY_FROM. Key = UUID of the dying player. */
    public static final Map<UUID, List<ItemStack>> PENDING_RESTORE = new ConcurrentHashMap<>();
}
