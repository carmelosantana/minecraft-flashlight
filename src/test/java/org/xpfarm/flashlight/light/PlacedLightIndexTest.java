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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link PlacedLightIndex}: exactly one light cell per owner, with the forward and
 * reverse maps kept consistent through put/remove. Pure — no Bukkit, no server.
 */
final class PlacedLightIndexTest {

    private final UUID ownerA = UUID.randomUUID();
    private final UUID ownerB = UUID.randomUUID();

    @Test
    void putThenGetReturnsTheCell() {
        PlacedLightIndex index = new PlacedLightIndex();
        BlockKey cell = new BlockKey("world", 1, 2, 3);
        index.put(ownerA, cell);
        assertEquals(Optional.of(cell), index.get(ownerA));
        assertTrue(index.contains(cell));
        assertEquals(1, index.size());
    }

    @Test
    void putReplacesTheOwnersPreviousCellAndOldReverseEntryIsGone() {
        PlacedLightIndex index = new PlacedLightIndex();
        BlockKey oldCell = new BlockKey("world", 1, 2, 3);
        BlockKey newCell = new BlockKey("world", 4, 5, 6);
        index.put(ownerA, oldCell);
        index.put(ownerA, newCell);

        assertEquals(Optional.of(newCell), index.get(ownerA));
        assertFalse(index.contains(oldCell), "old reverse entry must be dropped");
        assertTrue(index.contains(newCell));
        assertEquals(1, index.size(), "an owner still holds exactly one cell");
    }

    @Test
    void removeDropsBothMaps() {
        PlacedLightIndex index = new PlacedLightIndex();
        BlockKey cell = new BlockKey("world", 7, 8, 9);
        index.put(ownerA, cell);
        index.remove(ownerA);

        assertTrue(index.get(ownerA).isEmpty());
        assertFalse(index.contains(cell));
        assertEquals(0, index.size());
    }

    @Test
    void removeIsANoOpForAnUnknownOwner() {
        PlacedLightIndex index = new PlacedLightIndex();
        index.remove(ownerA);
        assertEquals(0, index.size());
    }

    @Test
    void getReturnsEmptyForAnUnknownOwner() {
        PlacedLightIndex index = new PlacedLightIndex();
        assertTrue(index.get(ownerA).isEmpty());
    }

    @Test
    void twoOwnersAreIndependent() {
        PlacedLightIndex index = new PlacedLightIndex();
        BlockKey cellA = new BlockKey("world", 1, 2, 3);
        BlockKey cellB = new BlockKey("world", 4, 5, 6);
        index.put(ownerA, cellA);
        index.put(ownerB, cellB);

        assertEquals(Optional.of(cellA), index.get(ownerA));
        assertEquals(Optional.of(cellB), index.get(ownerB));
        assertEquals(2, index.size());

        index.remove(ownerA);
        assertTrue(index.get(ownerA).isEmpty());
        assertEquals(Optional.of(cellB), index.get(ownerB), "removing A must not touch B");
        assertFalse(index.contains(cellA));
        assertTrue(index.contains(cellB));
    }

    @Test
    void removeByAnOwnerThatNoLongerHoldsTheSharedCellLeavesTheClaimantIntact() {
        // Two beams can physically land on the same cell: put(A) then put(B) makes B the reverse
        // claimant. A's later remove must not drop the shared cell's reverse entry (fail-closed,
        // spec section 6) -- only the owner that currently owns the cell may clear it.
        PlacedLightIndex index = new PlacedLightIndex();
        BlockKey shared = new BlockKey("world", 1, 2, 3);
        index.put(ownerA, shared);
        index.put(ownerB, shared);

        index.remove(ownerA);

        assertTrue(index.contains(shared), "B still claims the shared cell after A removes");
        assertEquals(Optional.of(shared), index.get(ownerB), "B's forward mapping is untouched");
        assertTrue(index.get(ownerA).isEmpty(), "A's own forward mapping is gone");
    }

    @Test
    void allReturnsAnUnmodifiableCopy() {
        PlacedLightIndex index = new PlacedLightIndex();
        BlockKey cell = new BlockKey("world", 1, 2, 3);
        index.put(ownerA, cell);

        Collection<BlockKey> all = index.all();
        assertEquals(1, all.size());
        assertTrue(all.contains(cell));
        assertThrows(UnsupportedOperationException.class,
                () -> all.add(new BlockKey("world", 9, 9, 9)));

        // A copy: later mutation of the index does not change the returned collection.
        index.remove(ownerA);
        assertEquals(1, all.size());
    }

    @Test
    void snapshotIsAnIndependentCopy() {
        PlacedLightIndex index = new PlacedLightIndex();
        BlockKey cell = new BlockKey("world", 1, 2, 3);
        index.put(ownerA, cell);

        Map<UUID, BlockKey> snapshot = index.snapshot();
        assertEquals(1, snapshot.size());
        assertEquals(cell, snapshot.get(ownerA));

        index.remove(ownerA);
        assertEquals(1, snapshot.size(), "snapshot must not track later mutation");
    }

    @Test
    void containsIsFalseForAnUnknownCell() {
        PlacedLightIndex index = new PlacedLightIndex();
        assertFalse(index.contains(new BlockKey("world", 0, 0, 0)));
    }
}
