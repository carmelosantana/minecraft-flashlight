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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link LightCellSelector}. Pure light-cell selection over a ray's ordered block
 * cells and an occupancy {@link Predicate}; no Bukkit, no server. Every branch of the Task 4
 * contract is pinned here.
 */
final class LightCellSelectorTest {

    /** Never-occluding: the whole ray is open air. */
    private static final Predicate<BlockPos> OPEN = pos -> false;

    /** A straight run of cells along +x from the origin, {@code count} long. */
    private static List<BlockPos> rayAlongX(int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> new BlockPos(i, 0, 0))
                .toList();
    }

    @Test
    void openPathReturnsFinalCell() {
        List<BlockPos> ray = rayAlongX(5);
        Optional<BlockPos> cell = LightCellSelector.selectCell(ray, OPEN);
        assertEquals(Optional.of(new BlockPos(4, 0, 0)), cell);
    }

    @Test
    void wallMidwayReturnsPassableCellJustBeforeOccluder() {
        List<BlockPos> ray = rayAlongX(6);
        // The occluder is the cell at index 3; the last passable reached before it is index 2.
        Predicate<BlockPos> occluding = Set.of(new BlockPos(3, 0, 0))::contains;
        Optional<BlockPos> cell = LightCellSelector.selectCell(ray, occluding);
        assertEquals(Optional.of(new BlockPos(2, 0, 0)), cell);
    }

    @Test
    void occluderAtIndexZeroReturnsEmpty() {
        List<BlockPos> ray = rayAlongX(4);
        Predicate<BlockPos> occluding = Set.of(new BlockPos(0, 0, 0))::contains;
        Optional<BlockPos> cell = LightCellSelector.selectCell(ray, occluding);
        assertTrue(cell.isEmpty(), "blocked at the source places no light");
    }

    @Test
    void emptyRayReturnsEmpty() {
        Optional<BlockPos> cell = LightCellSelector.selectCell(List.of(), OPEN);
        assertTrue(cell.isEmpty());
    }

    @Test
    void singlePassableCellReturnsThatCell() {
        List<BlockPos> ray = List.of(new BlockPos(7, 2, -3));
        Optional<BlockPos> cell = LightCellSelector.selectCell(ray, OPEN);
        assertEquals(Optional.of(new BlockPos(7, 2, -3)), cell);
    }

    @Test
    void nonOccludingCellAfterAnOccluderIsNeverChosen() {
        List<BlockPos> ray = rayAlongX(6);
        // Occluder at index 2; index 5 is open air but sits behind the wall and must not be chosen.
        Predicate<BlockPos> occluding = Set.of(new BlockPos(2, 0, 0))::contains;
        Optional<BlockPos> cell = LightCellSelector.selectCell(ray, occluding);
        assertEquals(Optional.of(new BlockPos(1, 0, 0)), cell);
        assertFalse(cell.filter(p -> p.x() >= 2).isPresent(), "no cell at or past the wall");
    }
}
