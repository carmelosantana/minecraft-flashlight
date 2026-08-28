/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ChargeMath}. Pure ints in, ints out; no Bukkit, no server. Every guard,
 * throw, and endpoint named in the Task 2 contract is pinned here.
 */
final class ChargeMathTest {

    // --- drain ---------------------------------------------------------------------------------

    @Test
    void drainSubtractsTheAmount() {
        assertEquals(70, ChargeMath.drain(100, 30));
    }

    @Test
    void drainFloorsAtZeroRatherThanGoingNegative() {
        assertEquals(0, ChargeMath.drain(20, 50));
    }

    @Test
    void drainStaysZeroWhenAlreadyEmpty() {
        assertEquals(0, ChargeMath.drain(0, 5));
    }

    @Test
    void drainByZeroIsIdentity() {
        assertEquals(100, ChargeMath.drain(100, 0));
    }

    @Test
    void drainRejectsANegativeAmount() {
        assertThrows(IllegalArgumentException.class, () -> ChargeMath.drain(100, -1));
    }

    // --- isEmpty -------------------------------------------------------------------------------

    @Test
    void isEmptyIsTrueAtAndBelowZero() {
        assertTrue(ChargeMath.isEmpty(0));
        assertTrue(ChargeMath.isEmpty(-5));
    }

    @Test
    void isEmptyIsFalseForAnyPositiveCharge() {
        assertFalse(ChargeMath.isEmpty(1));
    }

    // --- refuel --------------------------------------------------------------------------------

    @Test
    void refuelReturnsCapacity() {
        assertEquals(18000, ChargeMath.refuel(18000));
    }

    @Test
    void refuelRejectsANegativeCapacity() {
        assertThrows(IllegalArgumentException.class, () -> ChargeMath.refuel(-1));
    }

    // --- percent -------------------------------------------------------------------------------

    @Test
    void percentIsZeroWhenEmpty() {
        assertEquals(0, ChargeMath.percent(0, 100));
    }

    @Test
    void percentIsOneHundredWhenFull() {
        assertEquals(100, ChargeMath.percent(100, 100));
    }

    @Test
    void percentAtHalfIsFifty() {
        assertEquals(50, ChargeMath.percent(50, 100));
    }

    @Test
    void percentRoundsToTheNearestWholePercent() {
        // 1/3 of 100 -> 33.33.. rounds to 33; 2/3 -> 66.66.. rounds to 67.
        assertEquals(33, ChargeMath.percent(1, 3));
        assertEquals(67, ChargeMath.percent(2, 3));
    }

    @Test
    void percentClampsChargeAboveCapacityToOneHundred() {
        assertEquals(100, ChargeMath.percent(150, 100));
    }

    @Test
    void percentClampsNegativeChargeToZero() {
        assertEquals(0, ChargeMath.percent(-10, 100));
    }

    @Test
    void percentIsZeroWhenCapacityIsNotPositive() {
        assertEquals(0, ChargeMath.percent(50, 0));
        assertEquals(0, ChargeMath.percent(50, -1));
    }

    // --- damageValue ---------------------------------------------------------------------------

    @Test
    void damageValueIsZeroWhenFull() {
        assertEquals(0, ChargeMath.damageValue(100, 100, 101));
    }

    @Test
    void damageValueIsMaxDurabilityMinusOneWhenEmpty() {
        // Empty must map to maxDurability - 1, never maxDurability (which would break the item).
        assertEquals(100, ChargeMath.damageValue(0, 100, 101));
    }

    @Test
    void damageValueAtHalfIsAboutHalf() {
        // charge/capacity = 0.5, (1 - 0.5) * (101 - 1) = 50.
        assertEquals(50, ChargeMath.damageValue(50, 100, 101));
    }

    @Test
    void damageValueRoundsHalfUp() {
        // (1 - 1/4) * (3 - 1) = 0.75 * 2 = 1.5 -> rounds to 2. Pins the rounding direction.
        assertEquals(2, ChargeMath.damageValue(1, 4, 3));
    }

    @Test
    void damageValueClampsChargeAboveCapacityToZeroDamageNeverNegative() {
        assertEquals(0, ChargeMath.damageValue(150, 100, 101));
    }

    @Test
    void damageValueClampsNegativeChargeToEmpty() {
        assertEquals(100, ChargeMath.damageValue(-10, 100, 101));
    }

    @Test
    void damageValueIsZeroWhenMaxDurabilityIsOneOrLess() {
        assertEquals(0, ChargeMath.damageValue(0, 100, 1));
        assertEquals(0, ChargeMath.damageValue(0, 100, 0));
    }

    @Test
    void damageValueTreatsNonPositiveCapacityAsEmpty() {
        assertEquals(100, ChargeMath.damageValue(50, 0, 101));
        assertEquals(100, ChargeMath.damageValue(50, -1, 101));
    }

    // --- shape: final class, private constructor, all static -----------------------------------

    @Test
    void classIsFinalAndCannotBeInstantiated() throws NoSuchMethodException {
        assertTrue(Modifier.isFinal(ChargeMath.class.getModifiers()), "class must be final");

        Constructor<ChargeMath> ctor = ChargeMath.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(ctor.getModifiers()), "constructor must be private");
        ctor.setAccessible(true);
        assertThrows(InvocationTargetException.class, ctor::newInstance);
    }
}
