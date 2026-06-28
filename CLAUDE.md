# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build

**You are allowed to run builds.** Always run after changes:
```
/home/zeynuks/.gradle/wrapper/dists/gradle-9.6.0-bin/42k10rwplmzkhuboz9kdazi7s/gradle-9.6.0/bin/gradle compileJava compileClientJava
```
Full jar: `./gradlew build`

## Stack

- **Minecraft 1.21.11**, Fabric Loader 0.18.2, Fabric API 0.141.4+1.21.11
- **Mappings: official Mojang mappings** (`loom.officialMojangMappings()`), not Yarn
- Java 21, Fabric Loom 1.17
- `ResourceKey<T>` has `.identifier()` (not `.location()`) in this Mojmap version

## Source set split

`loom.splitEnvironmentSourceSets()` is active:

- **`src/main`** — server + shared: data models, commands, structure capture/placement, runtime guards, item registration
- **`src/client`** — client-only: ghost renderer, GUI screens, client network handlers

Entrypoints: `Battleevents` (main), `BattleeventsClient` (client), `BattleeventsDataGenerator` (datagen).

## Current package structure

```
src/main/java/io/github/zeynuks/battleevents/
├── Battleevents.java                  (entrypoint; registers item, commands, events, COPY_FROM)
├── BattleEventsConfig.java            (JSON config, loaded at startup)
├── event/
│   ├── EventDefinition.java           (id, name, size, containers, flags, defaultMessage)
│   ├── ContainerEntry.java            (relPos, blockType, customMessage)
│   ├── EventInstance.java             (instanceId, defId, dimension, origin, rotation, mirror,
│   │                                   lootedContainers, status, per-instance flag overrides)
│   ├── EventStatus.java               (DRAFT, PREVIEW, BUILT, ACTIVE, COMPLETED)
│   └── EventRegistry.java             (load/save JSON + NBT; IDs are sequential ints: "1","2","3")
├── selection/
│   ├── WandItem.java                  (LMB=pos1 in select mode; RMB=reposition preview in place mode)
│   └── SelectionManager.java          (per-player state: selection, place mode, rotation)
├── structure/
│   ├── StructureCapture.java          (BlockBox → StructureTemplate + container scan)
│   └── StructurePlacer.java           (place() with rotation/mirror; creates EventInstance)
├── preview/
│   └── ServerPreviewManager.java      (per-player preview state: defId, origin, rotation, mirror)
├── runtime/
│   ├── RegionRuleEnforcer.java        (single lookup point: findActiveRegionAt /
│   │                                   findActiveRegionNear(radius) / isInsideBuiltRegion)
│   ├── BoundaryGuard.java             (registered in BoundaryGuardMixin)
│   ├── InteractionGuard.java          (Fabric callbacks: BUILT block lock; ACTIVE flags:
│   │                                   allowBlockEdit break+place, allowPvp, allowExplosions dmg)
│   ├── LootTracker.java               (UseBlockCallback=open; PlayerBlockBreakEvents.AFTER=break;
│   │                                   3-level message hierarchy; completion check)
│   └── DeathRestoreData.java          (static Map<UUID,List<ItemStack>> PENDING_RESTORE)
├── network/
│   ├── NetworkInit.java
│   ├── OpenEditorPayload.java         (S→C: defId,name,defaultMsg,origin,dim,containers,
│   │                                   allowBlockEdit,allowExplosions,allowPvp,deathDropPercent)
│   ├── SaveEditorPayload.java         (C→S: same flags + containerMessages)
│   ├── FindContainerPayload.java      (C→S: particle highlight at pos)
│   ├── StartPreviewPayload.java       (S→C)
│   └── StopPreviewPayload.java        (S→C)
├── command/
│   └── BattleEventsCommand.java       (/bt create|place|confirm|cancel|rotate|start|end|edit|list)
└── mixin/
    ├── BoundaryGuardMixin.java        (blocks player movement into BUILT regions)
    ├── WandDropMixin.java             (prevents wand drop on death)
    ├── ExplosionGuardMixin.java       (ServerExplosion.interactWithBlocks — filters blocks
    │                                   in ACTIVE regions with allowExplosions=false)
    └── DeathDropMixin.java            (ServerPlayer.die(): save+clear inventory at HEAD,
                                        apply deathDropPercent at RETURN,
                                        kept items → DeathRestoreData.PENDING_RESTORE)

src/client/java/io/github/zeynuks/battleevents/client/
├── BattleeventsClient.java
├── preview/
│   ├── PreviewSession.java
│   ├── GhostRenderer.java             (WorldRenderEvents.AFTER_TRANSLUCENT; alpha from CONFIG)
│   └── GhostVertexConsumer.java
└── gui/
    └── EventEditorScreen.java         (page 0: settings+flags; page 1+: container messages)
```

## Mixin configs

`battleevents.mixins.json` → `mixin` package:
`BoundaryGuardMixin`, `DeathDropMixin`, `ExplosionGuardMixin`, `WandDropMixin`

## Key API constraints

- `Identifier.of(namespace, path)` — `new Identifier(...)` is removed in 1.21.x
- `Registry.register(BuiltInRegistries.ITEM, ...)` — not legacy `Registry.ITEM`
- `ResourceKey<T>.identifier()` returns `Identifier` — NOT `.location()`
- `ServerExplosion` is in `net.minecraft.world.level.ServerExplosion`; has `private ServerLevel level` and `private void interactWithBlocks(List<BlockPos>)`
- `ServerLivingEntityEvents.ALLOW_DAMAGE`, `ServerPlayerEvents.COPY_FROM` exist in 0.141.4
- `PlayerBlockBreakEvents.AFTER` exists in fabric-events-interaction-v0
- `DamageTypeTags.IS_EXPLOSION` exists in `net.minecraft.tags.DamageTypeTags`
- `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)` for op-level check
- `server.getCommands().performPrefixedCommand(source, "/cmd")` for command-as-message

## Data model

**Definition ID**: sequential integer string — `"1"`, `"2"`, `"3"` ...  
**Instance ID**: `"<defId>_<n>"` — `"1_1"`, `"1_2"`, `"2_1"` ...

**EventDefinition** key fields: `id`, `name`, `size` (Vec3i), `containers` (List<ContainerEntry>), `defaultMessage`, `allowBlockEdit` (false), `allowExplosions` (false), `allowPvp` (true), `deathDropPercent` (100)

**EventInstance** key fields: `instanceId`, `defId`, `dimension`, `origin`, `rotation`, `mirror`, `lootedContainers` (Set<BlockPos>), `status`, nullable per-instance overrides for all 4 flags

`effectiveAllow*(def)` on EventInstance: returns instance override if non-null, else def value.

**Persistence**: `config/battleevents/events/<id>.json` + `<id>_inst_<n>.json` + `<id>.nbt`

## Config (`config/battleevents/config.json`)

```java
String  defaultContainerMessage = "";   // 3rd-level fallback; supports /command syntax
String  completionMessage       = "";   // broadcast on completion; supports /command + %event%
float   ghostAlpha              = 0.45f;
int     deathDropPercent        = 100;
boolean defaultAllowBlockEdit   = false;
boolean defaultAllowExplosions  = false;
boolean defaultAllowPvp         = true;
int     pvpRuleRadius           = 0;   // extra blocks outside AABB where PvP rules still apply
```

New fields are auto-appended to existing config.json on load.

## Commands

```
/bt create <name>          — wand given; LMB=pos1, RMB=pos2; opens editor GUI after selection
/bt place <event_id>       — enter place mode; RMB to position/reposition preview
/bt rotate <0|90|180|-90>  — rotate current preview
/bt confirm                — place structure → BUILT instance, remove wand
/bt cancel                 — abort any active mode
/bt start <instance_id>    — BUILT→ACTIVE; one definition cannot have two ACTIVE instances
/bt end <instance_id>      — ACTIVE→COMPLETED
/bt edit <event_id>        — open editor GUI for existing definition
/bt list                   — list definitions + instances with status/coords
```

All require `Commands.LEVEL_GAMEMASTERS` (op level 2).

## EventEditorScreen

Two-section layout. **Page 0** (settings): default message EditBox → 3 flag toggle buttons (Block Edit / Explosions / PvP, toggle §a✓/§c✗) → "Drop % on death" label + EditBox. **Page 1+** (containers): 4 per page, each has label + message EditBox + Find button.

State persisted in instance fields across page turns via `setResponder` on EditBoxes and direct field mutation on button click.

## Message system

1. `ContainerEntry.customMessage` (per-container)
2. `EventDefinition.defaultMessage` (per-event)
3. `BattleEventsConfig.defaultContainerMessage` (global)
4. Built-in translatable `battleevents.container.opened`

Placeholders: `%player%`, `%event%`, `%container%`. If value starts with `/` → executed as server command.

Breaking a tracked container with `allowBlockEdit=true` counts as looting (fires in `PlayerBlockBreakEvents.AFTER` using `state.getBlock().getName()` since block is already gone).

## Guard summary

**BUILT**: movement blocked (BoundaryGuardMixin), all block interaction blocked (InteractionGuard).

**ACTIVE**:
- `allowBlockEdit=false` → break + place blocked (InteractionGuard)
- `allowPvp=false` → PvP blocked within `pvpRuleRadius` blocks of region (AttackEntityCallback + `findActiveRegionNear`)
- `allowExplosions=false` → block destruction filtered (ExplosionGuardMixin) + entity damage blocked (ALLOW_DAMAGE)
- `deathDropPercent<100` → DeathDropMixin saves/clears inventory at death HEAD, drops pct at RETURN, kept items via DeathRestoreData → ServerPlayerEvents.COPY_FROM

## Asset requirements (1.21.2+)

```
assets/battleevents/items/wand.json        ← item model dispatch (REQUIRED in 1.21.2+)
assets/battleevents/models/item/wand.json  ← actual model
assets/battleevents/textures/item/wand.png
```

Without `items/wand.json`, item shows missing texture even if model+texture exist.

## Permissions

All `/bt` commands use `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)` — no external permission library.
