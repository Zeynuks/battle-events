package io.github.zeynuks.battleevents.structure;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.ContainerEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.List;

public class StructureCapture {

    public record CaptureResult(BlockPos minPos, Vec3i size, List<ContainerEntry> containers, CompoundTag structureNbt) {}

    public static CaptureResult capture(MinecraftServer server, ServerLevel level, BlockPos pos1, BlockPos pos2) {
        BlockPos minPos = new BlockPos(
            Math.min(pos1.getX(), pos2.getX()),
            Math.min(pos1.getY(), pos2.getY()),
            Math.min(pos1.getZ(), pos2.getZ())
        );
        BlockPos maxPos = new BlockPos(
            Math.max(pos1.getX(), pos2.getX()),
            Math.max(pos1.getY(), pos2.getY()),
            Math.max(pos1.getZ(), pos2.getZ())
        );
        Vec3i size = new Vec3i(
            maxPos.getX() - minPos.getX() + 1,
            maxPos.getY() - minPos.getY() + 1,
            maxPos.getZ() - minPos.getZ() + 1
        );

        List<ContainerEntry> containers = scanContainers(level, minPos, maxPos);

        StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(level, minPos, size, false, List.of());
        CompoundTag nbt = template.save(new CompoundTag());

        return new CaptureResult(minPos, size, containers, nbt);
    }

    public static List<ContainerEntry> scanContainers(ServerLevel level, BlockPos min, BlockPos max) {
        List<ContainerEntry> result = new ArrayList<>();

        // Explicit triple loop to avoid any potential MutableBlockPos reuse from betweenClosed.
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int y = min.getY(); y <= max.getY(); y++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    BlockEntity be = level.getBlockEntity(pos);
                    if (be == null) continue;

                    Battleevents.LOGGER.info("[BattleEvents] scan pos={} be={}", pos,
                            be.getClass().getSimpleName());

                    if (!(be instanceof Container container)) continue;

                    // Skip the RIGHT half of double chests — the LEFT half represents both
                    if (state.getBlock() instanceof ChestBlock
                            && state.getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
                        continue;
                    }

                    // Skip completely empty containers — no items means not an event container
                    boolean hasItems = false;
                    for (int slot = 0; slot < container.getContainerSize(); slot++) {
                        if (!container.getItem(slot).isEmpty()) { hasItems = true; break; }
                    }
                    if (!hasItems) continue;

                    Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                    String blockType = blockId != null ? blockId.toString() : "unknown";
                    BlockPos relPos = new BlockPos(x - min.getX(), y - min.getY(), z - min.getZ());
                    result.add(new ContainerEntry(relPos, blockType, null));
                }
            }
        }

        Battleevents.LOGGER.info("[BattleEvents] scanContainers found {} containers in [{},{},{}]-[{},{},{}]",
                result.size(), min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ());
        return result;
    }
}
