# Flashlight v1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to
> implement this plan task-by-task. Each task ends green and is committed independently.

**Goal:** Build the craftable copper Flashlight — a held custom item that emits real directional
light (a moving `minecraft:light` block) plus a visible END_ROD particle beam, fuelled by the item
loaded via a crafting-grid refuel, with the beam profile (colour/level/reach/runtime) set by the
fuel and a built-in charge meter shown on the durability bar.

**Architecture:** All decidable logic lives in pure, server-free units (fuel table, charge math,
aiming math, light-cell selection, variant state machine) that take plain values and return plain
values; thin Bukkit adapters (item, recipes, listeners, beam engine, command, packs) wire those units
into the running server. Cleanup is fail-closed through a self-populating placed-light index in the
spirit of tnt-library's `PlacedBombIndex`.

**Tech Stack:** Java 25, Paper API 26.1.2 build 74 (`provided` scope), JUnit 5, Maven. No other
compile dependencies (Geyser assets are a JSON file written in `onLoad()`; Floodgate is reached
reflectively). Full design: [`docs/superpowers/specs/2026-08-28-flashlight-design.md`](../specs/2026-08-28-flashlight-design.md).

## Global Constraints

Every task's requirements implicitly include this section.

- Java 25, Paper **26.1.2 build 74**, `api-version: '26.1'`, Maven group `org.xpfarm`, package
  `org.xpfarm.flashlight`.
- Owner is `carmelosantana`. The string `herobrinesystems` must never appear anywhere.
- **Every new `.java` file starts with the AGPL-3.0-or-later header**, copied byte-for-byte from the
  header in `src/main/java/org/xpfarm/flashlight/FlashlightPlugin.java`.
- **No new Maven dependency.** No MockBukkit, no Mockito, no test library beyond `junit-jupiter`.
  Pure-logic tests build configs from YAML strings via
  `YamlConfiguration.loadConfiguration(new StringReader(yaml))` (works headlessly — `paper-api` is on
  the test classpath at `provided` scope), exactly as `redstone-stuff`'s `ChargeSettingsTest` does.
- **No `depend` or `softdepend` in `plugin.yml`** — deliberate, same reasoning as `redstone-stuff`.
  Geyser assets are written in `onLoad()`; Floodgate is reached reflectively.
- **Config reads are tolerant:** absent → documented fallback (no warning), invalid → log a WARNING
  naming the key and fall back, **never throw**, never block enable. One bad value never discards its
  valid neighbours. Follow the `<Feature>Defaults` / settings-record convention from
  `redstone-stuff`'s `config` package.
- **Never encode gameplay state in particle colour** (colored dust loses colour on Bedrock). The
  visible shaft is END_ROD; fuel colour is a Java-only accent.
- **TDD is mandatory:** write the failing test first, watch it fail for the right reason, write the
  minimum to pass, watch it pass, refactor green. Pure-logic units get real unit tests. Bukkit-edge
  tasks add tests wherever logic separates from the runtime; behaviour that only a live server can
  exercise is verified at gate 7a, not faked with mocks.
- Build command (Java + Maven are **not** on the bare PATH — this exact form is required):
  ```bash
  bash -lc 'source ~/.sdkman/bin/sdkman-init.sh; mvn -B --no-transfer-progress clean verify'
  ```
  To run one test class: `... mvn -B --no-transfer-progress test -Dtest=<ClassName>'`.
- Do **not** bump `pom.xml`'s `<version>` or any Bedrock `manifest.json` version in any task; the
  release pass handles versions.
- Whenever a task adds a `getCommand(...)` lookup or a `hasPermission(...)` check, add the matching
  assertion to `PluginDescriptorTest` in the same task.

## Package layout (target)

```
org.xpfarm.flashlight
├── FlashlightPlugin                (lifecycle: onLoad/onEnable/onDisable)
├── fuel/    FuelProfile, FuelProfiles                      (Task 1)
├── power/   ChargeMath                                     (Task 2)
├── beam/    Vec3, AimingMath, BeamSmoother,                (Task 3)
│            BlockPos, LightCellSelector,                   (Task 4)
│            Variant, VariantCycle                          (Task 5)
├── config/  FlashlightConfig, BeamSettings, PackDefaults   (Task 7)
├── item/    Keys, FlashlightItem, ItemRegistry,            (Task 6)
│            FlashlightRecipes                              (Task 8)
├── light/   PlacedLightIndex, BeamEngine                   (Task 9)
├── listener/ FlashlightInteractListener,                   (Task 10)
│            CleanupListeners, RefuelListener               (Task 11)
├── command/ FlashlightCommand, FlashlightCommandParser     (Task 12)
├── geyser/  GeyserAssetInstaller                           (Task 13)
└── delivery/ BedrockDetector, PackDeliveryDecision,        (Task 13)
             ResourcePackRequestFactory, ResourcePackDeliveryListener
```

Tasks 1–5 (pure logic) are independent of each other and each ends green with real unit tests.
Tasks 6–14 (Bukkit edge) build on them and on the copied `redstone-stuff` pattern; the reference map
for those patterns is at `.superpowers/sdd/reference-patterns.md` (read it before Task 6).

---

### Task 1: Fuel-profile table (`fuel/FuelProfile`, `fuel/FuelProfiles`)

**Files:**
- Create: `src/main/java/org/xpfarm/flashlight/fuel/FuelProfile.java`
- Create: `src/main/java/org/xpfarm/flashlight/fuel/FuelProfiles.java`
- Test:   `src/test/java/org/xpfarm/flashlight/fuel/FuelProfilesTest.java`

**Interfaces:**
- `FuelProfile(String id, int lightLevel, int reach, int runtimeTicks, int particleColor)` — an
  immutable record. `particleColor` is a packed `0xRRGGBB` int (Java-only accent).
- `FuelProfiles.from(ConfigurationSection root, Logger logger) -> FuelProfiles` — reads the `fuels.*`
  subtree tolerantly.
- `FuelProfiles.defaults() -> FuelProfiles` — the built-in roster, matching `config.yml`.
- `Optional<FuelProfile> byId(String fuelId)` — lookup by canonical fuel id.
- `Optional<FuelProfile> forMaterial(Material material)` — maps a refuel input item to its fuel
  profile; the mapping is fixed code, not config: `COAL`→coal, `CHARCOAL`→coal (alias),
  `GLOWSTONE_DUST`→glowstone_dust, `REDSTONE`→redstone, `AMETHYST_SHARD`→amethyst_shard. Any other
  material → `Optional.empty()`.

**Contract the tests pin:**
- The four canonical fuel ids are `coal`, `glowstone_dust`, `redstone`, `amethyst_shard`.
- Built-in defaults match `config.yml` exactly (coal 10/8/6000/0xFFC864, glowstone_dust
  15/20/18000/0xFFFFF0, redstone 9/10/18000/0xFF3030, amethyst_shard 14/24/12000/0xC8B0FF).
- Validation, each warns-once-and-falls-back to that key's default: `light-level` outside `0..15`;
  `reach` `< 1`; `runtime-ticks` `< 1`; `particle-color` not a 6-hex-digit string. One invalid field
  does not discard the fuel's other valid fields.
- Absent `fuels` section, or an absent individual fuel, yields defaults with **no** warning.
- `forMaterial(Material.CHARCOAL)` and `forMaterial(Material.COAL)` both resolve to the `coal`
  profile. `forMaterial(Material.DIRT)` is empty. `byId("nope")` is empty.

**Steps:** (1) write `FuelProfilesTest` covering every bullet above, using YAML-string configs and a
recording `Logger` (copy the `RecordingHandler` pattern from `redstone-stuff`'s `ChargeSettingsTest`);
(2) run it, watch it fail to compile; (3) implement `FuelProfile` + `FuelProfiles`; (4) run green;
(5) commit.

---

### Task 2: Charge math (`power/ChargeMath`)

**Files:**
- Create: `src/main/java/org/xpfarm/flashlight/power/ChargeMath.java`
- Test:   `src/test/java/org/xpfarm/flashlight/power/ChargeMathTest.java`

Charge is modelled as **remaining runtime ticks** (int). Capacity for a loaded fuel is that fuel's
`runtimeTicks`. This class is a pure utility (static methods, no state); the item PDC (Task 6) holds
the actual numbers and calls these.

**Interfaces:**
- `int drain(int charge, int amount)` — subtract, floored at 0. `amount < 0` throws
  `IllegalArgumentException`.
- `boolean isEmpty(int charge)` — `charge <= 0`.
- `int refuel(int capacity)` — returns `capacity` (a refuel tops charge to full); `capacity < 0`
  throws.
- `int percent(int charge, int capacity)` — `0..100`, rounded; `capacity <= 0` → 0; clamps charge to
  `[0, capacity]` before computing.
- `int damageValue(int charge, int capacity, int maxDurability)` — maps charge onto an item damage
  value for the durability bar: full charge → `0` damage (full bar), empty → `maxDurability - 1`
  (never `maxDurability`, which would break the item), linear in between. `maxDurability <= 1` → 0.
  Guard `capacity <= 0` → treat as empty.

**Contract the tests pin:** drain floors at 0 and stays 0 when already empty; drain by 0 is identity;
negative amount/capacity throw; `refuel` returns capacity; `percent` endpoints (0→0, full→100,
half→50 rounded) and the `capacity<=0` guard; `damageValue` endpoints (full→0, empty→maxDurability-1,
half→~half) and the `maxDurability<=1` / `capacity<=0` guards; charge above capacity is clamped, not
negative-damage.

**Steps:** TDD as above; commit.

---

### Task 3: Aiming math (`beam/Vec3`, `beam/AimingMath`, `beam/BeamSmoother`)

**Files:**
- Create: `src/main/java/org/xpfarm/flashlight/beam/Vec3.java`
- Create: `src/main/java/org/xpfarm/flashlight/beam/AimingMath.java`
- Create: `src/main/java/org/xpfarm/flashlight/beam/BeamSmoother.java`
- Test:   `src/test/java/org/xpfarm/flashlight/beam/AimingMathTest.java`
- Test:   `src/test/java/org/xpfarm/flashlight/beam/BeamSmootherTest.java`

Bukkit-free vector math so it is unit-testable. `Vec3` is a plain record; do **not** use
`org.bukkit.util.Vector`.

**Interfaces:**
- `Vec3(double x, double y, double z)` with `Vec3 add(Vec3)`, `Vec3 scale(double)`, `double length()`,
  `Vec3 normalize()` (zero vector normalizes to itself, no NaN).
- `AimingMath.directDirection(float yaw, float pitch) -> Vec3` — the unit look vector, using
  Minecraft's convention: `x = -cos(pitch)·sin(yaw)`, `y = -sin(pitch)`, `z = cos(pitch)·cos(yaw)`
  with yaw/pitch in degrees. (Verify against known cases: pitch 0 yaw 0 → (0,0,1); pitch -90 →
  (0,1,0) up; pitch +90 → (0,-1,0) down; yaw 90 → (-1,0,0).)
- `AimingMath.glowDirection(float yaw, float pitch, float minPitchDeg, float maxPitchDeg) -> Vec3` —
  yaw-forward with pitch **clamped** into `[minPitchDeg, maxPitchDeg]` before building the vector, so
  the pool sits ahead on the ground and never aims at the sky or straight down. Defaults supplied by
  config (Task 7); pass them in here.
- `AimingMath.targetPoint(Vec3 origin, Vec3 dir, double reach, double hitDistance) -> Vec3` — returns
  `origin + dir·min(reach, hitDistance)`; a `hitDistance` of `Double.NaN` or `< 0` means "no hit",
  so the point is `origin + dir·reach`.
- `BeamSmoother.lerp(Vec3 current, Vec3 target, double alpha) -> Vec3` — component-wise lerp, `alpha`
  clamped to `[0,1]`.
- `BeamSmoother.step(Vec3 smoothed, Vec3 rawTarget, int smoothingTicks) -> Vec3` — one tick of
  easing toward `rawTarget`; `smoothingTicks <= 1` snaps straight to `rawTarget` (alpha 1).

**Contract the tests pin:** the four `directDirection` reference cases within 1e-9; `glowDirection`
clamps out-of-band pitch (e.g. pitch −80 and +80 both clamp into the band; in-band pitch passes
through) and always yaw-forward; `targetPoint` hit vs no-hit (NaN and negative) and the reach cap;
`lerp` endpoints and alpha clamping; `step` snap when `smoothingTicks<=1` and partial ease otherwise;
`normalize` of the zero vector is safe.

**Steps:** TDD; two test classes; commit once green.

---

### Task 4: Light-cell selection (`beam/BlockPos`, `beam/LightCellSelector`)

**Files:**
- Create: `src/main/java/org/xpfarm/flashlight/beam/BlockPos.java`
- Create: `src/main/java/org/xpfarm/flashlight/beam/LightCellSelector.java`
- Test:   `src/test/java/org/xpfarm/flashlight/beam/LightCellSelectorTest.java`

Chooses which air cell the `minecraft:light` block goes in, given the ray's path through block
cells and which cells are occluding. Pure: the caller (Task 9) supplies the ray cells (ordered from
the eye outward) and an occupancy test; this class contains no Bukkit world access.

**Interfaces:**
- `BlockPos(int x, int y, int z)` — plain record, Bukkit-free.
- `LightCellSelector.selectCell(List<BlockPos> rayCells, Predicate<BlockPos> occluding) ->
  Optional<BlockPos>` — walking `rayCells` from origin outward: return the **last** cell that is not
  occluding and is reached before the first occluder (i.e. the passable air cell just in front of the
  wall the ray hit). If no cell is occluding, return the final cell (beam reached max range in open
  air). If the very first cell is occluding, return `Optional.empty()` (blocked at the source — place
  no light).

**Contract the tests pin:** open path → last cell; wall midway → the passable cell immediately before
the occluder; occluder at index 0 → empty; empty `rayCells` → empty; single passable cell → that
cell; a cell that is both reachable and non-occluding but sits *after* an occluder is never chosen.

**Steps:** TDD; commit.

---

### Task 5: Variant cycle state machine (`beam/Variant`, `beam/VariantCycle`)

**Files:**
- Create: `src/main/java/org/xpfarm/flashlight/beam/Variant.java`
- Create: `src/main/java/org/xpfarm/flashlight/beam/VariantCycle.java`
- Test:   `src/test/java/org/xpfarm/flashlight/beam/VariantCycleTest.java`

**Interfaces:**
- `enum Variant { DIRECT, GLOW }` with `String id()` (stable PDC string: `"direct"`, `"glow"`) and
  `static Variant fromId(String id)` (unknown/null → `DIRECT`, the safe default).
- `VariantCycle.next(Variant current) -> Variant` — toggles `DIRECT`↔`GLOW`.

**Contract the tests pin:** `next` toggles both directions; `id()`/`fromId` round-trips for both
variants; `fromId(null)` and `fromId("garbage")` → `DIRECT`; ids are exactly `"direct"`/`"glow"`
(they are persisted in the item PDC by Task 6, so the strings are a stability contract).

**Steps:** TDD; commit.

---

<!-- Bukkit-edge tasks 6–14 appended after the reference-pattern map lands. -->
```
