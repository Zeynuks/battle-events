package io.github.zeynuks.battleevents.structure;

import io.github.zeynuks.battleevents.Battleevents;
import io.github.zeynuks.battleevents.event.EventDefinition;
import io.github.zeynuks.battleevents.event.EventInstance;
import io.github.zeynuks.battleevents.event.EventStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public class StructurePlacer {

    public static EventInstance place(
            MinecraftServer server, ServerLevel level,
            EventDefinition def, BlockPos origin,
            Rotation rotation, Mirror mirror
    ) {
        CompoundTag nbt = Battleevents.EVENT_REGISTRY.loadStructure(def.id)
                .orElseThrow(() -> new IllegalStateException("No structure NBT for event: " + def.id));

        StructureTemplate template = new StructureTemplate();
        template.load(server.registryAccess().lookupOrThrow(Registries.BLOCK), nbt);

        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .setMirror(mirror)
                .setIgnoreEntities(false);

        template.placeInWorld(level, origin, BlockPos.ZERO, settings, level.getRandom(), Block.UPDATE_ALL);

        String instanceId = Battleevents.EVENT_REGISTRY.generateInstanceId(def.id);
        EventInstance instance = new EventInstance(
                instanceId, def.id, level.dimension(), origin, rotation, mirror);
        instance.status = EventStatus.BUILT;
        Battleevents.EVENT_REGISTRY.saveInstance(instance);

        return instance;
    }
}
