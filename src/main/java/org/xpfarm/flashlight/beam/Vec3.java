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
 * A plain, Bukkit-free 3D vector so the aiming math is pure and unit-testable.
 *
 * <p>Deliberately not {@code org.bukkit.util.Vector}: this record keeps the beam geometry free of
 * any server type. Bridging to and from Bukkit happens at the edges (later tasks).
 *
 * @param x the x component
 * @param y the y component
 * @param z the z component
 */
public record Vec3(double x, double y, double z) {

    /** Component-wise sum. */
    public Vec3 add(Vec3 other) {
        return new Vec3(x + other.x, y + other.y, z + other.z);
    }

    /** Every component multiplied by {@code factor}. */
    public Vec3 scale(double factor) {
        return new Vec3(x * factor, y * factor, z * factor);
    }

    /** Euclidean length. */
    public double length() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    /**
     * Unit vector in the same direction. The zero vector normalizes to itself (length-0 guard) so
     * the result is never NaN.
     */
    public Vec3 normalize() {
        double len = length();
        if (len == 0.0) {
            return this;
        }
        return new Vec3(x / len, y / len, z / len);
    }
}
