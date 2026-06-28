package io.github.zeynuks.battleevents.event;

import net.minecraft.core.BlockPos;

public class ContainerEntry {
    public final BlockPos relPos;
    public final String blockType;
    public String customMessage;
    public boolean ignored;

    public ContainerEntry(BlockPos relPos, String blockType, String customMessage) {
        this.relPos = relPos;
        this.blockType = blockType;
        this.customMessage = customMessage;
        this.ignored = false;
    }
}
