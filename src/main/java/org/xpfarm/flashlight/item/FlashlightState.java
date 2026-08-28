/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.item;

import org.xpfarm.flashlight.beam.Variant;
import org.xpfarm.flashlight.fuel.FuelProfile;
import org.xpfarm.flashlight.power.ChargeMath;

/**
 * The complete persisted state of one flashlight, as an immutable value with its transitions.
 *
 * <p>This is the state machine the runtime listeners drive -- toggling power, cycling variant,
 * refuelling on the crafting grid, and draining while lit -- factored out of {@link FlashlightItem}
 * so every transition is plain arithmetic over records and is unit-testable with no Bukkit server.
 * {@link FlashlightItem} is only the codec that reads this out of, and writes it back into, an
 * item's persistent data container.
 *
 * @param fuelId the loaded fuel's id, or {@code ""} when unfuelled
 * @param charge remaining runtime ticks
 * @param capacity full-load runtime ticks (the loaded fuel's {@code runtimeTicks})
 * @param on whether the beam is currently lit
 * @param variant the beam mode
 */
public record FlashlightState(String fuelId, int charge, int capacity, boolean on, Variant variant) {

    /** A fresh, empty, off flashlight: no fuel, no charge, {@link Variant#DIRECT}. */
    public static FlashlightState initial() {
        return new FlashlightState("", 0, 0, false, Variant.DIRECT);
    }

    /** This state with the power flag set to {@code on}; all other fields unchanged. */
    public FlashlightState withOn(boolean on) {
        return new FlashlightState(fuelId, charge, capacity, on, variant);
    }

    /** This state with the beam variant set to {@code variant}; all other fields unchanged. */
    public FlashlightState withVariant(Variant variant) {
        return new FlashlightState(fuelId, charge, capacity, on, variant);
    }

    /**
     * This state after loading {@code fuel}: the fuel id is adopted, and both charge and capacity
     * are filled to the fuel's {@code runtimeTicks}. The current variant and power flag are kept --
     * refuelling a lit, glowing flashlight leaves it lit and glowing.
     */
    public FlashlightState refuelled(FuelProfile fuel) {
        int full = fuel.runtimeTicks();
        return new FlashlightState(fuel.id(), full, full, on, variant);
    }

    /**
     * This state after burning {@code amount} runtime ticks; charge is floored at 0 via {@link
     * ChargeMath#drain(int, int)} and every other field is unchanged.
     *
     * @throws IllegalArgumentException if {@code amount} is negative (propagated from {@link
     *     ChargeMath#drain})
     */
    public FlashlightState drained(int amount) {
        return new FlashlightState(fuelId, ChargeMath.drain(charge, amount), capacity, on, variant);
    }

    /** Whether this flashlight has no runtime left; see {@link ChargeMath#isEmpty(int)}. */
    public boolean isEmpty() {
        return ChargeMath.isEmpty(charge);
    }
}
