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

import java.util.Objects;
import java.util.Optional;

/**
 * Pure decisions that keep {@link BeamEngine}'s repeating task cheap: whether a tick has any work at
 * all, and whether a lit cell needs rewriting. Kept free of Bukkit so it is unit-testable.
 */
public final class BeamTickPolicy {

    /**
     * How often (in scheduler ticks) an otherwise idle engine scans online players for an ON
     * flashlight that reached a main hand without an event the engine tracks (an inventory-GUI move,
     * a pickup into the selected slot, a plugin giving one). About one second.
     */
    public static final long DISCOVERY_INTERVAL_TICKS = 20L;

    private BeamTickPolicy() {
    }

    /**
     * Whether this tick should scan every online player for a lit flashlight. Only on the slow
     * discovery cadence; the per-tick path walks the tracked holders instead.
     *
     * @param tick the engine's monotonically increasing tick counter
     * @return {@code true} on a discovery tick
     */
    public static boolean isDiscoveryTick(long tick) {
        return tick % DISCOVERY_INTERVAL_TICKS == 0;
    }

    /**
     * Whether a tick may return immediately: nothing is tracked as lit, no light block is indexed,
     * no crash-store write is pending, and it is not a discovery tick.
     *
     * @param trackedHolders players currently tracked as holding an ON flashlight
     * @param indexedLights  light blocks currently in the placed-light index
     * @param storeDirty     whether the crash-recovery store has unsaved changes
     * @param tick           the engine's tick counter
     * @return {@code true} when the tick has no work
     */
    public static boolean isIdle(int trackedHolders, int indexedLights, boolean storeDirty,
            long tick) {
        return trackedHolders == 0 && indexedLights == 0 && !storeDirty && !isDiscoveryTick(tick);
    }

    /**
     * Whether an owner's light already sits in the wanted cell at the wanted level, so the tick must
     * not remove and re-place it (each rewrite triggers a client light update).
     *
     * @param previous      the owner's currently indexed cell, if any
     * @param next          the cell the beam now wants
     * @param blockIsLight  whether the world block at {@code next} is still a {@code LIGHT} block
     * @param placedLevel   the level this owner last placed, or {@code null} if unknown
     * @param wantedLevel   the clamped level the beam now wants
     * @return {@code true} when nothing needs to change
     */
    public static boolean isLightUnchanged(Optional<BlockKey> previous, BlockKey next,
            boolean blockIsLight, Integer placedLevel, int wantedLevel) {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(next, "next");
        return previous.isPresent() && previous.get().equals(next) && blockIsLight
                && placedLevel != null && placedLevel == wantedLevel;
    }
}
