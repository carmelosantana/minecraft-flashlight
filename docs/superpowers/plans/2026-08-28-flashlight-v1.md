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

## Bukkit-edge tasks (6–15)

Read `.superpowers/sdd/reference-patterns.md` before Task 6 — it maps the exact `redstone-stuff`
classes, `NamespacedKey` convention, config idiom, Geyser/delivery/pack layout, and the
`tnt-library` cleanup-index pattern these tasks copy. Two standing rules from that map:

- **`NamespacedKey` is always the explicit two-string constructor** `new NamespacedKey("flashlight",
  "<key>")`, never the `(Plugin, String)` form. The item-model key is `flashlight:flashlight` and
  MUST match the pack's `items/flashlight.json` filename.
- **Pure/impure split:** every decision goes in a plain-value class with unit tests; `ItemStack` /
  `Player` / event / `Bukkit` / scheduler calls live in a thin shell verified only at gate 7a. Where a
  task's core is a live-server shell, its brief says so and names what gate 7a must exercise.

**Base held Material decision (resolved):** `CARROT_ON_A_STICK`. It fires `PlayerInteractEvent` on
both air and block right-click, its only vanilla use-action (boost a ridden pig/strider) is inert on
foot, and it accepts `setItemModel`. Its vanilla 25-durability is overridden with a custom
`max_damage` component (config `item.max-durability`, default 100) so the charge bar has smooth
resolution. Gate 7a confirms the interact fires and no unwanted use-action triggers on Java + Bedrock.

---

### Task 6: Item core (`item/Keys`, `item/FlashlightState`, `item/FlashlightItem`, `item/ItemRegistry`)

**Files:** create `Keys.java`, `FlashlightState.java`, `FlashlightItem.java`, `ItemRegistry.java` under
`src/main/java/org/xpfarm/flashlight/item/`; tests `KeysTest`, `FlashlightStateTest`, `ItemRegistryTest`
(and `FlashlightItemTest` for the null-safe/constant surface only).

**Interfaces & contract:**
- `Keys` — `public static final NamespacedKey` constants, explicit `"flashlight"` namespace:
  `ITEM_MODEL_KEY = new NamespacedKey("flashlight","flashlight")`, plus PDC keys `ITEM_ID` (`item_id`),
  `FUEL_ID` (`fuel`), `CHARGE` (`charge`), `CAPACITY` (`capacity`), `ON` (`on`), `VARIANT` (`variant`).
  Item id string constant `ID = "flashlight"`.
- `FlashlightState(String fuelId, int charge, int capacity, boolean on, Variant variant)` — pure record.
  `FlashlightState.initial()` = empty/off: `("", 0, 0, false, Variant.DIRECT)`. Add small pure helpers
  used by listeners so they stay testable: `withOn(boolean)`, `withVariant(Variant)`,
  `refuelled(FuelProfile fuel)` (sets fuelId, capacity=charge=`fuel.runtimeTicks()`, keeps variant, on
  unchanged), `drained(int amount)` (uses `ChargeMath.drain`), `isEmpty()` (`ChargeMath.isEmpty`).
  Unit-test all of these — this is where the state transitions live.
- `FlashlightItem` — the thin Bukkit shell (build/read/write need a server → gate 7a, NOT unit-tested,
  mirroring `RedstoneSword.build()`):
  - `static ItemStack build()` — `new ItemStack(Material.CARROT_ON_A_STICK)`; `meta.setItemModel(Keys.ITEM_MODEL_KEY)`;
    set the `Damageable` max-damage component to the configured `item.max-durability`; write `ITEM_ID`
    PDC and `FlashlightState.initial()`; translatable name/lore (`item.flashlight.flashlight[.lore]`,
    lore `.decoration(ITALIC,false)`); no attribute modifiers.
  - `static boolean isFlashlight(ItemStack)` — null/empty-safe PDC `ITEM_ID` check (unit-tested for
    null-safety on the constant surface).
  - `static FlashlightState readState(ItemStack)` / `static void writeState(ItemStack, FlashlightState)` —
    PDC codec using `Keys` + `Variant.id()/fromId`; gate-7a verified.
  - `static void applyDurabilityBar(ItemStack, FlashlightState)` — sets the `Damageable` damage from
    `ChargeMath.damageValue(charge, capacity, maxDurability)`; gate-7a verified.
  - Because `ItemRegistry` stores a no-arg `Supplier<ItemStack>`, `build()` cannot take the configured
    max-durability as a parameter. Use a static `FlashlightItem.maxDurability` field (default 100) set
    once from config in `onEnable` via a `static void setMaxDurability(int)`; `build()` and
    `applyDurabilityBar` read it. Document that this is process-global config, refreshed on reload.
- `ItemRegistry` — `Map<String,Supplier<ItemStack>>` = `{ID: FlashlightItem::build}`; `factory(id)`,
  `create(id)`, `ids()`. Unit-test factory/ids null-safety (mirror `ItemRegistryTest`).
- **Unit tests pin:** `KeysTest` — every key uses the explicit `flashlight` namespace and
  `ITEM_MODEL_KEY` equals `flashlight:flashlight`; `FlashlightStateTest` — `initial()`, each `with*`,
  `refuelled`, `drained`, `isEmpty`; `ItemRegistryTest` — factory/ids.

---

### Task 7: Configuration (`config/BeamSettings`, `config/FlashlightConfig`, `config/PackDefaults`)

**Files:** create the three classes under `config/`; extend `src/main/resources/config.yml`; create
`src/main/resources/pack-defaults.properties`; tests `BeamSettingsTest`, `ConfigValidationTest`,
`PackDefaultsTest`.

**Interfaces & contract (tolerant reads, mirror `redstone-stuff`'s `config` package exactly):**
- `BeamSettings` record `from(ConfigurationSection root, Logger)`: `update-ticks` (int ≥1, def 1),
  `smoothing-ticks` (int ≥1, def 3), `max-range.direct` (int ≥1, def 24), `max-range.glow` (int ≥1,
  def 6), `glow.pitch-min-degrees` (def 15.0), `glow.pitch-max-degrees` (def 45.0) with
  `min ≤ max` else warn+swap-to-defaults, `light.spawn-suppress` (bool, def true), `item.max-durability`
  (int ≥2, def 100). Invalid → WARNING naming key + fallback; absent → default silent.
- `FlashlightConfig` record `from(ConfigurationSection, Logger)` (and a `(…, PackDefaults)` test seam):
  aggregates `BeamSettings`, `FuelProfiles`, `resource-pack.enabled/url/sha1`, `geyser.install-assets`,
  and a derived `packDeliveryEnabled` recomputed in the compact constructor (mirror the reference).
  URL/SHA1 validation warns-not-throws; empty resolved pack → INFO "not configured yet".
- `PackDefaults` — copy the reference verbatim in shape: `load(Logger)` reads
  `/pack-defaults.properties`; missing/IO → `empty()` + WARNING, never throws.
- **config.yml additions** (quote player-visible strings): a `resource-pack:` block
  (`enabled: true`, `url: ''`, `sha1: ''`), a `geyser:` block (`install-assets: true`), `beam.glow`
  (`pitch-min-degrees: 15`, `pitch-max-degrees: 45`), `beam` `smoothing-ticks` already present,
  `item:` block (`max-durability: 100`). Keep the existing `fuels`/`beam`/`light`/`recipe` blocks.
- **pack-defaults.properties** (Maven-FILTERED block): `pack.url=https://github.com/carmelosantana/minecraft-flashlight/releases/download/v${project.version}/flashlight-pack-${project.version}.zip`
  and `pack.sha1=${flashlight.pack.sha1}` (the POM property already exists, defaults empty).
- **Unit tests pin:** valid parse; absent→defaults-no-warn; each invalid key warns-once + falls back;
  `min>max` pitch band handling; derived `packDeliveryEnabled` cannot contradict; PackDefaults load.

---

### Task 8: Body crafting recipe (`item/FlashlightRecipes`)

**Files:** create `item/FlashlightRecipes.java`; test `FlashlightRecipesTest`.

**Interfaces & contract (mirror `RedstoneSwordRecipe`):**
- Plain-data shape/ingredients (unit-tested): `SHAPE_ROWS = {"CGC","CRC","CBC"}` with `INGREDIENTS =
  {C:COPPER_INGOT, G:GLASS_PANE, R:REDSTONE, B:TORCH}` — a copper casing around a glass lens, redstone
  wiring, and a torch "bulb". (Copper body per design §9.)
- `static NamespacedKey key()` → `new NamespacedKey("flashlight","flashlight")`… — use a distinct
  recipe key `new NamespacedKey("flashlight","flashlight_body")` to avoid colliding with the item-model
  key namespace/value pair used elsewhere.
- `static ShapedRecipe build()` → `new ShapedRecipe(key(), FlashlightItem.build())` + `.shape` + loop
  `setIngredient` (gate-7a; needs server).
- `static void register(Plugin)` / `unregister(Plugin)` — idempotent, `removeRecipe(key,true)` then
  `addRecipe(build(),true)` (resend to books). The `recipe.enabled` gate is applied by the plugin
  (Task 15), not here.
- **Unit tests pin:** `SHAPE_ROWS` is 3×3, `INGREDIENTS` covers every non-space char and no `AIR`
  filler, `key()` uses the explicit `flashlight` namespace. (Refuel is NOT a registered recipe — it is
  handled dynamically in Task 11; note this in the class doc.)

---

### Task 9: Cleanup primitives (`light/BlockKey`, `light/PlacedLightIndex`, `light/LightPositionStore`, `listener/InteractDebounce`)

Pure/testable support units for the fail-closed light lifecycle and the interact debounce. No live
server (except `LightPositionStore`'s file I/O, tested with `@TempDir`).

**Files:** create the four classes; tests `BlockKeyTest`, `PlacedLightIndexTest`,
`LightPositionStoreTest`, `InteractDebounceTest`.

**Interfaces & contract:**
- `BlockKey(String world, int x, int y, int z)` (mirror `smartbomb/BlockKey`): `String format()` →
  `"world,x,y,z"`; `static Optional<BlockKey> parse(String)` splitting from the RIGHT (comma-containing
  world names round-trip), bad input → `Optional.empty()`, never throws. Pure.
- `PlacedLightIndex` — **exactly one light cell per owner** (the beam's current cell). Backing:
  `Map<UUID owner, BlockKey>` plus reverse `Map<BlockKey, UUID>`. `void put(UUID owner, BlockKey)`
  (replaces the owner's previous entry, keeping both maps consistent), `Optional<BlockKey> get(UUID)`,
  `void remove(UUID owner)`, `boolean contains(BlockKey)`, `Collection<BlockKey> all()` (unmodifiable
  copy), `Map<UUID,BlockKey> snapshot()`, `int size()`. Pure, thoroughly tested (put replaces and keeps
  reverse map consistent; remove drops both; contains).
- `LightPositionStore` — flat-file persistence of the current owner→BlockKey set for the **startup
  sweep** (the light blocks are invisible; a hard crash would orphan them). `LightPositionStore(Path
  file)`; `void save(Map<UUID,BlockKey>)` (overwrite, small YAML); `Map<UUID,BlockKey> load()`
  (missing/corrupt → empty, never throws); `void clear()` (delete file). `@TempDir` tests: round-trip,
  missing file → empty, corrupt file → empty-not-throw.
- `InteractDebounce` — pure double-fire guard (Bedrock fires RIGHT_CLICK twice). `InteractDebounce(long
  windowNanos)`; `boolean shouldIgnore(UUID player, long nowNanos)` — returns true (ignore) when the
  same player fired within `windowNanos` of their last accepted interact; updates last-time only on an
  accepted (non-ignored) call. Tests: first accepted; second within window ignored; after window
  accepted; independent per player.

---

### Task 10: Beam engine (`light/BeamEngine`) — live-server shell (gate 7a)

**Files:** create `light/BeamEngine.java`. No unit test (all logic already lives in the pure units it
calls); gate 7a exercises it.

**Contract:** a repeating scheduler task (period = `BeamSettings.updateTicks`) that, for each online
player holding an ON flashlight (main hand, `FlashlightItem.isFlashlight` + state.on):
1. Read `FlashlightState`; resolve `FuelProfile` via `FuelProfiles.byId(state.fuelId())`. If empty
   charge or no profile → force off, run cleanup for that owner, continue.
2. Origin = `player.getEyeLocation()`. Direction: `Variant.DIRECT` → `AimingMath.directDirection(yaw,
   pitch)`; `Variant.GLOW` → `AimingMath.glowDirection(yaw, pitch, glowMin, glowMax)`.
3. `reach = min(fuel.reach(), maxRange[variant])`. Raytrace solids (`world.rayTraceBlocks`) → hit
   distance (or NaN). `target = AimingMath.targetPoint(origin, dir, reach, hitDist)`, eased by
   `BeamSmoother.step` over `smoothingTicks` (Direct only; Glow may snap).
4. Build the ordered ray-cell list to the target; `LightCellSelector.selectCell(cells, occluding)`
   picks the air cell. If `spawn-suppress` true and a cell is chosen: remove the owner's previous
   `minecraft:light` (via `PlacedLightIndex`) and place a new `LIGHT` block with `Levelled` level =
   `fuel.lightLevel()`; update index + mark store dirty. If `spawn-suppress` false: particles only, no
   light block.
5. Draw the visible shaft: `Particle.END_ROD` along the ray (Direct) / a small pool at target (Glow);
   fuel colour is a Java-only accent (never gameplay state).
6. `state = state.drained(updateTicks)`; write PDC; `FlashlightItem.applyDurabilityBar`. If now empty →
   force off + cleanup.
- Public API: `start(Plugin, ...)`, `stop()` (cancels task, removes ALL tracked light, clears store),
  `deactivate(UUID owner)` (remove that owner's light + index entry — used by listeners), and a
  `sweepOrphansOnEnable(...)` that loads `LightPositionStore`, removes any still-`LIGHT` block at a
  stored key, then clears the store. Light-block placement must only replace air/replaceable cells (the
  `occluding` predicate treats non-`isAir`/non-replaceable as occluding).
- **Fail-closed index invariant (carry-forward from Task 9's review — correctness, spec §6):** two
  beams can physically land on the same cell. Guarantee `PlacedLightIndex`'s 1:1 reverse map cannot be
  corrupted by this: add a defensive guard to `PlacedLightIndex.remove(owner)` so it only drops the
  `byCell` reverse entry when `byCell.get(cell) == owner` (a later owner that overwrote the cell keeps
  its mapping), and add a pure `PlacedLightIndexTest` case pinning that `put(A,cell); put(B,cell);
  remove(A)` leaves `contains(cell)==true` and `get(B)==cell`. This is a small edit to the existing
  tested `light/PlacedLightIndex` + its test, made as part of this task. (When removing a light block
  in the world, only clear the physical `LIGHT` block if no other owner still claims that cell.)
- **Gate 7a must exercise:** real light raises server light level + suppresses spawns (bright fuel);
  dim fuel stays below threshold; END_ROD beam renders; no orphaned light after toggle-off; the
  1-vs-2-tick cadence perf note.

---

### Task 11: Listeners (`listener/FlashlightInteractListener`, `listener/RefuelListener`, `listener/CleanupListeners`) — live-server shell (gate 7a)

**Files:** create the three listener classes. Live-server shells; gate 7a exercises them. Keep every
decision delegated to the pure units (`InteractDebounce`, `VariantCycle`, `ChargeMath`,
`FlashlightState`, `FuelProfiles`).

**Contract:**
- `FlashlightInteractListener` — `PlayerInteractEvent`, both `RIGHT_CLICK_AIR` and `RIGHT_CLICK_BLOCK`,
  main hand only, item `isFlashlight`. `InteractDebounce.shouldIgnore` drops the Bedrock double-fire.
  Cancel the event (suppress vanilla use). If `player.isSneaking()` → `state.withVariant(VariantCycle.
  next(state.variant()))`, write, action bar `Variant: <name>`. Else toggle: turning ON with
  `state.isEmpty()` → deny, action bar "Out of charge — refuel"; else flip `on`, write, action bar
  `<Fuel display> · <ChargeMath.percent>%`, and `BeamEngine.deactivate` on off. Permission
  `flashlight.use` gates the toggle.
- `RefuelListener` — `PrepareItemCraftEvent`: if the matrix holds exactly one `isFlashlight` item and
  one fuel item that `FuelProfiles.forMaterial` resolves, set the result to a copy of the input
  flashlight `state.refuelled(fuel)` (carry variant/on=false), `applyDurabilityBar`. `CraftItemEvent`
  handles consumption normally. Non-matching grids untouched. Refuel is gated by `flashlight.craft`.
- `CleanupListeners` — one `Listener` (or a small set) calling `BeamEngine.deactivate(uuid)` on:
  `PlayerQuitEvent`, `PlayerDeathEvent`, `PlayerChangedWorldEvent`, `PlayerItemHeldEvent` (when the new
  slot is not the flashlight), `PlayerSwapHandItemsEvent`, `PlayerDropItemEvent`, and
  `EntityPickupItemEvent`/chunk-unload at the lit position as feasible. Fail-closed: any transition that
  removes the ON flashlight from the main hand removes its light block.
- **Gate 7a must exercise:** toggle on/off; sneak-cycle on both air/block paths with no double-toggle;
  refuel each of the four fuels; light removed on every cleanup trigger.

---

### Task 12: Command (`command/CommandRequest`, `command/FlashlightCommandParser`, `command/FlashlightCommand`)

**Files:** create the three classes; tests `FlashlightCommandParserTest` (pure). Extend
`PluginDescriptorTest` for the command/permission lookups this task introduces.

**Interfaces & contract (mirror `redstone-stuff`'s command split):**
- `CommandRequest` sealed interface + records: `Give(String target)`, `Refuel(String fuelId)`,
  `Reload()`, `Unknown(String reason)`. Plain Strings only.
- `FlashlightCommandParser.parse(String[] args) -> CommandRequest` — pure; lowercases subcommand +
  fuel id (`Locale.ROOT`); validates `refuel <fuel>` against `FuelProfiles.defaults()` ids (or a passed
  id set); `Unknown(reason)` with a player-facing message on any rejection. Unit-tested across every
  branch (give w/ and w/o player, refuel valid/invalid/missing arg, reload, unknown subcommand, empty).
- `FlashlightCommand implements CommandExecutor, TabCompleter` — `register(plugin, "flashlight")` via
  `getCommand`; `onCommand` dispatches on the sealed request; **every branch checks
  `sender.hasPermission("flashlight.admin")`** and ends in a message; tab-complete subcommands + player
  names + fuel ids. Gate-7a for the dispatch half.
- **PluginDescriptorTest:** already asserts `commands.flashlight` and the three permissions; keep those
  green (the command uses `getCommand("flashlight")` and checks `flashlight.admin`).

---

### Task 13: Textures, packs & Geyser mapping JSON (`tools/generate_textures.py`, `resources/pack/**`, `resources/bedrock/**`, `resources/geyser/flashlight.json`)

**Files:** author `tools/generate_textures.py` (mirror `redstone-stuff`'s, needs Pillow) defining a
16×16 **copper flashlight** pixel-map + palette; run it to write the Java + Bedrock PNGs and 128px pack
icons. Create the Java pack tree (`pack/pack.mcmeta` `min_format`/`max_format` 84, `pack.png`,
`assets/flashlight/items/flashlight.json`, `assets/flashlight/models/item/flashlight.json`,
`assets/flashlight/textures/item/flashlight.png`, `assets/flashlight/lang/en_us.json`), the Bedrock tree
(`bedrock/manifest.json` with two distinct UUIDs, `bedrock/pack_icon.png`,
`bedrock/textures/item_texture.json`, `bedrock/textures/items/flashlight.png`), and
`resources/geyser/flashlight.json` (base `minecraft:carrot_on_a_stick` → model `flashlight:flashlight`,
`bedrock_identifier` `flashlight:flashlight`, icon `flashlight`, `display_handheld: true`).

**Tests (mirror `pack/*Test`, load shipped resources from classpath):** JSON shape of the Java item
model + model + geyser mapping + bedrock manifest/item_texture; PNGs are square power-of-two RGBA;
bedrock manifest UUIDs are valid and distinct; the `icon`/`texture_name`/model keys are linked; the
`lang` keys match the `Component.translatable` keys used in `FlashlightItem`.

**Note:** the copper flashlight art is a barrel/lens shape in copper tones (highlight/body/shadow
ramp) with a small emissive lens — reviewable as a palette + bitmap in the diff. Keep it 16×16.

---

### Task 14: Geyser installer & resource-pack delivery (`geyser/GeyserAssetInstaller`, `delivery/*`)

**Files:** create `geyser/GeyserAssetInstaller.java` and `delivery/{BedrockDetector,
PackDeliveryDecision, ResourcePackRequestFactory, ResourcePackDeliveryListener}.java`; tests
`GeyserAssetInstallerTest` (`@TempDir`), `PackDeliveryDecisionTest`, `ResourcePackRequestFactoryTest`,
`BedrockDetectorTest`.

**Interfaces & contract (copy the reference near-verbatim, renamed):**
- `GeyserAssetInstaller.install(Path pluginsDirectory, String version, Logger)` — never throws; locates
  `plugins/Geyser-Spigot/`; write-if-absent-or-stale `custom_mappings/flashlight.json` (+ `.sha256`
  sidecar); build the `.mcpack` in-memory from `/bedrock/{manifest.json,pack_icon.png,
  textures/item_texture.json,textures/items/flashlight.png}`, atomic-move to
  `packs/flashlight-<version>.mcpack`, sweep older `flashlight-*.mcpack`.
  `verifyCustomContentEnabled(Path, Logger)` called from onEnable (warns if `enable-custom-content`
  absent/false, checking `gameplay.enable-custom-content` then `enable-custom-content`). `@TempDir`
  tests: write / skip-operator-edited / clobber-own-stale / sweep-old.
- `PackDeliveryDecision.shouldSend(boolean packDeliveryEnabled, boolean isBedrock)` →
  `packDeliveryEnabled && !isBedrock`. Pure.
- `ResourcePackRequestFactory.build(UUID packId, String url, String sha1, String prompt, boolean
  required)` → Adventure `ResourcePackRequest` with `.replace(false)` (mandatory), never
  `Player#setResourcePack`. Pure.
- `BedrockDetector` — reflective Floodgate, lazily resolved: class
  `org.geysermc.floodgate.api.FloodgateApi`, method **`isFloodgatePlayer(UUID)`** (NOT
  `isBedrockPlayer`); public `boolean isBedrock(UUID)` (any failure → false); `create(Logger)` /
  `alwaysJava()`. Test the fallback-to-false path.
- `ResourcePackDeliveryListener implements Listener` — stable pack UUID from
  `UUID.nameUUIDFromBytes("org.xpfarm.flashlight:resource-pack".getBytes(UTF_8))`; `onPlayerJoin` →
  `sendPack`; `onPlayerResourcePackStatus` filters on `getID()`, logs terminal states, never kicks.
  Gate-7a for the listener shell.

---

### Task 15: Plugin wiring (`FlashlightPlugin`) — live-server shell (gate 7a)

**Files:** edit `src/main/java/org/xpfarm/flashlight/FlashlightPlugin.java`. Gate 7a exercises it.

**Contract (mirror `RedstoneStuffPlugin` order):**
- `onLoad()`: `saveDefaultConfig()`; build `FlashlightConfig`; if `geyser.install-assets` →
  `GeyserAssetInstaller.install(getDataFolder().toPath().getParent(), getPluginMeta().getVersion(),
  getLogger())`.
- `onEnable()`: `BeamEngine.sweepOrphansOnEnable(...)` (startup sweep); apply body recipe gated on
  `recipe.enabled`; start `BeamEngine`; register interact/refuel/cleanup listeners and the delivery
  listener (unregister-old-then-fresh, `HandlerList.unregisterAll`); `FlashlightCommand.register(this,
  "flashlight")`; if `geyser.install-assets` → `verifyCustomContentEnabled(...)`.
- `onDisable()`: `BeamEngine.stop()` (removes ALL tracked light, clears store — clean shutdown leaves
  zero orphans); `FlashlightRecipes.unregister(this)`.
- `reload` path (from `/flashlight reload`): `reloadConfig()`, rebuild config, re-apply recipe, rebuild
  listeners + beam engine (fresh instances; their config fields are `final`).
- **Gate 7a must exercise:** plugin loads green in RCON `plugins`; Geyser/Floodgate/ViaVersion also
  green; `/flashlight give|refuel|reload` over RCON; startup sweep leaves no orphaned light; clean
  disable removes all light.

```
