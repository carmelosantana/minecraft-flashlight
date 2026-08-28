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

/**
 * Pure aiming geometry for the two beam styles. Angles in degrees, {@link Vec3} out; no Bukkit, no
 * server, so every case is unit-testable.
 *
 * <ul>
 *   <li>Direct spotlight — {@link #directDirection} uses the full look direction.
 *   <li>Glow pool — {@link #glowDirection} keeps the yaw heading but clamps pitch into a shallow
 *       band so the pool sits ahead on the ground and never aims at the sky or straight down.
 * </ul>
 */
public final class AimingMath {

    private AimingMath() {
        throw new AssertionError("no instances");
    }

    /**
     * The unit look vector for a yaw/pitch, using Minecraft's convention:
     * {@code x = -cos(pitch)*sin(yaw)}, {@code y = -sin(pitch)}, {@code z = cos(pitch)*cos(yaw)}.
     * Reference cases: pitch 0 yaw 0 -> (0,0,1); pitch -90 -> (0,1,0) up; pitch +90 -> (0,-1,0)
     * down; yaw 90 -> (-1,0,0).
     *
     * @param yaw   yaw in degrees
     * @param pitch pitch in degrees
     * @return the unit direction vector
     */
    public static Vec3 directDirection(float yaw, float pitch) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        double x = -cosPitch * Math.sin(yawRad);
        double y = -Math.sin(pitchRad);
        double z = cosPitch * Math.cos(yawRad);
        return new Vec3(x, y, z);
    }

    /**
     * Yaw-forward direction with pitch clamped into {@code [minPitchDeg, maxPitchDeg]} before the
     * vector is built. Shares {@link #directDirection}'s Minecraft convention, so the horizontal
     * heading is preserved while the vertical tilt is bounded.
     *
     * @param yaw         yaw in degrees
     * @param pitch       raw pitch in degrees (clamped)
     * @param minPitchDeg lower bound of the pitch band (degrees)
     * @param maxPitchDeg upper bound of the pitch band (degrees)
     * @return the unit direction vector at the clamped pitch
     */
    public static Vec3 glowDirection(float yaw, float pitch, float minPitchDeg, float maxPitchDeg) {
        float clamped = Math.max(minPitchDeg, Math.min(maxPitchDeg, pitch));
        return directDirection(yaw, clamped);
    }

    /**
     * The point the beam terminates at: {@code origin + dir * min(reach, hitDistance)}. A
     * {@code hitDistance} of {@link Double#NaN} or {@code < 0} means "no hit", so the point is
     * {@code origin + dir * reach}.
     *
     * @param origin      beam origin
     * @param dir         beam direction (typically unit length)
     * @param reach       maximum beam length
     * @param hitDistance distance to the first block hit, or NaN/negative for no hit
     * @return the terminal point
     */
    public static Vec3 targetPoint(Vec3 origin, Vec3 dir, double reach, double hitDistance) {
        double distance = reach;
        if (!Double.isNaN(hitDistance) && hitDistance >= 0.0) {
            distance = Math.min(reach, hitDistance);
        }
        return origin.add(dir.scale(distance));
    }
}
