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
 * Pure easing helpers that smooth the beam's target point across ticks, so the light follows the
 * player's aim without jittering. No Bukkit, no server.
 */
public final class BeamSmoother {

    private BeamSmoother() {
        throw new AssertionError("no instances");
    }

    /**
     * Component-wise linear interpolation from {@code current} to {@code target} by {@code alpha},
     * with {@code alpha} clamped to {@code [0, 1]}. Alpha 0 returns {@code current}; alpha 1 returns
     * {@code target}.
     *
     * @param current the start point
     * @param target  the end point
     * @param alpha   the interpolation fraction (clamped to {@code [0, 1]})
     * @return the interpolated point
     */
    public static Vec3 lerp(Vec3 current, Vec3 target, double alpha) {
        double a = Math.max(0.0, Math.min(1.0, alpha));
        return current.add(target.add(current.scale(-1.0)).scale(a));
    }

    /**
     * One tick of easing from {@code smoothed} toward {@code rawTarget}. When
     * {@code smoothingTicks <= 1} the beam snaps straight to {@code rawTarget} (alpha 1); otherwise
     * it eases a fraction {@code 1 / smoothingTicks} of the remaining distance.
     *
     * @param smoothed       the current smoothed point
     * @param rawTarget      the raw target point this tick
     * @param smoothingTicks the number of ticks the ease spans ({@code <= 1} snaps)
     * @return the smoothed point after one tick
     */
    public static Vec3 step(Vec3 smoothed, Vec3 rawTarget, int smoothingTicks) {
        double alpha = smoothingTicks <= 1 ? 1.0 : 1.0 / smoothingTicks;
        return lerp(smoothed, rawTarget, alpha);
    }
}
