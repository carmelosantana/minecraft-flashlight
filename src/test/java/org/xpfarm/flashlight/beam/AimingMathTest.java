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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link Vec3} and {@link AimingMath}. Pure doubles/floats in, {@link Vec3} out; no
 * Bukkit, no server. Every reference case and clamp named in the Task 3 contract is pinned here.
 */
final class AimingMathTest {

    private static final double EPS = 1e-9;

    private static void assertVec(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x(), actual.x(), EPS, "x");
        assertEquals(expected.y(), actual.y(), EPS, "y");
        assertEquals(expected.z(), actual.z(), EPS, "z");
    }

    // --- Vec3 ----------------------------------------------------------------------------------

    @Test
    void vec3AddsComponentWise() {
        assertVec(new Vec3(4, 6, 8), new Vec3(1, 2, 3).add(new Vec3(3, 4, 5)));
    }

    @Test
    void vec3ScalesEveryComponent() {
        assertVec(new Vec3(2, 4, 6), new Vec3(1, 2, 3).scale(2));
    }

    @Test
    void vec3LengthIsEuclidean() {
        assertEquals(5.0, new Vec3(3, 4, 0).length(), EPS);
        assertEquals(0.0, new Vec3(0, 0, 0).length(), EPS);
    }

    @Test
    void vec3NormalizeYieldsUnitLength() {
        Vec3 n = new Vec3(0, 3, 4).normalize();
        assertEquals(1.0, n.length(), EPS);
        assertVec(new Vec3(0, 0.6, 0.8), n);
    }

    @Test
    void vec3NormalizeOfZeroReturnsZeroNotNaN() {
        Vec3 n = new Vec3(0, 0, 0).normalize();
        assertVec(new Vec3(0, 0, 0), n);
        assertFalse(Double.isNaN(n.x()) || Double.isNaN(n.y()) || Double.isNaN(n.z()));
    }

    // --- directDirection: the four reference cases -------------------------------------------

    @Test
    void directDirectionLevelForwardIsPositiveZ() {
        assertVec(new Vec3(0, 0, 1), AimingMath.directDirection(0f, 0f));
    }

    @Test
    void directDirectionStraightUpIsPositiveY() {
        assertVec(new Vec3(0, 1, 0), AimingMath.directDirection(0f, -90f));
    }

    @Test
    void directDirectionStraightDownIsNegativeY() {
        assertVec(new Vec3(0, -1, 0), AimingMath.directDirection(0f, 90f));
    }

    @Test
    void directDirectionYaw90IsNegativeX() {
        assertVec(new Vec3(-1, 0, 0), AimingMath.directDirection(90f, 0f));
    }

    @Test
    void directDirectionIsAlwaysUnitLength() {
        assertEquals(1.0, AimingMath.directDirection(37f, 21f).length(), EPS);
        assertEquals(1.0, AimingMath.directDirection(-123f, -64f).length(), EPS);
    }

    // --- glowDirection: yaw-forward with clamped pitch ---------------------------------------

    @Test
    void glowDirectionClampsPitchAboveBandUp() {
        // pitch -80 clamps to -10; result equals directDirection at the clamped pitch.
        assertVec(AimingMath.directDirection(0f, -10f), AimingMath.glowDirection(0f, -80f, -10f, 20f));
    }

    @Test
    void glowDirectionClampsPitchBelowBandDown() {
        // pitch +80 clamps to +20.
        assertVec(AimingMath.directDirection(0f, 20f), AimingMath.glowDirection(0f, 80f, -10f, 20f));
    }

    @Test
    void glowDirectionPassesInBandPitchThrough() {
        assertVec(AimingMath.directDirection(0f, 5f), AimingMath.glowDirection(0f, 5f, -10f, 20f));
    }

    @Test
    void glowDirectionIsAlwaysYawForward() {
        // Same yaw as directDirection: the horizontal heading is preserved even when clamped.
        Vec3 clamped = AimingMath.glowDirection(90f, -80f, -10f, 20f);
        Vec3 ref = AimingMath.directDirection(90f, -10f);
        assertVec(ref, clamped);
    }

    // --- targetPoint: hit, no-hit (NaN and negative), reach cap ------------------------------

    @Test
    void targetPointUsesHitDistanceWhenNearerThanReach() {
        Vec3 p = AimingMath.targetPoint(new Vec3(0, 64, 0), new Vec3(0, 0, 1), 10.0, 3.0);
        assertVec(new Vec3(0, 64, 3), p);
    }

    @Test
    void targetPointCapsAtReachWhenHitIsFarther() {
        Vec3 p = AimingMath.targetPoint(new Vec3(0, 64, 0), new Vec3(0, 0, 1), 10.0, 25.0);
        assertVec(new Vec3(0, 64, 10), p);
    }

    @Test
    void targetPointNaNHitMeansNoHitSoUsesReach() {
        Vec3 p = AimingMath.targetPoint(new Vec3(0, 64, 0), new Vec3(0, 0, 1), 10.0, Double.NaN);
        assertVec(new Vec3(0, 64, 10), p);
    }

    @Test
    void targetPointNegativeHitMeansNoHitSoUsesReach() {
        Vec3 p = AimingMath.targetPoint(new Vec3(0, 64, 0), new Vec3(0, 0, 1), 10.0, -1.0);
        assertVec(new Vec3(0, 64, 10), p);
    }

    // --- shape: final class, private constructor, all static ---------------------------------

    @Test
    void classIsFinalAndCannotBeInstantiated() throws NoSuchMethodException {
        assertTrue(Modifier.isFinal(AimingMath.class.getModifiers()), "class must be final");

        Constructor<AimingMath> ctor = AimingMath.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(ctor.getModifiers()), "constructor must be private");
        ctor.setAccessible(true);
        assertThrows(InvocationTargetException.class, ctor::newInstance);
    }
}
