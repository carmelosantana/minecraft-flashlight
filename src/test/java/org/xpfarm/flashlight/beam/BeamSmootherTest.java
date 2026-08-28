/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.beam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BeamSmoother}. Pure {@link Vec3} easing; no Bukkit, no server. Endpoints,
 * alpha clamping, and the snap-vs-ease behaviour named in the Task 3 contract are pinned here.
 */
final class BeamSmootherTest {

    private static final double EPS = 1e-9;

    private static void assertVec(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x(), actual.x(), EPS, "x");
        assertEquals(expected.y(), actual.y(), EPS, "y");
        assertEquals(expected.z(), actual.z(), EPS, "z");
    }

    // --- lerp ----------------------------------------------------------------------------------

    @Test
    void lerpAtZeroReturnsCurrent() {
        assertVec(new Vec3(1, 2, 3), BeamSmoother.lerp(new Vec3(1, 2, 3), new Vec3(9, 9, 9), 0.0));
    }

    @Test
    void lerpAtOneReturnsTarget() {
        assertVec(new Vec3(9, 9, 9), BeamSmoother.lerp(new Vec3(1, 2, 3), new Vec3(9, 9, 9), 1.0));
    }

    @Test
    void lerpAtHalfIsTheMidpointComponentWise() {
        assertVec(new Vec3(5, 5.5, 6), BeamSmoother.lerp(new Vec3(0, 1, 2), new Vec3(10, 10, 10), 0.5));
    }

    @Test
    void lerpClampsAlphaBelowZeroToCurrent() {
        assertVec(new Vec3(1, 2, 3), BeamSmoother.lerp(new Vec3(1, 2, 3), new Vec3(9, 9, 9), -2.0));
    }

    @Test
    void lerpClampsAlphaAboveOneToTarget() {
        assertVec(new Vec3(9, 9, 9), BeamSmoother.lerp(new Vec3(1, 2, 3), new Vec3(9, 9, 9), 5.0));
    }

    // --- step ----------------------------------------------------------------------------------

    @Test
    void stepSnapsToRawTargetWhenTicksIsOne() {
        assertVec(new Vec3(9, 9, 9), BeamSmoother.step(new Vec3(0, 0, 0), new Vec3(9, 9, 9), 1));
    }

    @Test
    void stepSnapsToRawTargetWhenTicksIsZeroOrNegative() {
        assertVec(new Vec3(9, 9, 9), BeamSmoother.step(new Vec3(0, 0, 0), new Vec3(9, 9, 9), 0));
        assertVec(new Vec3(9, 9, 9), BeamSmoother.step(new Vec3(0, 0, 0), new Vec3(9, 9, 9), -3));
    }

    @Test
    void stepEasesPartiallyWhenTicksAboveOne() {
        // alpha = 1/4: from 0 toward 8 covers a quarter -> 2.
        assertVec(new Vec3(2, 2, 2), BeamSmoother.step(new Vec3(0, 0, 0), new Vec3(8, 8, 8), 4));
    }

    // --- shape: final class, private constructor, all static ---------------------------------

    @Test
    void classIsFinalAndCannotBeInstantiated() throws NoSuchMethodException {
        assertTrue(Modifier.isFinal(BeamSmoother.class.getModifiers()), "class must be final");

        Constructor<BeamSmoother> ctor = BeamSmoother.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(ctor.getModifiers()), "constructor must be private");
        ctor.setAccessible(true);
        assertThrows(InvocationTargetException.class, ctor::newInstance);
    }
}
