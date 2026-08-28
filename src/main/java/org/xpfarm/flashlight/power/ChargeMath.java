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

/**
 * The flashlight's built-in fuel meter, as pure arithmetic. Charge is remaining runtime ticks; the
 * item PDC (a later task) holds the numbers and calls these methods.
 *
 * <p>Stateless and Bukkit-free by design: ints in, ints out, so it is unit-testable without a
 * server. Capacity for a loaded fuel is that fuel's {@code runtimeTicks}.
 */
public final class ChargeMath {

    private ChargeMath() {
        throw new AssertionError("no instances");
    }

    /**
     * Subtracts {@code amount} ticks of runtime from {@code charge}, floored at 0 so charge never
     * goes negative.
     *
     * @throws IllegalArgumentException if {@code amount} is negative
     */
    public static int drain(int charge, int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("amount must not be negative: " + amount);
        }
        return Math.max(0, charge - amount);
    }

    /** Whether the flashlight has no runtime left ({@code charge <= 0}). */
    public static boolean isEmpty(int charge) {
        return charge <= 0;
    }

    /**
     * Charge after a refuel: full, i.e. {@code capacity}.
     *
     * @throws IllegalArgumentException if {@code capacity} is negative
     */
    public static int refuel(int capacity) {
        if (capacity < 0) {
            throw new IllegalArgumentException("capacity must not be negative: " + capacity);
        }
        return capacity;
    }

    /**
     * Remaining charge as a rounded whole percent in {@code [0, 100]}. Charge is clamped to
     * {@code [0, capacity]} first; a non-positive capacity yields 0.
     */
    public static int percent(int charge, int capacity) {
        if (capacity <= 0) {
            return 0;
        }
        int clamped = Math.max(0, Math.min(charge, capacity));
        return (int) Math.round(clamped * 100.0 / capacity);
    }

    /**
     * Maps charge onto an item damage value for the durability bar: full charge is {@code 0} damage
     * (full bar) and empty is {@code maxDurability - 1} (never {@code maxDurability}, which would
     * break the item), linear in between and rounded to the nearest tick.
     *
     * <p>Charge is clamped to {@code [0, capacity]} first, so an over-full charge is 0 damage and a
     * negative charge is empty. A non-positive capacity, or a {@code maxDurability <= 1} that leaves
     * no room in the bar, both yield 0.
     */
    public static int damageValue(int charge, int capacity, int maxDurability) {
        if (maxDurability <= 1) {
            return 0;
        }
        int span = maxDurability - 1;
        if (capacity <= 0) {
            return span; // no capacity means no charge: fully drained.
        }
        int clamped = Math.max(0, Math.min(charge, capacity));
        double drained = 1.0 - (double) clamped / capacity;
        return (int) Math.round(drained * span);
    }
}
