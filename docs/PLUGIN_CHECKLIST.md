# New or Edited Plugin Checklist

Copy this file for one plugin and replace every `<...>` field. Leave an unchecked box with a short explanation when a gate is not complete; do not silently remove inapplicable checks.

- Plugin name: `Flashlight`
- Slug: `flashlight`
- Repository: `carmelosantana/minecraft-flashlight`
- Owner: `Carmelo Santana`
- Target version: `0.1.0`
- Paper version: `26.1.2 build 74`
- Java version: `25`
- Updater destination: `flashlight.jar`
- External services: `none`
- Status: `active`
- Autonomy: `autonomous`

<!--
Naming chain (established here; scaffold/dev must not rename any link):
  slug            = flashlight
  repository      = carmelosantana/minecraft-flashlight
  Maven artifactId= flashlight   (group: org.xpfarm)
  releasable JAR  = flashlight-<version>.jar (shaded; original-*.jar excluded)
  updater dest    = flashlight.jar
  plugin.yml name = Flashlight
  item_model key  = flashlight:flashlight
Autonomy note: user granted autonomous push authorization for the whole pipeline at gate 1.
  Execution intended via /sdd (opus implementer + reviewer) from a fresh chip once planning is complete.
Design spec: docs/superpowers/specs/2026-08-28-flashlight-design.md
-->

## 1. Scope

- [x] Status is explicitly recorded as active, experimental, or excluded.
- [x] Purpose, commands, events, permissions, configuration, persistence, and acceptance checks are defined.
- [x] Known limitations and any intentionally withheld gates are recorded.

### Player-facing purpose

A craftable, durable **copper-bodied flashlight** that emits real, directional light so players
can light their way without placing torches. It is **hybrid**: a moving `minecraft:light` block
provides genuine illumination (and briefly suppresses mob spawns where the beam lands) while a
particle beam draws the visible shaft. The **fuel** loaded into it sets the beam's color, brightness,
range, and runtime; the flashlight stores charge internally (shown as its durability bar).

### Commands

| Command | Args | Who | Purpose |
|---|---|---|---|
| `/flashlight give` | `[player]` | `flashlight.admin` | Issue a flashlight item |
| `/flashlight refuel` | `<fuel>` | `flashlight.admin` | Testing/ops: top up charge and set the active fuel profile |
| `/flashlight reload` | — | `flashlight.admin` | Reload `config.yml` |

Alias: `/fl`.

### Events (Paper/Bukkit)

- `PlayerInteractEvent` — right-click (toggle on/off); sneak + right-click (cycle variant). **Must
  handle both `RIGHT_CLICK_AIR` and `RIGHT_CLICK_BLOCK`** and debounce double-fire, because Bedrock
  right-click-air is unreliable through Geyser (see Known limitations).
- `PrepareItemCraftEvent` / `CraftItemEvent` — crafting-grid refuel (flashlight + fuel → refueled
  flashlight with that fuel's profile) and the flashlight body recipe.
- Player lifecycle: `PlayerQuitEvent`, `PlayerDeathEvent`, `PlayerItemHeldEvent`,
  `PlayerSwapHandItemsEvent`, `PlayerDropItemEvent`, `EntityPickupItemEvent`, world-change — all as
  **cleanup triggers** so an active beam's light block is removed when the flashlight leaves the hand.
- Resource-pack delivery events (per the `redstone-stuff` delivery pattern).
- A repeating scheduler task (not an event) drives the per-tick beam update while any flashlight is ON.

### Permissions

| Node | Default | Gates |
|---|---|---|
| `flashlight.use` | true | Toggling/using a flashlight |
| `flashlight.craft` | true | Crafting the flashlight and refueling |
| `flashlight.admin` | op | `/flashlight` command and its subcommands |

### Configuration (`config.yml`)

Tolerant reads (absent → fallback, invalid → warn, never throw), per the `<Feature>Defaults` convention.

- `beam.update-ticks` (int, default 1) — beam/light-block refresh cadence.
- `beam.smoothing-ticks` (int, default 3) — direct-beam target lerp window.
- `beam.max-range.direct` (int blocks), `beam.max-range.glow` (int blocks) — per-variant caps.
- `light.spawn-suppress` (bool, default true) — master toggle for real spawn-suppressing light.
- `fuels.<fuel>` map, each: `light-level` (0–15), `reach` (blocks), `runtime-ticks` (int),
  `particle-color` (Java-only hint). Fuels: `coal` (accepts coal + charcoal), `glowstone_dust`,
  `redstone`, `amethyst_shard`.
- `recipe.enabled` (bool, default true).

### Persistence

- **PDC on the item stack** (`PersistentDataContainer`): active fuel id, current charge, on/off
  state, active variant (direct/glow). No database, no flat-file state.
- Charge is also mirrored to the item's **durability/damage** value for the visible gauge.
- Transient runtime map (in memory): player → placed light-block position(s), for fail-closed cleanup
  (self-populating index in the spirit of tnt-library's `PlacedBombIndex`). Not persisted across restart;
  a startup sweep clears any orphaned plugin-owned light blocks.

### Dependencies

- Hard: none.
- Soft (declared): **none** — follows the `redstone-stuff` pattern. A `softdepend` on Geyser would
  only constrain *enable* order (the wrong phase): Geyser reads its `custom_mappings` during its own
  `onEnable`, so the plugin writes Geyser assets in `onLoad()` (which Paper runs for every plugin
  before any `onEnable`), landing them before Geyser initialises regardless of load order. Floodgate
  is reached **reflectively** for a single `isBedrockPlayer` boolean, so it is not declared either.
- Load order: none required.
- Geyser/Floodgate are runtime-optional; the plugin functions on a Java-only server.

### External integrations

`none`. No Ollama, no Umami, no outside HTTP. (Gate 5 is therefore trivially satisfied.)

### Acceptance checks

1. Crafting the copper recipe yields a Flashlight item with the custom `flashlight:flashlight` model
   on Java (and, with the Geyser mapping + Bedrock pack, on Bedrock).
2. Right-click toggles the beam ON/OFF; fuel/charge drains only while ON; at 0 charge it will not
   toggle on until refueled.
3. Sneak + right-click cycles Direct ↔ Glow; the aiming/shape differs per the design (Direct =
   look-directed narrow/long; Glow = yaw-forward pitch-flattened wide/short).
4. Refueling via the crafting grid tops up charge and sets the active fuel profile; each of the four
   fuels produces its distinct color/level/reach/runtime (color visible on Java).
5. While ON with a bright fuel, the lit spot raises the **server** light level and suppresses mob
   spawns there (verified server-side / on Java); dim fuels stay below the spawn threshold.
6. The placed light block is removed on every cleanup trigger (toggle-off, empty, unhold, drop,
   death, quit, world-change, disable); a startup sweep leaves no orphaned plugin light blocks.
7. Durability bar tracks charge and the action bar shows `<Fuel> · <percent>%` on toggle/refuel.

### Known limitations (v1)

**Bedrock/Geyser caveats (from gate-1 research — sources in the design spec):**
- **Dynamic light on Bedrock is unreliable.** Geyser maps `minecraft:light`, but does not propagate
  server-driven dynamic lighting the way Java does — Bedrock computes light client-side, so the moving
  light block may not *visibly* brighten for Bedrock players without a chunk relight/relog. The
  functional/server-side light (spawn suppression) and the Java visual are unaffected. Bedrock players
  reliably get: the custom item, the particle beam, and the gameplay light — but not a guaranteed
  visible brightening. Acceptable for v1; a Bedrock-visible-light improvement is deferred.
- **Colored dust loses color on Bedrock.** The visible beam shaft therefore uses **END_ROD** (renders
  cross-edition); fuel color is a **Java-only** accent (optional colored DUST). No gameplay state is
  encoded in particle color.
- **`RIGHT_CLICK_AIR` is unreliable on Bedrock.** Interaction handling covers both air and block
  right-click paths and debounces double-fire.
- **`setItemModel` is invisible to Bedrock without an explicit Geyser custom-item mapping + Bedrock
  resource pack** (same requirement the `redstone-stuff` pattern already satisfies).

**Deliberately out of scope in v1 (fog for later):**
- Analog "twist-the-lens" focus (sneak + scroll). Focus is fixed per variant in v1.
- Extra fuels: soul → blue, blaze → orange, prismarine crystals → underwater cyan.
- Copper oxidation as visible wear on the flashlight body.
- Off-hand / dual-wield support.
- Persistent light "painting" (leaving placed light behind).
- Separate battery/cell item (superseded by the built-in fuel meter).

**Withheld gates:** none. Status is **active**; the plugin runs every gate.

## 2. Repository

- [x] Repository is `carmelosantana/minecraft-flashlight` with an SSH `origin` and `main` branch.
- [x] Existing user-owned worktree changes were identified and preserved.
- [x] No `herobrinesystems` references remain in source, metadata, workflows, remotes, or documentation.

> Gate 2 — `minecraft-plugin-scaffold` ✅. Repository created and pushed:
> https://github.com/carmelosantana/minecraft-flashlight —
> `origin git@github.com:carmelosantana/minecraft-flashlight.git`, branch `main` tracking `origin/main`.
> The working dir was a fresh, empty folder (no pre-existing user worktree changes to preserve).
> herobrinesystems scan clean: the only match is this checklist's own §3 verification-item wording,
> not a source/metadata/workflow/remote reference.

## 3. Metadata

- [x] AGPL-3.0-or-later `LICENSE` and Maven license metadata are present and consistent.
- [x] `https://xpfarm.org` metadata and Carmelo Santana author metadata are present.
- [x] `play.xpfarm.org` is recorded as the public Minecraft server hostname where server identity is documented.
- [x] New work uses the `org.xpfarm` Maven group, or an existing-coordinate compatibility decision is documented.
- [x] Repository slug, artifact, releasable JAR, updater destination, and `plugin.yml` names are consistent.
- [x] No secrets committed in source, defaults, tests, logs, history, or documentation.

> Gate 3 — `minecraft-plugin-scaffold` ✅. `LICENSE` = full AGPL-3.0 text; POM `<licenses>` names
> "GNU Affero General Public License v3.0 or later" (consistent). `<url>https://xpfarm.org</url>` +
> `<developer>Carmelo Santana</developer>` in POM; `website: https://xpfarm.org` + `author` in
> plugin.yml. `play.xpfarm.org` documented in README (Java 25565 / Bedrock 19132). Maven group
> `org.xpfarm` (new coordinates, no carve-out). Name consistency verified: `<artifactId>flashlight`
> ↔ `name: Flashlight` ↔ slug `flashlight` ↔ updater dest `flashlight.jar` ↔ JAR `flashlight-0.1.0.jar`.
> No secrets committed (no tokens/endpoints/credentials in any file).

## 4. Compatibility

- [ ] Java 25/Paper 26.1.2 build 74 compile succeeds and `plugin.yml` uses `api-version: '26.1'`, matching the API compiled against (see `PLUGIN_LIFECYCLE.md` §4 — a lower value opts the JAR into Paper's `Commodore` bytecode rewrites).
- [ ] Hard dependencies, soft dependencies, optional APIs, and load ordering were reviewed and declared.
- [ ] Geyser/Floodgate/ViaVersion review covers Bedrock-safe input, UI, inventory, identity, and protocol behavior.

> Gate 4 must verify on Bedrock: custom item model, sneak+right-click cycle (both air/block paths),
> crafting-grid refuel, END_ROD beam rendering, and the documented dynamic-light-visibility caveat.

## 5. External services

- [ ] External integrations are disabled by default or require explicit configuration and have bounded timeouts.
- [ ] Ollama/Umami-style external endpoints are optional and failure-tolerant when applicable.
- [ ] Endpoint failure cannot fail server/plugin startup, and diagnostics redact secrets.

> External services: **none**. Gate 5 is trivially satisfied; no outbound calls exist.

## 6. Tests and build

- [ ] Unit tests cover separable logic, configuration, serialization, permissions, and failure paths where applicable.
- [ ] `PluginDescriptorTest` parses `plugin.yml` and `config.yml` with SnakeYAML and asserts `name`, `main`, a `String`-typed `api-version`, a fully-substituted `version`, every command the code looks up, every permission the code checks, and the declared soft dependencies.
- [ ] `mvn --batch-mode --no-transfer-progress clean verify` succeeds.
- [ ] The shaded releasable JAR and embedded `plugin.yml` were inspected; `original-*` JARs are excluded.

> Pure-logic units first (fuel-profile table, charge drain/refuel math, aiming math incl. pitch clamp
> and ray target selection, light-block position selection, variant state machine); Bukkit-edge last.

## 7. Matrix

- [ ] Fresh-volume [Legendary Java Minecraft Geyser Floodgate stack](https://github.com/TheRemote/Legendary-Java-Minecraft-Geyser-Floodgate) test covers every updater-managed plugin.
- [ ] Each updater-managed plugin's manifest `enabled` value, default state, and expected fresh-volume behavior are recorded separately.
- [ ] Paper, Geyser, Floodgate, and ViaVersion start successfully together.
- [ ] Affected commands, permissions, persistence, and configuration reload were exercised over RCON with no server-wide hot reload.
- [ ] Ollama and Umami unavailable-endpoint tests keep the server and plugins available when applicable.

## 8. CI/CD

- [x] Identical standard plugin Actions workflow is installed with the required triggers, Temurin 25 build, artifact, checksum, and release behavior.
- [ ] Successful main Actions run is recorded before tagging.
- [x] Workflow permissions contain no broader access than the documented contract.

> Gate 8a — `minecraft-plugin-scaffold` ✅. `.github/workflows/build.yml` matches `GITHUB_ACTIONS.md`:
> triggers (push main, `v*` tags, PR→main, `workflow_dispatch`); `permissions: contents: write` only;
> `actions/checkout@v7`; `actions/setup-java@v5` Temurin 25 + maven cache;
> `mvn --batch-mode --no-transfer-progress clean verify`; bare-filename `SHA256SUMS.txt` generated
> from inside `target/` excluding `original-*`; `upload-artifact@v7`; `v*`-tag release via
> `gh release view`/`create` + `--clobber` upload of the releasable JAR(s) + `SHA256SUMS.txt`.
> The "successful main Actions run" box stays unchecked — it is `minecraft-plugin-release`'s (gate 8b)
> to tick after inspecting the run this push triggered.

## 9. Release

- [ ] Semantic version matches the POM, plugin metadata, and `v<version>` tag.
- [ ] Successful tag Actions run and GitHub release are recorded.
- [ ] Release contains exactly one updater-matching JAR plus `SHA256SUMS.txt` and no `original-*` JAR.
- [ ] Downloaded release assets pass `sha256sum --check SHA256SUMS.txt`.

## 10. Updater

- [ ] Updater manifest/tests cover repository, destination, anchored asset regex, legacy globs, enabled state, and optional pin.
- [ ] Fresh install, upgrade, no-op, legacy archival, endpoint failure, and checksum failure behaviors pass.
- [ ] Updater dry-run uses a disposable directory and never a production plugin directory.
- [ ] Failure retains the installed JAR and default fail-open behavior permits Minecraft startup.

## 11. Deployment

Not a gate. Deployment is updater pickup: a verified release plus a correct manifest entry is all
this lifecycle owes. Leaving this section entirely unticked is the normal resting state and blocks
nothing — not release, not enrolment, not handoff.

- [ ] Enrolment confirmed live and correct: release sound, manifest entry on `origin/main`, gate 10 genuinely completed.
- [ ] Deployment evidence recorded, if and only if an operator relayed some. Otherwise note "enrolled, not known to be deployed" and leave unticked.

## 12. Handoff

- [ ] Current-state documentation refreshed with release, CI, updater, deployment, and local pending state.
- [ ] Known limitations, skipped checks, configuration or migration notes, rollback guidance, and follow-up owner are recorded.
- [ ] Evidence distinguishes source commit, published tag/release, updater state, and deployed state without exposing secrets.
- [ ] Client play-test obligation recorded with a named owner and a target date: `Carmelo Santana` / `<date TBD at release>`.
- [ ] Client play-test outcome recorded once performed, covering Java join, Bedrock join, and any form, inventory, or rendered item behavior this plugin introduces. Leave unchecked with the owner and date above until the team has run it; an unchecked box here does not block a release, but an unrecorded obligation is a gate 12 failure.
- [ ] Public deployment reachability confirmed during that pass: `play.xpfarm.org` reaches the intended Java and Bedrock entry points.
