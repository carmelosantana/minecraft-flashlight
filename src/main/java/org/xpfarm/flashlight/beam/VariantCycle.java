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
 * Pure state machine for cycling a flashlight's {@link Variant}.
 *
 * <p>With only two variants the cycle is a toggle: {@link Variant#DIRECT} &harr;
 * {@link Variant#GLOW}.
 */
public final class VariantCycle {

    private VariantCycle() {
    }

    /**
     * Returns the next variant in the cycle, toggling between the two modes.
     *
     * @param current the current variant
     * @return {@link Variant#GLOW} when {@code current} is {@link Variant#DIRECT}, otherwise
     *     {@link Variant#DIRECT}
     */
    public static Variant next(Variant current) {
        return current == Variant.DIRECT ? Variant.GLOW : Variant.DIRECT;
    }
}
