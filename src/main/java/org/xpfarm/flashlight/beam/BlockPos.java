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
 * A plain, Bukkit-free integer block coordinate so light-cell selection stays pure and
 * unit-testable.
 *
 * <p>Deliberately not {@code org.bukkit.block.Block} or {@code org.bukkit.Location}: this record
 * keeps the selection logic free of any server type. Bridging to and from Bukkit happens at the
 * edges (later tasks).
 *
 * @param x the block x coordinate
 * @param y the block y coordinate
 * @param z the block z coordinate
 */
public record BlockPos(int x, int y, int z) {
}
