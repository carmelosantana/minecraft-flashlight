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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.xpfarm.flashlight.beam.Variant;
import org.xpfarm.flashlight.fuel.FuelProfile;

/**
 * Unit tests for {@link FlashlightState}, the pure record that holds every persisted flashlight
 * field and the transitions listeners drive it through. No Bukkit server is involved: this is where
 * the state machine lives, deliberately factored out of {@link FlashlightItem} so it can be tested
 * as plain values.
 */
final class FlashlightStateTest {

    @Test
    void initialIsEmptyAndOff() {
        FlashlightState state = FlashlightState.initial();
        assertEquals("", state.fuelId());
        assertEquals(0, state.charge());
        assertEquals(0, state.capacity());
        assertFalse(state.on());
        assertEquals(Variant.DIRECT, state.variant());
    }

    @Test
    void withOnFlipsOnlyThePowerFlag() {
        FlashlightState on = FlashlightState.initial().withOn(true);
        assertTrue(on.on());
        assertEquals("", on.fuelId());
        assertEquals(0, on.charge());
        assertEquals(Variant.DIRECT, on.variant());
        assertFalse(on.withOn(false).on());
    }

    @Test
    void withVariantChangesOnlyTheVariant() {
        FlashlightState glow = FlashlightState.initial().withVariant(Variant.GLOW);
        assertEquals(Variant.GLOW, glow.variant());
        assertFalse(glow.on());
        assertEquals(0, glow.charge());
    }

    @Test
    void refuelledSetsFuelAndFillsChargeToRuntimeKeepingVariantAndPower() {
        FuelProfile coal = new FuelProfile("coal", 14, 32, 2400, 0x333333);
        FlashlightState before = FlashlightState.initial().withVariant(Variant.GLOW).withOn(true);
        FlashlightState after = before.refuelled(coal);

        assertEquals("coal", after.fuelId());
        assertEquals(2400, after.capacity());
        assertEquals(2400, after.charge());
        assertEquals(Variant.GLOW, after.variant(), "refuel keeps the current variant");
        assertTrue(after.on(), "refuel leaves the power flag unchanged");
    }

    @Test
    void drainedSubtractsChargeFlooredAtZero() {
        FuelProfile coal = new FuelProfile("coal", 14, 32, 100, 0x333333);
        FlashlightState full = FlashlightState.initial().refuelled(coal);

        assertEquals(90, full.drained(10).charge());
        assertEquals(0, full.drained(1000).charge(), "charge floors at zero");
        // untouched fields survive a drain
        assertEquals("coal", full.drained(10).fuelId());
        assertEquals(100, full.drained(10).capacity());
    }

    @Test
    void isEmptyTracksCharge() {
        FuelProfile coal = new FuelProfile("coal", 14, 32, 100, 0x333333);
        FlashlightState full = FlashlightState.initial().refuelled(coal);
        assertFalse(full.isEmpty());
        assertTrue(full.drained(100).isEmpty());
        assertTrue(FlashlightState.initial().isEmpty());
    }
}
