/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.light;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link BeamTickPolicy}: the idle gate and the unchanged-light no-op. */
final class BeamTickPolicyTest {

    private static final BlockKey CELL = new BlockKey("world", 1, 64, 2);
    private static final BlockKey OTHER = new BlockKey("world", 1, 65, 2);

    @Test
    void idleWhenNothingIsLitPlacedOrPendingOffTheDiscoveryCadence() {
        assertTrue(BeamTickPolicy.isIdle(0, 0, false, 1));
        assertTrue(BeamTickPolicy.isIdle(0, 0, false, 19));
    }

    @Test
    void notIdleWhileAnythingNeedsWork() {
        assertFalse(BeamTickPolicy.isIdle(1, 0, false, 1));
        assertFalse(BeamTickPolicy.isIdle(0, 1, false, 1));
        assertFalse(BeamTickPolicy.isIdle(0, 0, true, 1));
    }

    @Test
    void discoveryRunsAboutOncePerInterval() {
        long interval = BeamTickPolicy.DISCOVERY_INTERVAL_TICKS;
        assertFalse(BeamTickPolicy.isIdle(0, 0, false, interval));
        assertTrue(BeamTickPolicy.isDiscoveryTick(interval * 3));
        int discoveries = 0;
        for (long t = 1; t <= interval * 10; t++) {
            if (BeamTickPolicy.isDiscoveryTick(t)) {
                discoveries++;
            }
        }
        assertTrue(discoveries == 10);
    }

    @Test
    void sameCellSameLevelStillLitIsUnchanged() {
        assertTrue(BeamTickPolicy.isLightUnchanged(Optional.of(CELL), CELL, true, 12, 12));
    }

    @Test
    void anyDifferenceNeedsARewrite() {
        assertFalse(BeamTickPolicy.isLightUnchanged(Optional.empty(), CELL, true, 12, 12));
        assertFalse(BeamTickPolicy.isLightUnchanged(Optional.of(OTHER), CELL, true, 12, 12));
        assertFalse(BeamTickPolicy.isLightUnchanged(Optional.of(CELL), CELL, false, 12, 12));
        assertFalse(BeamTickPolicy.isLightUnchanged(Optional.of(CELL), CELL, true, null, 12));
        assertFalse(BeamTickPolicy.isLightUnchanged(Optional.of(CELL), CELL, true, 11, 12));
    }
}
