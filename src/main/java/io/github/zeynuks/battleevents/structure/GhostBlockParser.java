package io.github.zeynuks.battleevents.structure;

import io.github.zeynuks.battleevents.network.StartPreviewPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads structure NBT directly (StructureTemplate.palettes is private) to produce
 * a flat ghost-block list for StartPreviewPayload.
 * States are transmitted as runtime numeric IDs — identical on both sides for vanilla.
 */
public final class GhostBlockParser {

    private GhostBlockParser() {}

    public static List<StartPreviewPayload.BlockEntry> fromStructureNbt(CompoundTag nbt) {
        if (!nbt.contains("palette") || !nbt.contains("blocks")) return List.of();

        ListTag palette = nbt.getListOrEmpty("palette");
        List<BlockState> paletteStates = new ArrayList<>(palette.size());
        for (int i = 0; i < palette.size(); i++) {
            paletteStates.add(parseState(palette.getCompoundOrEmpty(i)));
        }

        ListTag blockList = nbt.getListOrEmpty("blocks");
        List<StartPreviewPayload.BlockEntry> result = new ArrayList<>(blockList.size());
        for (int i = 0; i < blockList.size(); i++) {
            CompoundTag b = blockList.getCompoundOrEmpty(i);
            ListTag pos = b.getListOrEmpty("pos");
            int rx = pos.getInt(0).orElse(0);
            int ry = pos.getInt(1).orElse(0);
            int rz = pos.getInt(2).orElse(0);
            int stateIdx = b.getIntOr("state", 0);
            BlockState state = paletteStates.get(stateIdx);
            if (!state.isAir()) {
                result.add(new StartPreviewPayload.BlockEntry(rx, ry, rz, Block.getId(state)));
            }
        }
        return result;
    }

    private static BlockState parseState(CompoundTag entry) {
        String name = entry.getStringOr("Name", "minecraft:air");
        Identifier loc = Identifier.tryParse(name);
        if (loc == null) return Blocks.AIR.defaultBlockState();

        Block block = BuiltInRegistries.BLOCK.getOptional(loc).orElse(Blocks.AIR);
        BlockState state = block.defaultBlockState();

        if (entry.contains("Properties")) {
            CompoundTag props = entry.getCompoundOrEmpty("Properties");
            StateDefinition<Block, BlockState> def = block.getStateDefinition();
            for (String key : props.keySet()) {
                Property<?> property = def.getProperty(key);
                if (property != null) {
                    state = applyProperty(state, property, props.getStringOr(key, ""));
                }
            }
        }
        return state;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState applyProperty(
            BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }
}
