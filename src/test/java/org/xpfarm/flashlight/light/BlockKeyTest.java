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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BlockKey}: {@link BlockKey#format()}/{@link BlockKey#parse(String)}
 * round-trip and the total, never-throwing parse. Pure — no Bukkit, no server.
 */
final class BlockKeyTest {

    @Test
    void formatRendersCanonicalWorldCommaXYZ() {
        assertEquals("world,1,2,3", new BlockKey("world", 1, 2, 3).format());
    }

    @Test
    void formatKeepsNegativeCoordinateSigns() {
        assertEquals("nether,-10,64,-2048", new BlockKey("nether", -10, 64, -2048).format());
    }

    @Test
    void parseRoundTripsASimpleKey() {
        BlockKey key = new BlockKey("world", 1, 2, 3);
        assertEquals(Optional.of(key), BlockKey.parse(key.format()));
    }

    @Test
    void parseRoundTripsNegativeCoordinates() {
        BlockKey key = new BlockKey("the_end", -5, -60, 7);
        assertEquals(Optional.of(key), BlockKey.parse(key.format()));
    }

    @Test
    void parseSplitsFromTheRightSoCommaWorldNamesRoundTrip() {
        BlockKey key = new BlockKey("my,weird,world", 4, 5, 6);
        String formatted = key.format();
        assertEquals("my,weird,world,4,5,6", formatted);
        assertEquals(Optional.of(key), BlockKey.parse(formatted));
    }

    @Test
    void parseRejectsTooFewFields() {
        assertTrue(BlockKey.parse("world,1,2").isEmpty());
        assertTrue(BlockKey.parse("world,1").isEmpty());
        assertTrue(BlockKey.parse("world").isEmpty());
    }

    @Test
    void parseRejectsNonIntegerCoordinates() {
        assertTrue(BlockKey.parse("world,1,x,3").isEmpty());
        assertTrue(BlockKey.parse("world,1.5,2,3").isEmpty());
    }

    @Test
    void parseRejectsEmptyWorld() {
        assertTrue(BlockKey.parse(",1,2,3").isEmpty());
    }

    @Test
    void parseRejectsNullAndEmpty() {
        assertTrue(BlockKey.parse(null).isEmpty());
        assertTrue(BlockKey.parse("").isEmpty());
    }

    @Test
    void parseNeverThrowsOnGarbage() {
        // Must degrade to empty rather than propagate any exception.
        assertTrue(BlockKey.parse(",,,").isEmpty());
        assertTrue(BlockKey.parse("world,,,").isEmpty());
        assertTrue(BlockKey.parse("   ").isEmpty());
    }
}
