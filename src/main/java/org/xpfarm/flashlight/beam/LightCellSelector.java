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

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Chooses which air cell the {@code minecraft:light} block goes in, given the ray's path through
 * block cells and which cells are occluding.
 *
 * <p>Pure: the caller (Task 9) supplies {@code rayCells} ordered from the eye outward and an
 * occupancy test; this class holds no Bukkit world access, so it is fully unit-testable.
 */
public final class LightCellSelector {

    private LightCellSelector() {
    }

    /**
     * Walks {@code rayCells} from the origin (index 0) outward and picks the air cell the light
     * block belongs in.
     *
     * <ul>
     *   <li>Returns the last cell that is not occluding and is reached <em>before</em> the first
     *       occluder — the passable air cell just in front of the wall the ray hit.
     *   <li>If no cell is occluding, returns the final cell (the beam reached max range in open
     *       air).
     *   <li>If the first cell is occluding, returns {@link Optional#empty()} — blocked at the
     *       source, so place no light.
     *   <li>An empty {@code rayCells} returns {@link Optional#empty()}.
     * </ul>
     *
     * @param rayCells  the ray's block cells, ordered from the eye outward
     * @param occluding {@code true} for a cell that blocks the beam
     * @return the chosen air cell, or empty when the beam is blocked at the source or the ray is
     *     empty
     */
    public static Optional<BlockPos> selectCell(List<BlockPos> rayCells, Predicate<BlockPos> occluding) {
        BlockPos lastPassable = null;
        for (BlockPos cell : rayCells) {
            if (occluding.test(cell)) {
                break;
            }
            lastPassable = cell;
        }
        return Optional.ofNullable(lastPassable);
    }
}
