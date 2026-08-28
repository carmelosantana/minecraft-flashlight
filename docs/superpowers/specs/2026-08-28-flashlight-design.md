# Flashlight — v1 Design Spec

- **Status:** Approved (brainstorm) — 2026-08-28
- **Plugin:** Flashlight (`org.xpfarm.flashlight`, AGPL-3.0-or-later, xpfarm.org)
- **Platform:** Paper `api-version 26.1` (Minecraft 1.21.x), Java + Bedrock via Geyser/Floodgate
- **Author:** Carmelo Santana

## 1. Concept

A craftable, durable **copper-bodied flashlight** — a held custom item that emits **real
directional light**, replacing the need to place torches. It is **hybrid** by design:

- A moving `minecraft:light` block does the **actual illuminating** (raises world light level,
  briefly suppresses mob spawns where the beam lands).
- A **fuel-colored particle beam** draws the **visible shaft** so it looks like a real flashlight.

Both layers relay cleanly to Bedrock through Geyser. **No display entities** are used — display
brightness does not translate to Bedrock, whereas light blocks and particles do.

## 2. Item, model & power

- **Custom item:** vanilla base `Material` + `ItemMeta#setItemModel(new NamespacedKey("flashlight",
  "flashlight"))`, following the `redstone-stuff` `RedstoneSword` pattern (NOT the `note_block`
  reskin pattern — that is for placed blocks).
- **Java resource pack:** `assets/flashlight/models/item/flashlight.json` + texture; item-model key
  matches the `setItemModel` key. Pack `pack.sha1` baked into the jar for delivery integrity.
- **Bedrock + Geyser:** parallel Bedrock texture + Geyser **item** mapping to the same model key,
  shipped in a deterministic `.mcpack`.
- **Model art:** a simple copper flashlight model. Mock up via `/design` or ComfyUI; generate
  Java-pack + Bedrock textures from one definition with a `generate_textures.py`-style tool.
- **Power = built-in fuel meter:** the flashlight itself stores charge. **No separate battery item.**
  Charge is shown as the item **durability bar**; an **action-bar readout** (`Glowstone · 62%`)
  appears on toggle-on and refuel. Charge **drains only while ON**. At empty the flashlight is inert
  (won't toggle on) until refueled.

## 3. Controls

| Input | Action |
|---|---|
| Right-click | Toggle beam ON / OFF |
| Sneak + right-click | Cycle beam variant (Direct ↔ Glow) |
| Crafting grid: flashlight + fuel item | Refuel: top up charge **and** set the active fuel profile |
| (deferred) Sneak + scroll | Analog focus "twist the lens" — **v2, not v1** |

Rationale: right-click is the most discoverable and Geyser-safe toggle; sneak+right-click keeps
plain right-click free; crafting-grid refuel avoids adding another in-world control to an already
full input scheme and is fully Bedrock-safe and recipe-book discoverable.

## 4. Beam variants (v1)

Focus is **baked into each variant** in v1 (no live focus control). The **variant** sets the
shape + aiming model; the **fuel** sets color + light level + range + runtime. They compose.

### 4.1 Direct beam (spotlight)
- **Aiming:** look-directed — full look direction (yaw + pitch) from `getEyeLocation().getDirection()`.
- **Shape:** narrow & **long**. Raycast from the eyes to the first solid block.
- **Light:** a `minecraft:light` block placed in the air cell adjacent to the ray's hit point.
- **Shaft:** a line of **END_ROD** particles along the ray (renders cross-edition). Fuel color is a
  **Java-only** accent via optional colored DUST; never encode gameplay state in particle color
  (colored dust loses its color on Bedrock — see §7).
- **Smoothing:** the lit target lerps toward the new position over ~2–4 ticks so it does not jitter
  as the player glances around.

### 4.2 Glow pool
- **Aiming:** yaw-forward with **pitch flattened/clamped** (e.g. clamp pitch to a shallow band so
  the beam never points at the sky or straight down; it pools on the ground *ahead* of the player).
- **Shape:** wide & **short**. A pool of light a short fixed distance in front.
- **Light:** a `minecraft:light` block at the pool center; walking moves the pool.
- **Shaft:** minimal/no particle shaft — mostly the pool + ambient glow.

## 5. Fuels (v1 roster)

Each fuel is loaded via the crafting-grid refuel and becomes the **active profile** until charge
runs down. Variant × fuel compose (e.g. *Direct + Amethyst* = long tight spotlight; *Glow +
Glowstone* = bright wide floor pool).

| Fuel | Color | Reach | Light level | Runtime | Role |
|---|---|---|---|---|---|
| Coal / Charcoal | warm yellow | short | dim (~10) | short | starter — "just crafted it" |
| Glowstone Dust | white | long | bright (~15) | long | workhorse / premium white |
| Redstone (dust) | red | short–medium | dim (~9) | long | mood / low-light utility |
| Amethyst Shard | cool lilac-white | longest | bright, tightest cone | medium | spotlight (shines w/ Direct) |

Exact numeric values live in `config.yml` (see §8) and are tuned during runtime verification.

## 6. Light engine & safety

- **One light block per active flashlight**, placed only in **air/replaceable, non-occluding** cells.
  Updated each tick (or every 2 ticks if perf requires); the previous light block is removed before
  the new one is placed.
- **Spawn suppression:** the light is genuine, so wherever a bright-fuel beam lands is briefly too
  bright to spawn mobs. It is **transient** (moves with the player) — no permanent spawn-proofing
  exploit. Dim fuels (Redstone) sit below/near the spawn threshold by design.
- **Light level scales with fuel** (dim fuels place lower-level light blocks).
- **Fail-closed cleanup** — the light block MUST be removed on: toggle-off, charge empty, item moved
  out of hand / dropped, player death, logout, world change, chunk unload at the lit position, and
  plugin disable. Backed by a **self-populating placed-light index** (position → owner) that sweeps
  and removes orphaned light blocks next tick, in the spirit of tnt-library's `PlacedBombIndex`.
  Orphaned `minecraft:light` blocks are invisible and easy to leak; treat cleanup as a correctness
  requirement, not a nicety.

## 7. Cross-edition (Geyser / Bedrock)

Held item, light blocks, and particles all *reach* Bedrock via Geyser, but gate-1 research surfaced
real caveats. **No display entities** (brightness does not relay). Sources below.

- **Dynamic light on Bedrock is unreliable.** Geyser maps `minecraft:light` to Bedrock's
  `light_block_0..15`, but Geyser does not propagate server-driven dynamic lighting the way Java does —
  Bedrock computes lighting client-side, so the *moving* light block may not visibly brighten for a
  Bedrock player without a chunk relight/relog. Server-side function (spawn suppression) and the Java
  visual are unaffected. **v1 accepts this**: Bedrock reliably gets the item, the END_ROD beam, and the
  gameplay light — a Bedrock-visible-brightening improvement is deferred to fog.
  - Sources: GeyserMC/Geyser#3425, #2157 (dynamic light gap); #5070 / mappings blocks.json (light mapping).
- **Colored DUST loses color/size on Bedrock** → beam shaft uses **END_ROD**; DUST color is a Java-only
  accent. Sources: GeyserMC/Geyser#1937, #1157.
- **`RIGHT_CLICK_AIR` unreliable on Bedrock** → interaction handling covers both `RIGHT_CLICK_AIR` and
  `RIGHT_CLICK_BLOCK` and debounces double-fire. Sources: GeyserMC/Geyser#2346; Geyser FAQ (sneak state).
- **`setItemModel` invisible to Bedrock without an explicit Geyser custom-item mapping + Bedrock pack**
  (the `redstone-stuff` pattern already satisfies this). Sources: geysermc.org custom-items, Rainbow;
  GeyserMC/Geyser#5303.
- **Must be verified on Bedrock during Gate 4 / Gate 7a:** custom item model, sneak+right-click variant
  cycle (both interaction paths), crafting-grid refuel, END_ROD beam, durability gauge, and the
  documented light-visibility caveat.

## 8. Config, commands, permissions

- **`config.yml`** (tolerant reads — absent → fallback, invalid → warn, never throw, per the
  `<Feature>Defaults` convention): per-fuel `{lightLevel, reach, runtimeTicks, particleColor}`,
  beam update tick-rate, max range caps per variant, spawn-suppress master toggle, recipe toggles.
- **Commands:** `/flashlight give [player]`, `/flashlight refuel <fuel>` (op/testing),
  `/flashlight reload`.
- **Permissions:** `flashlight.use` (default true), `flashlight.craft` (default true),
  `flashlight.admin` (default op).

## 9. Crafting

- **Body theme: copper.** Copper casing + glass lens + redstone + a light source (exact 3×3 grid
  finalized during planning). Copper chosen for real-flashlight metal, the `copper-kingdom` sibling
  tie-in, and a **future oxidation-as-wear** hook.
- Fuels are consumed via the refuel recipe, not the body recipe.

## 10. Out of scope (v1) → fog for later versions

- Analog "twist-the-lens" focus (sneak + scroll, cancel hotbar change).
- Extra fuels: soul → cool blue, blaze → orange, prismarine crystals → underwater cyan.
- **Copper oxidation as visible wear** on the flashlight body.
- Off-hand / dual-wield support.
- Persistent light "painting" (leaving placed light behind).
- Separate battery/cell item (superseded by the built-in fuel meter).

## 11. Testing approach

Follows the ecosystem's contract-keeper TDD flow: **pure logic first, Bukkit-edge last.**

- **Pure-logic units (no Bukkit):** fuel-profile table lookup; charge drain/refuel math; aiming
  math (yaw-forward vector, pitch clamp, ray target selection given a raycast result); light-block
  position selection; variant cycle state machine.
- **Bukkit-edge tasks (last):** item creation/model key, interact listeners, crafting recipes,
  light-block placement/cleanup lifecycle, resource-pack delivery, Geyser mapping.

## 12. Open items to resolve during planning

- Exact `config.yml` numeric defaults per fuel (level/reach/runtime) — tune in runtime verification.
- Exact copper crafting grid layout.
- Base `Material` choice for the held item (must accept `setItemModel` and fire interact events
  reliably on Java + Bedrock).
- Light-block update cadence (every tick vs every 2 ticks) — decide against perf during Gate 7a.
