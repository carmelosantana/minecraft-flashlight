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
| `flashlight.use` | true | Toggling/using a flashlight (rechecked every beam tick; revoking it turns a lit flashlight off) |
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

- [x] Java 25/Paper 26.1.2 build 74 compile succeeds and `plugin.yml` uses `api-version: '26.1'`, matching the API compiled against (see `PLUGIN_LIFECYCLE.md` §4 — a lower value opts the JAR into Paper's `Commodore` bytecode rewrites).
- [x] Hard dependencies, soft dependencies, optional APIs, and load ordering were reviewed and declared.
- [x] Geyser/Floodgate/ViaVersion review covers Bedrock-safe input, UI, inventory, identity, and protocol behavior.

> Gate 4 — `minecraft-plugin-dev` ✅. Compiles Java 25 / Paper `26.1.2.build.74-stable` (`provided`);
> embedded `plugin.yml` uses `api-version: '26.1'` and declares **no** depend/softdepend (Geyser assets
> land in `onLoad()`; Floodgate reached reflectively via `isFloodgatePlayer`), verified by
> `PluginDescriptorTest`. Only compile dep is `paper-api` (provided) + junit (test).
> **Bedrock/Geyser review honored in code** (design §7): custom item = base `CARROT_ON_A_STICK` +
> `setItemModel(flashlight:flashlight)` backed by a Geyser custom-item mapping + a Bedrock `.mcpack`;
> interaction handles BOTH `RIGHT_CLICK_AIR` and `RIGHT_CLICK_BLOCK` with an `InteractDebounce`
> double-fire guard; the visible shaft is `END_ROD` (colour is a Java-only accent, never gameplay
> state); the dynamic-light-visibility caveat on Bedrock is documented (Known limitations). Runtime
> confirmation at gate 7a: Geyser logged `Registered … custom items` after reading the onLoad-installed
> mapping. **Client-rendered behavior (Java item model, Bedrock item/beam render, sneak-cycle and
> crafting-refuel as a player sees them) is NOT reachable headlessly — carried to gate 12.**

## 5. External services

- [x] External integrations are disabled by default or require explicit configuration and have bounded timeouts.
- [x] Ollama/Umami-style external endpoints are optional and failure-tolerant when applicable.
- [x] Endpoint failure cannot fail server/plugin startup, and diagnostics redact secrets.

> Gate 5 — `minecraft-plugin-dev` ✅. External services: **none**. No Ollama/Umami/HTTP or any outbound
> call was introduced (the only "delivery" is Adventure `sendResourcePacks` of a server-hosted pack,
> gated behind operator config and disabled by default when no url/sha1 is set — confirmed at runtime:
> `resource-pack.sha1 is not configured yet; pack delivery is disabled`). Trivially satisfied.

## 6. Tests and build

- [x] Unit tests cover separable logic, configuration, serialization, permissions, and failure paths where applicable.
- [x] `PluginDescriptorTest` parses `plugin.yml` and `config.yml` with SnakeYAML and asserts `name`, `main`, a `String`-typed `api-version`, a fully-substituted `version`, every command the code looks up, every permission the code checks, and the declared soft dependencies.
- [x] `mvn --batch-mode --no-transfer-progress clean verify` succeeds.
- [x] The shaded releasable JAR and embedded `plugin.yml` were inspected; `original-*` JARs are excluded.

> Gate 6 — `minecraft-plugin-dev` ✅. Built via TDD, **pure-logic units first** (fuel-profile table,
> charge math, aiming math incl. pitch clamp + target selection, light-cell selection, variant state
> machine, `RefuelMatch`, `PlacedLightIndex`/`BlockKey`/`LightPositionStore`/`InteractDebounce`), then
> the Bukkit-edge shells. **`mvn --batch-mode --no-transfer-progress clean verify` → `Tests run: 275,
> Failures: 0, Errors: 0, Skipped: 0`, BUILD SUCCESS.** `PluginDescriptorTest` parses the shipped
> `plugin.yml`/`config.yml` with SnakeYAML and asserts name/main/String-typed `api-version`/
> fully-substituted `version`/the `flashlight` command + `fl` alias/the three permissions/**no**
> declared dependencies. Shaded releasable JAR `flashlight-0.1.0.jar` inspected: embedded `plugin.yml`
> correct; carries the plugin classes + `pack/**` + `bedrock/**` + `geyser/flashlight.json` +
> `config.yml` + `pack-defaults.properties`; **no** server API shaded (paper/bukkit/kyori/snakeyaml are
> provided/test scope); `original-flashlight-0.1.0.jar` is the pre-shade intermediate and is excluded
> from the release set. No `herobrinesystems`; AGPL header on every source + test file.
> The whole-branch final review found two Important integration-seam issues (a no-op main-thread store
> flush on hotbar scroll; a fail-closed "unhold" gap for inventory-GUI/`/clear` removal) — both fixed
> (`f20ca99`) and re-verified green.

## 7. Matrix

> **Gate 7a (single-plugin runtime verification) — `minecraft-plugin-dev` ✅.** Booted a fresh,
> disposable Legendary Java/Geyser/Floodgate stack on the shared rig (`scripts/test-stack.sh up`) with
> the fixed shaded JAR (`f20ca99`). Evidence:
> - Paper **26.1.2** (protocol 775) reached `Done (15.142s)`; the Java port answered a real Minecraft
>   handshake; RCON `plugins` listed **all four green together — `Flashlight`, `floodgate`,
>   `Geyser-Spigot`, `ViaVersion`** (Flashlight `isEnabled()` true, `onEnable` did not throw).
> - Lifecycle logs clean, no ERROR/SEVERE/exception: `Loading … Flashlight v0.1.0` → INFO
>   `resource-pack.sha1 is not configured yet; pack delivery is disabled` → `Enabling …` →
>   `Flashlight enabled.`
> - **Commands/permissions/reload exercised over RCON** (no server-wide hot reload): `/flashlight`
>   (usage), `/flashlight reload` and `/fl reload` (`configuration reloaded`), `/flashlight give`
>   (console-needs-player), `give Notch` (not online), `refuel coal` (player-only), `refuel bogusfuel`
>   and `refuel` (Unknown, listing the **live** roster `coal, glowstone_dust, redstone,
>   amethyst_shard` — confirms the command reads live config, not defaults), `bogus` (unknown
>   subcommand). Every path returned a graceful message; no exceptions.
> - **Geyser onLoad asset install verified in-container:** `plugins/Geyser-Spigot/custom_mappings/
>   flashlight.json` (+ `.sha256` sidecar) and `plugins/Geyser-Spigot/packs/flashlight-0.1.0.mcpack`
>   were written before Geyser enabled; Geyser logged `Registered … custom items` after reading the
>   mapping (base `minecraft:carrot_on_a_stick` → model `flashlight:flashlight`). Stack torn down and
>   slot released cleanly (`down` exit 0).
>
> **Behaviors gate 7a could NOT reach (carried to gate 12 as the play-test obligation):** event- and
> item-driven behavior needs a real player or the RCON test-harness plugin (which does not yet exist),
> so these went unexercised — right-click toggle on/off, sneak+right-click variant cycle (both
> air/block paths, debounced), the moving `minecraft:light` block + genuine light level and spawn
> suppression, dim-fuel-below-threshold, the `END_ROD` beam, the durability/charge gauge + action bar,
> crafting-grid refuel of each of the four fuels, and light removal on each cleanup trigger
> (toggle-off, empty, unhold via hotbar/off-hand/drop/**inventory-GUI or `/clear`**, death, quit,
> world-change) plus the startup crash-sweep and clean-disable zero-orphan guarantee. **Client-rendered
> output** (Java custom item model, Bedrock item + beam render, action-bar text, and the documented
> Bedrock dynamic-light-visibility caveat) cannot be proven headlessly at all.
>
> The five boxes below are the **full-roster integration matrix (gate 7b)** — out-of-band, triggered by
> an updater-manifest or Paper/Geyser/Floodgate/ViaVersion version bump, **not** required for this
> plugin's release.

- [x] Fresh-volume [Legendary Java Minecraft Geyser Floodgate stack](https://github.com/TheRemote/Legendary-Java-Minecraft-Geyser-Floodgate) test covers every updater-managed plugin.
- [x] Each updater-managed plugin's manifest `enabled` value, default state, and expected fresh-volume behavior are recorded separately.
- [x] Paper, Geyser, Floodgate, and ViaVersion start successfully together.
- [x] Affected commands, permissions, persistence, and configuration reload were exercised over RCON with no server-wide hot reload.
- [x] Ollama and Umami unavailable-endpoint tests keep the server and plugins available when applicable.

> Gate 7b — `minecraft-plugin-matrix` ✅ (out-of-band; triggered by this plugin's own updater
> enrollment, roster 22 → 23). Booted a fresh-volume disposable Legendary stack via
> `xpfarm-test-stack matrix up --from-releases`, installing all 23 updater-managed plugins from their
> published releases. **`MATRIX PASSED: 23/23 expectation(s) met`** — every plugin `PRESENT` (all 23
> are `enabled`/default, no pins, so each was expected to install and enable, and each did). Paper
> **26.1.2** (protocol 775) `Done (39.125s)`, Java handshake verified, server-announced plugin count
> cross-checked. RCON `plugins` listed **26 green**: the 23 roster plugins + `Geyser-Spigot`,
> `floodgate`, `ViaVersion` — the whole cross-play stack started together (Geyser on UDP 19200).
> Flashlight: clean `Loading → Enabling → Flashlight enabled.`, no error. **Negative path:** Ollama and
> Umami enabled with their integrations disabled-by-default (no network clients started) — server and
> plugins stayed up. No secret appeared in any log line. The only stack exception was a benign
> `WorldGuard` soft-dependency probe from MagicCarpet (WorldGuard absent on the bare stack; it degraded
> and stayed green) — unrelated to Flashlight. Production `play.xpfarm.org` reachability confirmed
> read-only: Java `25565` TCP open, Bedrock `19132/udp` reachable. Stack torn down, slot released
> (`down` exit 0). **Not performed:** a real Java/Bedrock client *join* to the disposable stack (no
> headless client harness) — that remains the gate-12 play-test obligation on `play.xpfarm.org`.
> Recording the full-roster result in the other 22 plugins' checklists and in `CURRENT_STATE.md` is a
> `minecraft-plugin-handoff` (gate 12) action, out of this session's flashlight scope.

## 8. CI/CD

- [x] Identical standard plugin Actions workflow is installed with the required triggers, Temurin 25 build, artifact, checksum, and release behavior.
- [x] Successful main Actions run is recorded before tagging.
- [x] Workflow permissions contain no broader access than the documented contract.

> Gate 8a — `minecraft-plugin-scaffold` ✅. `.github/workflows/build.yml` matches `GITHUB_ACTIONS.md`:
> triggers (push main, `v*` tags, PR→main, `workflow_dispatch`); `permissions: contents: write` only;
> `actions/checkout@v7`; `actions/setup-java@v5` Temurin 25 + maven cache;
> `mvn --batch-mode --no-transfer-progress clean verify`; bare-filename `SHA256SUMS.txt` generated
> from inside `target/` excluding `original-*`; `upload-artifact@v7`; `v*`-tag release via
> `gh release view`/`create` + `--clobber` upload of the releasable JAR(s) + `SHA256SUMS.txt`.
> The "successful main Actions run" box stays unchecked — it is `minecraft-plugin-release`'s (gate 8b)
> to tick after inspecting the run this push triggered.
>
> Gate 8b — `minecraft-plugin-release` ✅. Main-branch run for the merge commit `8c0a993`
> ("Merge Flashlight v1 implementation (gates 4-6, 7a)") is `completed / success`
> (run `33220511361`, 28s) — verified green and completed (not in-flight) before tagging.

## 9. Release

- [x] Semantic version matches the POM, plugin metadata, and `v<version>` tag.
- [x] Successful tag Actions run and GitHub release are recorded.
- [x] Release contains exactly one updater-matching JAR plus `SHA256SUMS.txt` and no `original-*` JAR.
- [x] Downloaded release assets pass `sha256sum --check SHA256SUMS.txt`.

> Gate 9 — `minecraft-plugin-release` ✅. Version `0.1.0` matches POM `<version>` and the filtered
> embedded `plugin.yml`; annotated tag `v0.1.0` on `8c0a993`. Tag run `33221029765` `completed /
> success` (20s); release published by `github-actions[bot]` (draft=false, prerelease=false):
> https://github.com/carmelosantana/minecraft-flashlight/releases/tag/v0.1.0 — assets exactly
> `flashlight-0.1.0.jar` + `SHA256SUMS.txt` (one updater-matching JAR, no `original-*`);
> `sha256sum --check` → `flashlight-0.1.0.jar: OK`.
>
> **v0.1.1 patch release (2026-08-29) — Java play-test fixes + resource-pack publishing.** Version
> `0.1.1` matches POM, filtered `plugin.yml`, and `bedrock/manifest.json`; annotated tag `v0.1.1` on
> `66a0f3f`. Main run `33276609202` green (with the new PackSquash pack-publishing steps); tag run
> `33276660032` `completed / success`, release published non-draft/non-prerelease:
> https://github.com/carmelosantana/minecraft-flashlight/releases/tag/v0.1.1 — assets
> `flashlight-0.1.1.jar` + `SHA256SUMS.txt` + `flashlight-pack-0.1.1.zip` + `.zip.sha1`;
> `sha256sum --check` → `flashlight-0.1.1.jar: OK`. Pack integrity verified end-to-end: pack bytes
> SHA-1 `7ee983c503bf906c33990cd7463c4ebf4d87ac7f` == the `.sha1` sidecar == the `pack.sha1` baked into
> the shipped JAR, whose baked `pack.url` points at the v0.1.1 pack asset — so Java clients now receive
> the `flashlight:flashlight` model instead of the missing-model cube. Updater entry is unpinned and
> its `^flashlight-[0-9].*\.jar$` regex matches `flashlight-0.1.1.jar` while excluding the pack zip, so
> v0.1.1 auto-picks-up on the next server recreation with no manifest change.

## 10. Updater

- [x] Updater manifest/tests cover repository, destination, anchored asset regex, legacy globs, enabled state, and optional pin.
- [x] Fresh install, upgrade, no-op, legacy archival, endpoint failure, and checksum failure behaviors pass.
- [x] Updater dry-run uses a disposable directory and never a production plugin directory.
- [x] Failure retains the installed JAR and default fail-open behavior permits Minecraft startup.

> Gate 10 — `minecraft-plugin-updater` ✅. Enrolled in `carmelosantana/minecraft-plugin-updater`
> `plugins.json` (commit `2e4a33e`, roster 22 → 23): `repo carmelosantana/minecraft-flashlight`,
> `destination flashlight.jar` (unique), anchored `asset_regex ^flashlight-[0-9].*\.jar$`,
> `legacy_globs ["flashlight-[0-9]*.jar"]`, `enabled` (default, no `pin`). `python3 -m json.tool`
> valid; **11 updater unit tests pass** (install/no-op/backup/legacy-archival/checksum). Behaviors
> exercised against **disposable `/tmp` sandboxes only** (never `/minecraft`): dry-run over the full
> manifest → `Flashlight: would install v0.1.0` (anchored regex selected exactly one JAR, checksum
> verified, no collision with the other 22); a sandboxed real install → `installed v0.1.0; archived
> legacy JARs: flashlight-0.0.9.jar`; repeat → `already current (v0.1.0)`. Replacement, checksum-
> failure-preserves-installed-JAR, and endpoint/download fail-open are covered by the unit suite.

## 11. Deployment

Not a gate. Deployment is updater pickup: a verified release plus a correct manifest entry is all
this lifecycle owes. Leaving this section entirely unticked is the normal resting state and blocks
nothing — not release, not enrolment, not handoff.

- [x] Enrolment confirmed live and correct: release sound, manifest entry on `origin/main`, gate 10 genuinely completed.
- [ ] Deployment evidence recorded, if and only if an operator relayed some. Otherwise note "enrolled, not known to be deployed" and leave unticked.

> `xpfarm-plugin-deploy` (not a gate) — **enrolled and ready for pickup, not known to be deployed.**
> Confirmed: release `v0.1.0` sound (non-draft/non-prerelease, `flashlight-0.1.0.jar` + `SHA256SUMS.txt`,
> checksum OK); manifest entry live on `carmelosantana/minecraft-plugin-updater@origin/main` (`2e4a33e`,
> clean checkout) with the right destination, anchored regex, no pin, enabled by default; gate 10
> genuinely completed (§10 ticked, dry-run + sandbox behaviors run). **This toolkit does not perform
> deployments** — the production server installs enrolled plugins via the updater on its next
> recreation, which is the operator's action and not visible from here. No operator deployment evidence
> has been relayed, so the second box stays unchecked. A client play-test on `play.xpfarm.org` is a
> gate-12 obligation (owner/date recorded there), optional and non-blocking.

## 12. Handoff

- [ ] Current-state documentation refreshed with release, CI, updater, deployment, and local pending state.
- [ ] Known limitations, skipped checks, configuration or migration notes, rollback guidance, and follow-up owner are recorded.
- [ ] Evidence distinguishes source commit, published tag/release, updater state, and deployed state without exposing secrets.
- [ ] Client play-test obligation recorded with a named owner and a target date: `Carmelo Santana` / `<date TBD at release>`.
- [ ] Client play-test outcome recorded once performed, covering Java join, Bedrock join, and any form, inventory, or rendered item behavior this plugin introduces. Leave unchecked with the owner and date above until the team has run it; an unchecked box here does not block a release, but an unrecorded obligation is a gate 12 failure.
- [ ] Public deployment reachability confirmed during that pass: `play.xpfarm.org` reaches the intended Java and Bedrock entry points.

> **Java play-test findings (2026-08-29, Carmelo on `play.xpfarm.org` running v0.1.0) → fixed in v0.1.1:**
> 1. **Particle beam too harsh / view-blocking.** The dense shaft filled the holder's own view so nothing past
>    it was visible. Fixed: `BeamEngine.drawShaft` rewritten to draw a sparse fuel-coloured `DUST` line starting
>    `beam.shaft.start` blocks from the eye at `beam.shaft.spacing` intervals, plus one `END_ROD` landing marker;
>    new operator knobs `beam.shaft.{start,spacing,dust-size}` in `config.yml`/`BeamSettings` (defaults 1.5 / 1.25 / 0.9).
> 2. **No colour glow changes on Java.** Same rewrite: the shaft now uses `Particle.DUST` tinted from the active
>    fuel's `particle-color`, so coal/glowstone/redstone/amethyst are visibly distinct on Java (Bedrock keeps the
>    shape via `END_ROD`, colour lost in Geyser translation as documented).
> 3. **Flashlight rendered as the missing-model black/purple cube on Java.** Root cause was NOT the item code:
>    v0.1.0's `build.yml` was the standard workflow with **no** pack-publishing steps, so the release shipped no
>    `flashlight-pack-*.zip` and `pack.sha1` stayed empty → the plugin logged "pack delivery disabled" → the Java
>    client never received the `flashlight:flashlight` model. Fixed by porting the PackSquash pack-publishing steps
>    into `build.yml` (+ `packsquash-options.toml`): CI now optimises the pack, hashes it, bakes the SHA-1 into the
>    JAR via `-Dflashlight.pack.sha1`, and publishes `flashlight-pack-<version>.zip` + `.sha1` as release assets.
>    Requires a re-release (v0.1.1) for the pack to ship and auto-deliver; updater picks up latest automatically.

## Release log — v0.2.0 (2026-12-13, Paper 26.3 security and CPU pass)

- **Scope.** Retarget to Paper 26.3 (paper-api `26.3.build.273-stable`, `api-version: '26.3'`;
  26.1.2 unsupported since 2026-07-26), fixes from the Codex Sol 5.6 / Daybreak Blue security
  review (see this repo's commit log), and workflow actions pinned to commit SHAs.
- **Gate 6.** `mvn clean verify` on Java 25.0.3: Tests run: 287, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS.
- **Gate 7a/7b.** Full-roster `xpfarm-test-stack matrix up --from-local` on Paper 26.3
  (protocol 777): 23/23 PRESENT, no plugin errors in the boot log. Idle and synthetic-load
  JFR profiles via `tools/xpfarm-cpu-profile`; tick time 0.1 ms. No client join was performed.
- **Gate 8b/9.** Main run `49171304594` completed/success; tag run
  `49171491518` completed/success; assets are exactly one JAR plus `SHA256SUMS.txt`, no
  `original-*`; `sha256sum --check`: `flashlight-0.2.0.jar: OK`.
- **Published as a prerelease on purpose.** Production reported Paper 26.2 on 2026-12-13, and a
  26.3 `api-version` will not load there. The updater follows the latest *stable* release, so
  production keeps the previous version until the operator moves the server to 26.3 and the
  release is flipped with `gh release edit v0.2.0 --prerelease=false --latest`.
