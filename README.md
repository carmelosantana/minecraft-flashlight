# Flashlight

A craftable **copper flashlight** for [xpfarm.org](https://xpfarm.org) that emits **real,
directional light** — so you can light your way without placing a single torch. It works on **both**
Java and Bedrock clients.

Join the server at **`play.xpfarm.org`** — Java on port `25565`, Bedrock on `19132`.

## How it works

The flashlight is **hybrid**: a moving `minecraft:light` block does the actual illuminating (and
briefly suppresses mob spawns where the beam lands), while a particle beam draws the visible shaft.
The **fuel** you load sets the beam's colour, brightness, reach, and runtime.

| Input | Action |
|---|---|
| Right-click | Toggle the beam on / off (fuel drains only while on) |
| Sneak + right-click | Cycle the beam variant: **Direct** (look-directed spotlight) ↔ **Glow** (wide pool ahead of you) |
| Crafting grid: flashlight + fuel | Refuel — tops up charge and sets the active fuel profile |

### Fuels (v1)

| Fuel | Beam |
|---|---|
| Coal / Charcoal | dim warm, short range — the starter fuel |
| Glowstone Dust | bright white, long range — the workhorse |
| Redstone | dim red, atmospheric, long runtime |
| Amethyst Shard | tight cool-white, longest range — a real spotlight (best with Direct) |

Charge is shown on the item's durability bar, with an action-bar readout (`Glowstone · 62%`) when you
toggle it on or refuel.

## Editions

Like the other xpfarm custom-item plugins, one item definition drives both editions: the
`minecraft:item_model` data component on Java, and a Geyser mapping + Bedrock resource pack on
Bedrock. A note on Bedrock: the beam and its gameplay light work, but because Geyser does not
propagate server-driven dynamic lighting the way Java does, the *visible* brightening from the moving
light block is not guaranteed for Bedrock players in v1. See
[`docs/superpowers/specs/2026-08-28-flashlight-design.md`](docs/superpowers/specs/2026-08-28-flashlight-design.md).

## Status

v0.1.0 — in development. This repository is scaffolded (gates 2–3); the item, beam engine, and
Bedrock assets are implemented at gate 6. See [`docs/PLUGIN_CHECKLIST.md`](docs/PLUGIN_CHECKLIST.md).

## Building

```bash
mvn --batch-mode --no-transfer-progress clean verify
```

Requires JDK 25. Builds against Paper `26.1.2` (`api-version: '26.1'`).

## License

[GNU Affero General Public License v3.0 or later](LICENSE). Copyright © 2026 Carmelo Santana.
