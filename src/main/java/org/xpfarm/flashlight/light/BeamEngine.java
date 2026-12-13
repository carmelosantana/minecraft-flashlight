/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.light;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.xpfarm.flashlight.beam.AimingMath;
import org.xpfarm.flashlight.beam.BeamSmoother;
import org.xpfarm.flashlight.beam.BlockPos;
import org.xpfarm.flashlight.beam.LightCellSelector;
import org.xpfarm.flashlight.beam.Variant;
import org.xpfarm.flashlight.beam.Vec3;
import org.xpfarm.flashlight.config.BeamSettings;
import org.xpfarm.flashlight.config.FlashlightConfig;
import org.xpfarm.flashlight.fuel.FuelProfile;
import org.xpfarm.flashlight.item.FlashlightItem;
import org.xpfarm.flashlight.item.FlashlightState;

/**
 * The live-server tick loop that turns each held, ON flashlight into a real {@code minecraft:light}
 * block and a visible beam. A thin shell: <em>every</em> decision (aim, easing, cell choice, drain)
 * is delegated to the pure, unit-tested units in {@code beam}/{@code power}/{@code item}, so this
 * class carries only the Bukkit bridging that cannot run headless and is verified at gate 7a.
 *
 * <h2>What it does each period</h2>
 *
 * <p>On a repeating scheduler task whose period is {@link BeamSettings#updateTicks()}, for every
 * tracked player holding an ON flashlight in the main hand (and still permitted {@code
 * flashlight.use}) it: resolves the fuel; aims via {@link
 * AimingMath}; raytraces solids to find the terminal point; eases it with {@link BeamSmoother}
 * (direct only -- glow snaps); picks the air cell with {@link LightCellSelector}; places/moves the
 * light block (when {@code light.spawn-suppress} is on); draws an {@code END_ROD} shaft; drains the
 * charge and refreshes the durability bar. An empty or unfuelled flashlight is forced off and its
 * light cleaned up.
 *
 * <h2>Idle cost</h2>
 *
 * <p>The tick walks a set of tracked holders, not every online player, and returns at once when no
 * flashlight is lit, no light is placed and nothing is pending (see {@link BeamTickPolicy}). A light
 * whose cell and level are unchanged is left in place rather than rewritten each period. A slow
 * discovery scan (about once a second) catches an ON flashlight that reached a hand without an event.
 *
 * <h2>Fail-closed light lifecycle</h2>
 *
 * <p>Placed cells are mirrored in {@link PlacedLightIndex} (one per owner) and, throttled, to {@link
 * LightPositionStore} so a hard crash can be swept on the next start. A physical {@code LIGHT} block
 * is cleared only when no <em>other</em> owner still claims that cell (two beams can land on the same
 * cell), which is exactly the shared-cell guard {@code PlacedLightIndex.remove} enforces on the
 * index side.
 *
 * <h2>Threading</h2>
 *
 * <p>Everything here runs on the server main thread (Bukkit block and particle calls require it), so
 * the transient per-owner maps need no synchronization.
 */
public final class BeamEngine {

    /** How often the crash-recovery store is rewritten while dirty, in scheduler ticks (~1s). */
    private static final long STORE_FLUSH_INTERVAL_TICKS = 20L;

    /** Ring point count for the glow pool's {@code END_ROD} accent. */
    private static final int GLOW_RING_POINTS = 6;

    /** Glow pool radius in blocks. */
    private static final double GLOW_RING_RADIUS = 0.6;

    /** Highest level a {@code minecraft:light} block accepts. */
    private static final int MAX_LIGHT_LEVEL = 15;

    /** The permission a holder needs for the beam to keep running (rechecked every tick). */
    public static final String USE_PERMISSION = "flashlight.use";

    /** Per-owner smoothed target point, so the direct beam eases across ticks; cleared on stop. */
    private final Map<UUID, Vec3> smoothed = new HashMap<>();

    /**
     * Players believed to hold an ON flashlight in the main hand. The tick walks only these, so an
     * idle server (no lit flashlight) does no per-player work. Fed by {@link #track} from the
     * toggle/hotbar/join listeners and by a slow discovery scan (see {@link BeamTickPolicy}); a
     * holder who is no longer lighting drops out on its next tick.
     */
    private final Set<UUID> holders = new LinkedHashSet<>();

    /** Per-owner level of the light block last placed, so an unchanged cell is not rewritten. */
    private final Map<UUID, Integer> placedLevels = new HashMap<>();

    private Plugin plugin;
    private FlashlightConfig config;
    private PlacedLightIndex index;
    private LightPositionStore store;
    private BukkitTask task;

    private long tickCounter;
    private boolean storeDirty;

    /**
     * Starts the repeating beam tick. Wiring inputs (a null plugin/config/index/store) are a caller
     * bug and fail fast; runtime conditions never throw here.
     *
     * @param plugin the owning plugin (for the scheduler)
     * @param config the validated config; its beam settings are read live each tick
     * @param index  the shared placed-light index
     * @param store  the crash-recovery position store
     */
    public void start(Plugin plugin, FlashlightConfig config, PlacedLightIndex index,
            LightPositionStore store) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.config = Objects.requireNonNull(config, "config");
        this.index = Objects.requireNonNull(index, "index");
        this.store = Objects.requireNonNull(store, "store");
        long period = Math.max(1L, config.beam().updateTicks());
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, period, period);
    }

    /**
     * Cancels the tick and removes <em>all</em> tracked light blocks from the world, empties the
     * index and transient state, and clears the crash-recovery store (a clean shutdown leaves no
     * orphans for the next start to sweep). Safe to call when never started.
     */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (index != null) {
            for (Map.Entry<UUID, BlockKey> entry : index.snapshot().entrySet()) {
                clearPhysicalLight(entry.getValue());
                index.remove(entry.getKey());
            }
        }
        smoothed.clear();
        holders.clear();
        placedLevels.clear();
        if (store != null) {
            store.clear();
        }
        storeDirty = false;
    }

    /**
     * Marks {@code owner} as (possibly) holding an ON flashlight so the next tick lights it. Listeners
     * call this when a flashlight is toggled on, selected in the hotbar, or a holder joins. Tracking
     * a player who is not actually lighting is harmless: they drop out on the next tick.
     *
     * @param owner the player (a null owner is a no-op)
     */
    public void track(UUID owner) {
        if (owner != null) {
            holders.add(owner);
        }
    }

    /**
     * Removes one owner's physical light and index entry and forgets its smoothed target -- the hook
     * listeners call when a flashlight is toggled off, dropped, or its holder leaves. The world block
     * is cleared only if no other owner still claims that cell.
     *
     * @param owner the beam owner (a null owner is a no-op)
     */
    public void deactivate(UUID owner) {
        if (owner == null || index == null) {
            return;
        }
        removeOwnersLight(owner);
        smoothed.remove(owner);
        holders.remove(owner);
        // I1: only pay the synchronous store save when the removal actually changed the store.
        // removeOwnersLight sets storeDirty solely when this owner held a cell, so a deactivate of an
        // unlit player (the common hotbar-scroll case) now writes nothing to disk. flushStore clears
        // the flag after saving, so a subsequent no-op deactivate does not re-save an unchanged map.
        if (storeDirty) {
            flushStore();
        }
    }

    /**
     * Startup sweep: loads the persisted owner&rarr;cell mapping, clears any block still a {@code
     * LIGHT} at a recorded position (a hard-crash orphan), then deletes the store file. Runs on
     * enable, before {@link #start}. Never throws -- a missing world or already-cleared cell is
     * skipped.
     *
     * @param store the crash-recovery store to read and then clear
     */
    public void sweepOrphansOnEnable(LightPositionStore store) {
        Objects.requireNonNull(store, "store");
        Map<UUID, BlockKey> orphans = store.load();
        for (BlockKey key : orphans.values()) {
            clearPhysicalLight(key);
        }
        store.clear();
    }

    // --- tick loop -------------------------------------------------------------------------------

    private void tick() {
        tickCounter++;
        // Idle fast path: nothing lit, nothing placed, nothing to save, not a discovery tick.
        if (BeamTickPolicy.isIdle(holders.size(), index.size(), storeDirty, tickCounter)) {
            return;
        }
        if (BeamTickPolicy.isDiscoveryTick(tickCounter)) {
            discoverHolders();
        }
        if (!holders.isEmpty()) {
            BeamSettings beam = config.beam();
            for (UUID owner : List.copyOf(holders)) {
                Player player = Bukkit.getPlayer(owner);
                if (player == null) {
                    holders.remove(owner);
                    continue;
                }
                try {
                    if (!tickPlayer(player, beam)) {
                        holders.remove(owner);
                    }
                } catch (RuntimeException failed) {
                    // One misbehaving player (unloaded chunk, odd item) must not stall every other
                    // beam.
                    plugin.getLogger().warning(
                            "Flashlight beam tick failed for " + player.getName() + ": " + failed);
                }
            }
        }
        if (index.size() > 0) {
            reconcileIndex();
        }
        if (storeDirty && tickCounter % STORE_FLUSH_INTERVAL_TICKS == 0) {
            flushStore();
        }
    }

    /**
     * I2: fail-closed reconciliation, run once per tick after every active holder is processed. The
     * covered {@link org.xpfarm.flashlight.listener.CleanupListeners} events miss any path that takes
     * an ON flashlight out of the main hand without a hotbar/off-hand/drop event -- an inventory-GUI
     * move, {@code /clear}, or any external item removal -- so an indexed owner can stop lighting with
     * no event to clean up after them. Here, for every owner still in the index, if that owner is not
     * presently lighting (see {@link #isLighting(UUID)}), we {@link #deactivate(UUID)} them: this
     * removes the stranded {@code minecraft:light} block via the stored {@link BlockKey}, so it works
     * even for an offline owner or an unloaded world. The snapshot is an independent copy, so mutating
     * the index inside the loop is safe; and because an owner just placed/updated this same tick is
     * still holding an ON, non-empty flashlight, this never fights the active-holder path.
     */
    /**
     * Slow-cadence safety net: picks up any online player holding an ON flashlight that reached the
     * main hand without a tracked event (inventory-GUI move, pickup into the selected slot, another
     * plugin). Costs nothing with no players online.
     */
    private void discoverHolders() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack held = player.getInventory().getItemInMainHand();
            if (FlashlightItem.isFlashlight(held) && FlashlightItem.readState(held).on()) {
                holders.add(player.getUniqueId());
            }
        }
    }

    private void reconcileIndex() {
        if (index == null) {
            return;
        }
        for (UUID owner : index.snapshot().keySet()) {
            if (!isLighting(owner)) {
                deactivate(owner);
            }
        }
    }

    /**
     * Whether {@code owner} is presently projecting a beam: an online player holding an ON, non-empty
     * flashlight in the <em>main</em> hand. Offline, holding a non-flashlight, an off flashlight, or an
     * empty one all count as not lighting. Never throws -- an offline owner short-circuits to false.
     */
    private boolean isLighting(UUID owner) {
        Player player = Bukkit.getPlayer(owner);
        if (player == null) {
            return false;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!FlashlightItem.isFlashlight(held)) {
            return false;
        }
        FlashlightState state = FlashlightItem.readState(held);
        return state.on() && !state.isEmpty();
    }

    /**
     * Runs one beam period for a tracked holder.
     *
     * @return {@code true} while the player is still lighting, {@code false} once they should stop
     *     being tracked (no flashlight in hand, switched off, permission revoked, or out of charge)
     */
    private boolean tickPlayer(Player player, BeamSettings beam) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!FlashlightItem.isFlashlight(held)) {
            return false;
        }
        FlashlightState state = FlashlightItem.readState(held);
        if (!state.on()) {
            return false;
        }
        UUID owner = player.getUniqueId();

        // 0. The toggle checks flashlight.use, but the item's ON state outlives a revoked
        // permission; recheck every period and force the beam off when it is denied.
        if (!player.hasPermission(USE_PERMISSION)) {
            forceOff(player, held, state);
            deactivate(owner);
            return false;
        }

        // 1. Resolve fuel; an empty or unfuelled flashlight is forced off and cleaned up.
        Optional<FuelProfile> fuelOpt = config.fuels().byId(state.fuelId());
        if (state.isEmpty() || fuelOpt.isEmpty()) {
            forceOff(player, held, state);
            deactivate(owner);
            return false;
        }
        FuelProfile fuel = fuelOpt.get();
        Variant variant = state.variant();

        // 2. Origin (eye) and aim direction.
        Location eye = player.getEyeLocation();
        World world = eye.getWorld();
        Vec3 origin = new Vec3(eye.getX(), eye.getY(), eye.getZ());
        Vec3 dir = variant == Variant.GLOW
                ? AimingMath.glowDirection(eye.getYaw(), eye.getPitch(),
                        (float) beam.pitchMinDegrees(), (float) beam.pitchMaxDegrees())
                : AimingMath.directDirection(eye.getYaw(), eye.getPitch());

        // 3. Reach, raytrace solids, terminal point, then ease (direct) or snap (glow).
        double reach = Math.min(fuel.reach(),
                variant == Variant.GLOW ? beam.maxRangeGlow() : beam.maxRangeDirect());
        double hitDistance = raytraceHitDistance(world, eye, dir, reach);
        Vec3 rawTarget = AimingMath.targetPoint(origin, dir, reach, hitDistance);
        Vec3 target = smoothTarget(owner, variant, rawTarget, beam.smoothingTicks());

        // 4. Choose the air cell and place / move (or suppress) the light block.
        if (beam.spawnSuppress()) {
            List<BlockPos> cells = rayCells(origin, target);
            Optional<BlockPos> chosen =
                    LightCellSelector.selectCell(cells, cell -> isOccluding(world, cell));
            if (chosen.isPresent()) {
                placeLight(owner, world, chosen.get(), fuel.lightLevel());
            } else {
                removeOwnersLight(owner);
            }
        } else {
            // Particles only: never strand a previously placed cell.
            removeOwnersLight(owner);
        }

        // 5. Draw the visible shaft (Java accent colour is cosmetic only).
        drawShaft(world, origin, target, variant, fuel);

        // 6. Drain, persist, refresh the durability bar; an emptied flashlight is forced off.
        FlashlightState drained = state.drained(beam.updateTicks());
        FlashlightItem.writeState(held, drained);
        FlashlightItem.applyDurabilityBar(held, drained);
        player.getInventory().setItemInMainHand(held);
        if (drained.isEmpty()) {
            forceOff(player, held, drained);
            deactivate(owner);
            return false;
        }
        return true;
    }

    // --- geometry & world bridging ---------------------------------------------------------------

    /** Distance to the first solid the beam hits, or {@link Double#NaN} for no hit within reach. */
    private double raytraceHitDistance(World world, Location eye, Vec3 dir, double reach) {
        Vector direction = new Vector(dir.x(), dir.y(), dir.z());
        RayTraceResult result =
                world.rayTraceBlocks(eye, direction, reach, FluidCollisionMode.NEVER, true);
        if (result == null || result.getHitBlock() == null) {
            return Double.NaN;
        }
        return eye.toVector().distance(result.getHitPosition());
    }

    /** Per-owner easing: direct beams ease toward the raw target, glow beams snap to it. */
    private Vec3 smoothTarget(UUID owner, Variant variant, Vec3 rawTarget, int smoothingTicks) {
        if (variant == Variant.GLOW) {
            smoothed.put(owner, rawTarget);
            return rawTarget;
        }
        Vec3 previous = smoothed.getOrDefault(owner, rawTarget);
        Vec3 next = BeamSmoother.step(previous, rawTarget, smoothingTicks);
        smoothed.put(owner, next);
        return next;
    }

    /**
     * Ordered block cells from the eye outward to the target, at half-block sampling, de-duplicated
     * so consecutive samples in the same block collapse to one entry. This is the only geometry the
     * shell owns (there is no pure unit for cell enumeration); {@link LightCellSelector} makes the
     * actual choice.
     */
    private static List<BlockPos> rayCells(Vec3 from, Vec3 to) {
        List<BlockPos> cells = new ArrayList<>();
        Vec3 delta = to.add(from.scale(-1.0));
        double distance = delta.length();
        int steps = Math.max(1, (int) Math.ceil(distance * 2.0));
        BlockPos last = null;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            BlockPos cell = new BlockPos(
                    (int) Math.floor(from.x() + delta.x() * t),
                    (int) Math.floor(from.y() + delta.y() * t),
                    (int) Math.floor(from.z() + delta.z() * t));
            if (!cell.equals(last)) {
                cells.add(cell);
                last = cell;
            }
        }
        return cells;
    }

    /** A cell occludes the beam when it is neither air nor replaceable (so no light may sit in it). */
    private boolean isOccluding(World world, BlockPos cell) {
        Block block = world.getBlockAt(cell.x(), cell.y(), cell.z());
        return !(block.getType().isAir() || block.isReplaceable());
    }

    // --- light block placement/removal -----------------------------------------------------------

    private void placeLight(UUID owner, World world, BlockPos cell, int lightLevel) {
        int clamped = Math.max(0, Math.min(MAX_LIGHT_LEVEL, lightLevel));
        BlockKey key = new BlockKey(world.getName(), cell.x(), cell.y(), cell.z());
        Block block = world.getBlockAt(cell.x(), cell.y(), cell.z());
        // Same cell, same level, block still there: leave it alone. Removing and re-placing it every
        // period forces a client light update for nothing.
        if (BeamTickPolicy.isLightUnchanged(index.get(owner), key,
                block.getType() == Material.LIGHT, placedLevels.get(owner), clamped)) {
            return;
        }
        removeOwnersLight(owner);
        if (!(block.getType().isAir() || block.isReplaceable())) {
            return;
        }
        BlockData data = Material.LIGHT.createBlockData();
        if (data instanceof Levelled levelled) {
            levelled.setLevel(Math.min(levelled.getMaximumLevel(), clamped));
            data = levelled;
        }
        block.setBlockData(data, false);
        index.put(owner, key);
        placedLevels.put(owner, clamped);
        storeDirty = true;
    }

    /**
     * Drops the owner's index entry and clears its physical light -- but only when no other owner
     * still claims that cell (the shared-cell case {@code PlacedLightIndex.remove} also guards).
     */
    private void removeOwnersLight(UUID owner) {
        Optional<BlockKey> previous = index.get(owner);
        index.remove(owner);
        placedLevels.remove(owner);
        if (previous.isPresent()) {
            if (!index.contains(previous.get())) {
                clearPhysicalLight(previous.get());
            }
            storeDirty = true;
        }
    }

    /** Turns a recorded cell back to air, but only if it is still a {@code LIGHT} block. */
    private void clearPhysicalLight(BlockKey key) {
        World world = Bukkit.getWorld(key.world());
        if (world == null) {
            return;
        }
        Block block = world.getBlockAt(key.x(), key.y(), key.z());
        if (block.getType() == Material.LIGHT) {
            block.setType(Material.AIR, false);
        }
    }

    // --- effects & state --------------------------------------------------------------------------

    /**
     * Draws the visible shaft as a <em>sparse</em> line of fuel-coloured {@code DUST} with a single
     * bright {@code END_ROD} where the beam lands. Two play-test corrections shaped this: a dense
     * {@code END_ROD} column drawn from the eye outward filled the holder's own first-person view so
     * they could not see past it, and the fuel colour -- a single dust particle at the far tip -- was
     * invisible. Now the shaft carries the colour along its length, starts a configurable distance
     * from the eye (so nothing spawns in the holder's face), and is spaced out so it never reads as a
     * wall. The colour is a Java-only accent -- Bedrock keeps the shape and the END_ROD marker but
     * drops the {@code DUST} tint (see the design's cross-edition notes).
     */
    private void drawShaft(World world, Vec3 origin, Vec3 target, Variant variant, FuelProfile fuel) {
        BeamSettings beam = config.beam();
        Color color = Color.fromRGB(fuel.particleColor() & 0xFFFFFF);
        Particle.DustOptions dust = new Particle.DustOptions(color, (float) beam.shaftDustSize());

        if (variant == Variant.GLOW) {
            for (int i = 0; i < GLOW_RING_POINTS; i++) {
                double angle = Math.PI * 2.0 * i / GLOW_RING_POINTS;
                Location point = new Location(world,
                        target.x() + Math.cos(angle) * GLOW_RING_RADIUS,
                        target.y(),
                        target.z() + Math.sin(angle) * GLOW_RING_RADIUS);
                world.spawnParticle(Particle.DUST, point, 1, 0.0, 0.0, 0.0, 0.0, dust);
            }
            world.spawnParticle(Particle.END_ROD,
                    new Location(world, target.x(), target.y(), target.z()), 1, 0.0, 0.0, 0.0, 0.0);
            return;
        }

        Vec3 delta = target.add(origin.scale(-1.0));
        double length = delta.length();
        double start = Math.min(beam.shaftStart(), length);
        double spacing = beam.shaftSpacing();
        Vec3 unit = delta.normalize();
        for (double d = start; d < length; d += spacing) {
            Location point = new Location(world,
                    origin.x() + unit.x() * d,
                    origin.y() + unit.y() * d,
                    origin.z() + unit.z() * d);
            world.spawnParticle(Particle.DUST, point, 1, 0.0, 0.0, 0.0, 0.0, dust);
        }
        world.spawnParticle(Particle.END_ROD,
                new Location(world, target.x(), target.y(), target.z()), 1, 0.0, 0.0, 0.0, 0.0);
    }

    private void forceOff(Player player, ItemStack held, FlashlightState state) {
        FlashlightState off = state.withOn(false);
        FlashlightItem.writeState(held, off);
        FlashlightItem.applyDurabilityBar(held, off);
        player.getInventory().setItemInMainHand(held);
    }

    private void flushStore() {
        if (store != null && index != null) {
            store.save(index.snapshot());
            storeDirty = false;
        }
    }
}
