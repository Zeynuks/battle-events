package io.github.zeynuks.battleevents.client.selection;

import net.minecraft.core.BlockPos;

/** Client-side state for the live selection preview. */
public final class SelectionSession {
    private SelectionSession() {}

    /** Pos1 of the in-progress selection; null when no selection is active. */
    public static volatile BlockPos pos1 = null;

    /** How many blocks to project into the air when cursor is not pointing at a block. */
    public static volatile int airDepth = 10;
}
