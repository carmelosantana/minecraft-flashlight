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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The in-memory register of <em>where</em> each owner's current light cell is.
 *
 * <p>Unlike tnt-library's {@code PlacedBombIndex} (which holds many placed blocks per world), a
 * Flashlight beam owns <strong>exactly one</strong> light cell at a time — the single
 * {@code minecraft:light} block the beam currently projects. Moving the beam replaces that cell.
 * Because those light blocks are transient and invisible, this index also feeds
 * {@link LightPositionStore} so a genuine startup sweep can clear cells a hard crash would otherwise
 * orphan.
 *
 * <p>Backed by two maps kept mutually consistent: a forward {@code Map<UUID owner, BlockKey>} and a
 * reverse {@code Map<BlockKey, UUID>}. {@link #put(UUID, BlockKey)} first drops the owner's previous
 * reverse entry so a stale cell can never be reported {@linkplain #contains(BlockKey) present}.
 *
 * <p>Not thread-safe by design: all access is on the server main thread (interact and tick events),
 * so no synchronization is needed. Pure logic — no {@code org.bukkit} calls — so it is fully
 * unit-testable headless.
 */
public final class PlacedLightIndex {

    private final Map<UUID, BlockKey> byOwner = new HashMap<>();
    private final Map<BlockKey, UUID> byCell = new HashMap<>();

    /**
     * Records {@code cell} as {@code owner}'s current light cell, replacing any previous cell for
     * that owner and keeping both maps consistent (the previous reverse entry is removed).
     *
     * @param owner the beam owner
     * @param cell  the owner's current light cell
     * @throws NullPointerException if {@code owner} or {@code cell} is {@code null}
     */
    public void put(UUID owner, BlockKey cell) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(cell, "cell");
        BlockKey previous = byOwner.put(owner, cell);
        if (previous != null) {
            byCell.remove(previous);
        }
        byCell.put(cell, owner);
    }

    /**
     * The owner's current light cell, or empty if the owner holds none.
     *
     * @param owner the beam owner (may be {@code null})
     * @return the owner's cell, or empty
     */
    public Optional<BlockKey> get(UUID owner) {
        if (owner == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byOwner.get(owner));
    }

    /**
     * Removes the owner's cell from both maps; a no-op if the owner holds none.
     *
     * <p>Fail-closed shared-cell guard (spec &sect;6): two beams can physically land on the same
     * cell, so a later {@link #put(UUID, BlockKey)} may have made a <em>different</em> owner the
     * reverse claimant of this owner's cell. The reverse entry is therefore dropped only when this
     * owner still owns it ({@code byCell.get(previous) == owner}); otherwise the current claimant's
     * mapping is left intact so the 1:1 reverse map can never be corrupted by a stale remove.
     *
     * @param owner the beam owner (may be {@code null})
     */
    public void remove(UUID owner) {
        if (owner == null) {
            return;
        }
        BlockKey previous = byOwner.remove(owner);
        if (previous != null && owner.equals(byCell.get(previous))) {
            byCell.remove(previous);
        }
    }

    /**
     * Whether any owner currently holds {@code cell}.
     *
     * @param cell the cell to test (may be {@code null})
     * @return {@code true} if the cell is a current light cell
     */
    public boolean contains(BlockKey cell) {
        return cell != null && byCell.containsKey(cell);
    }

    /**
     * An unmodifiable snapshot copy of every current light cell — safe to iterate while the index
     * mutates.
     *
     * @return an unmodifiable copy of all current cells
     */
    public Collection<BlockKey> all() {
        return Collections.unmodifiableCollection(new ArrayList<>(byOwner.values()));
    }

    /**
     * An independent copy of the owner&rarr;cell mapping — the input {@link LightPositionStore#save}
     * takes for the startup sweep. Later mutation of the index does not affect the returned map.
     *
     * @return a copy of the owner&rarr;cell mapping
     */
    public Map<UUID, BlockKey> snapshot() {
        return new HashMap<>(byOwner);
    }

    /**
     * The number of owners currently holding a light cell (which equals the number of cells).
     *
     * @return the entry count
     */
    public int size() {
        return byOwner.size();
    }
}
