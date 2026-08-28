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

import org.junit.jupiter.api.Test;

class VariantCycleTest {

    @Test
    void nextTogglesDirectToGlow() {
        assertEquals(Variant.GLOW, VariantCycle.next(Variant.DIRECT));
    }

    @Test
    void nextTogglesGlowToDirect() {
        assertEquals(Variant.DIRECT, VariantCycle.next(Variant.GLOW));
    }

    @Test
    void idStringsAreExactStabilityContract() {
        assertEquals("direct", Variant.DIRECT.id());
        assertEquals("glow", Variant.GLOW.id());
    }

    @Test
    void fromIdRoundTripsDirect() {
        assertEquals(Variant.DIRECT, Variant.fromId(Variant.DIRECT.id()));
    }

    @Test
    void fromIdRoundTripsGlow() {
        assertEquals(Variant.GLOW, Variant.fromId(Variant.GLOW.id()));
    }

    @Test
    void fromIdNullFallsBackToDirect() {
        assertEquals(Variant.DIRECT, Variant.fromId(null));
    }

    @Test
    void fromIdGarbageFallsBackToDirect() {
        assertEquals(Variant.DIRECT, Variant.fromId("garbage"));
    }

    @Test
    void fromIdIsCaseSensitiveAndFallsBackToDirect() {
        assertEquals(Variant.DIRECT, Variant.fromId("GLOW"));
        assertEquals(Variant.DIRECT, Variant.fromId("Direct"));
    }
}
