package io.github.zeynuks.battleevents.client.preview;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Client-side state for the active ghost preview. Singleton — only one preview at a time per client. */
public final class PreviewSession {

    @Nullable
    public static PreviewSession CURRENT = null;

    public final String defId;
    public final BlockPos origin;
    public final List<GhostBlock> blocks;

    public record GhostBlock(BlockPos relPos, BlockState state) {
        /** Absolute world position given the placement origin. */
        public BlockPos worldPos(BlockPos origin) { return origin.offset(relPos); }
    }

    public PreviewSession(String defId, BlockPos origin, List<GhostBlock> blocks) {
        this.defId   = defId;
        this.origin  = origin;
        this.blocks  = blocks;
    }

    public boolean isEmpty() { return blocks.isEmpty(); }
}
