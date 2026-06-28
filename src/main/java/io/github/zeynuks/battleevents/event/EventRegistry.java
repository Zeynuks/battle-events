package io.github.zeynuks.battleevents.event;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class EventRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("battleevents");

    private final Path eventsDir;
    private final Path instancesDir;
    private final Path structuresDir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

    private final Map<String, EventDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, EventInstance> instances = new LinkedHashMap<>();

    private record PosDto(int x, int y, int z) {
        static PosDto of(BlockPos p) { return new PosDto(p.getX(), p.getY(), p.getZ()); }
        static PosDto of(Vec3i v)    { return new PosDto(v.getX(), v.getY(), v.getZ()); }
        BlockPos toBlockPos() { return new BlockPos(x, y, z); }
        Vec3i    toVec3i()    { return new Vec3i(x, y, z); }
    }

    private record ContainerEntryDto(PosDto relPos, String blockType, String customMessage, boolean ignored) {
        static ContainerEntryDto of(ContainerEntry e) {
            return new ContainerEntryDto(PosDto.of(e.relPos), e.blockType, e.customMessage, e.ignored);
        }
        ContainerEntry toEntry() {
            ContainerEntry entry = new ContainerEntry(relPos.toBlockPos(), blockType, customMessage);
            entry.ignored = ignored;
            return entry;
        }
    }

    private record EventDefinitionDto(
            String id, String name, PosDto size, String startMessage, String defaultMessage,
            String completionMessage, List<ContainerEntryDto> containers,
            boolean allowBlockEdit, boolean allowExplosions, boolean allowPvp, int deathDropPercent
    ) {
        static EventDefinitionDto of(EventDefinition d) {
            return new EventDefinitionDto(
                    d.id, d.name, PosDto.of(d.size), d.startMessage, d.defaultMessage,
                    d.completionMessage,
                    d.containers.stream().map(ContainerEntryDto::of).toList(),
                    d.allowBlockEdit, d.allowExplosions, d.allowPvp, d.deathDropPercent
            );
        }

        EventDefinition toDefinition() {
            EventDefinition def = new EventDefinition(
                    id, name, size.toVec3i(),
                    containers.stream().map(ContainerEntryDto::toEntry).collect(Collectors.toList())
            );
            def.startMessage = startMessage;
            def.defaultMessage = defaultMessage;
            def.completionMessage = completionMessage;
            def.allowBlockEdit = allowBlockEdit;
            def.allowExplosions = allowExplosions;
            def.allowPvp = allowPvp;
            def.deathDropPercent = deathDropPercent;
            return def;
        }
    }

    private record EventInstanceDto(
            String instanceId, String defId, String dimension, PosDto origin,
            String rotation, String mirror, List<PosDto> lootedContainers, String status,
            Boolean allowBlockEdit, Boolean allowExplosions, Boolean allowPvp, Integer deathDropPercent
    ) {
        static EventInstanceDto of(EventInstance inst) {
            return new EventInstanceDto(
                    inst.instanceId, inst.defId,
                    inst.dimension.identifier().toString(),
                    PosDto.of(inst.origin),
                    inst.rotation.name(), inst.mirror.name(),
                    inst.lootedContainers.stream().map(PosDto::of).toList(),
                    inst.status.name(),
                    inst.allowBlockEdit, inst.allowExplosions, inst.allowPvp, inst.deathDropPercent
            );
        }

        EventInstance toInstance() {
            ResourceKey<Level> dim = ResourceKey.create(
                    Registries.DIMENSION, Identifier.parse(dimension)
            );
            EventInstance inst = new EventInstance(
                    instanceId, defId, dim,
                    origin.toBlockPos(),
                    Rotation.valueOf(rotation),
                    Mirror.valueOf(mirror)
            );
            inst.status = EventStatus.valueOf(status);
            lootedContainers.stream().map(PosDto::toBlockPos).forEach(inst.lootedContainers::add);
            inst.allowBlockEdit = allowBlockEdit;
            inst.allowExplosions = allowExplosions;
            inst.allowPvp = allowPvp;
            inst.deathDropPercent = deathDropPercent;
            return inst;
        }
    }

    public EventRegistry(Path configDir) {
        this.eventsDir    = configDir.resolve("events");
        this.instancesDir = configDir.resolve("instances");
        this.structuresDir = configDir.resolve("structures");
    }

    public void load() {
        ensureDir(eventsDir);
        ensureDir(instancesDir);
        ensureDir(structuresDir);
        loadDefinitions();
        loadInstances();
        LOGGER.info("[BattleEvents] Loaded {} definitions, {} instances",
                definitions.size(), instances.size());
    }

    private void ensureDir(Path dir) {
        try { Files.createDirectories(dir); }
        catch (IOException e) { LOGGER.error("Failed to create directory {}", dir, e); }
    }

    private void loadDefinitions() {
        try (Stream<Path> files = Files.list(eventsDir)) {
            files.filter(p -> p.toString().endsWith(".json")).forEach(path -> {
                try {
                    EventDefinitionDto dto = gson.fromJson(
                            Files.readString(path, StandardCharsets.UTF_8), EventDefinitionDto.class);
                    definitions.put(dto.id(), dto.toDefinition());
                } catch (Exception e) {
                    LOGGER.error("Failed to load definition from {}", path, e);
                }
            });
        } catch (IOException e) {
            LOGGER.error("Failed to list event definitions", e);
        }
    }

    private void loadInstances() {
        try (Stream<Path> files = Files.list(instancesDir)) {
            files.filter(p -> p.toString().endsWith(".json")).forEach(path -> {
                try {
                    EventInstanceDto dto = gson.fromJson(
                            Files.readString(path, StandardCharsets.UTF_8), EventInstanceDto.class);
                    instances.put(dto.instanceId(), dto.toInstance());
                } catch (Exception e) {
                    LOGGER.error("Failed to load instance from {}", path, e);
                }
            });
        } catch (IOException e) {
            LOGGER.error("Failed to list event instances", e);
        }
    }

    public void saveDefinition(EventDefinition def) {
        definitions.put(def.id, def);
        Path path = eventsDir.resolve(def.id + ".json");
        try {
            Files.writeString(path, gson.toJson(EventDefinitionDto.of(def)), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save definition {}", def.id, e);
        }
    }

    public Optional<EventDefinition> getDefinition(String id) {
        return Optional.ofNullable(definitions.get(id));
    }

    public Collection<EventDefinition> getAllDefinitions() {
        return Collections.unmodifiableCollection(definitions.values());
    }

    public void deleteDefinition(String id) {
        definitions.remove(id);
        tryDelete(eventsDir.resolve(id + ".json"));
        tryDelete(structuresDir.resolve(id + ".nbt"));
        // Also remove all instances that belong to this definition
        List<String> toRemove = instances.values().stream()
            .filter(i -> i.defId.equals(id))
            .map(i -> i.instanceId)
            .toList();
        for (String instId : toRemove) {
            deleteInstance(instId);
        }
    }

    public void saveInstance(EventInstance instance) {
        instances.put(instance.instanceId, instance);
        Path path = instancesDir.resolve(instance.instanceId + ".json");
        try {
            Files.writeString(path, gson.toJson(EventInstanceDto.of(instance)), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save instance {}", instance.instanceId, e);
        }
    }

    public Optional<EventInstance> getInstance(String id) {
        return Optional.ofNullable(instances.get(id));
    }

    public Collection<EventInstance> getAllInstances() {
        return Collections.unmodifiableCollection(instances.values());
    }

    public List<EventInstance> getInstancesForDefinition(String defId) {
        return instances.values().stream().filter(i -> i.defId.equals(defId)).toList();
    }

    public void deleteInstance(String id) {
        instances.remove(id);
        tryDelete(instancesDir.resolve(id + ".json"));
    }

    public void saveStructure(String defId, CompoundTag tag) {
        try {
            NbtIo.writeCompressed(tag, structuresDir.resolve(defId + ".nbt"));
        } catch (IOException e) {
            LOGGER.error("Failed to save structure for {}", defId, e);
        }
    }

    public Optional<CompoundTag> loadStructure(String defId) {
        Path path = structuresDir.resolve(defId + ".nbt");
        if (!Files.exists(path)) return Optional.empty();
        try {
            return Optional.of(NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()));
        } catch (IOException e) {
            LOGGER.error("Failed to load structure for {}", defId, e);
            return Optional.empty();
        }
    }

    /** Returns the next free sequential integer ID: "1", "2", "3", … */
    public String generateDefinitionId(String name) {
        int n = 1;
        while (definitions.containsKey(String.valueOf(n))) n++;
        return String.valueOf(n);
    }

    public String generateInstanceId(String defId) {
        String base = defId + "_";
        int n = 1;
        while (instances.containsKey(base + n)) n++;
        return base + n;
    }

    private void tryDelete(Path path) {
        try { Files.deleteIfExists(path); }
        catch (IOException e) { LOGGER.error("Failed to delete {}", path, e); }
    }
}
