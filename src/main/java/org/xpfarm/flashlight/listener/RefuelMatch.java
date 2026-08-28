/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.listener;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.Material;
import org.xpfarm.flashlight.fuel.FuelProfile;
import org.xpfarm.flashlight.fuel.FuelProfiles;

/**
 * The pure crafting-grid refuel decision, factored out of {@link RefuelListener} so the rule is
 * unit-testable with no Bukkit server.
 *
 * <p>The rule: a grid refuels a flashlight exactly when it holds <em>one</em> flashlight, <em>one</em>
 * resolvable fuel, and <em>nothing else non-empty</em>. Any other shape -- a non-fuel item present, a
 * second fuel, a second flashlight, a fuel with no flashlight, an empty grid, or a lone flashlight --
 * is no match. When matched, the resolved fuel id is returned so the listener can look up its {@link
 * FuelProfile} and rebuild the flashlight's state.
 *
 * <h2>Why this is server-free despite touching {@link Material}</h2>
 *
 * <p>The listener cannot pass its {@code ItemStack} matrix in -- an {@code ItemStack} reaches into
 * CraftBukkit and needs a running server. So the listener translates each grid slot into a plain
 * {@link Cell} first (empty, a flashlight, or some other item's {@link Material}), and this class
 * decides over those. {@link Material} is a plain enum, and fuel resolution is delegated to the
 * already-tested {@link FuelProfiles#forMaterial} (the single source of truth for the material-to-fuel
 * mapping, including {@code CHARCOAL} onto {@code coal}), so nothing here needs a server and the rule
 * is fully covered by {@code RefuelMatchTest}.
 */
public final class RefuelMatch {

    private RefuelMatch() {
        throw new AssertionError("no instances");
    }

    /**
     * One crafting-grid slot, as plain data the listener extracts from an {@code ItemStack}: an empty
     * slot, the flashlight being refuelled, or some other item identified only by its {@link
     * Material}. A flashlight carries no material here because its identity is a PDC marker, not its
     * base material, and it must never be mistaken for a fuel.
     */
    public static final class Cell {

        private static final Cell EMPTY = new Cell(false, null);
        private static final Cell FLASHLIGHT = new Cell(true, null);

        private final boolean flashlight;
        private final Material material;

        private Cell(boolean flashlight, Material material) {
            this.flashlight = flashlight;
            this.material = material;
        }

        /** An empty crafting slot. */
        public static Cell empty() {
            return EMPTY;
        }

        /** The flashlight being refuelled (identified by its PDC marker, not its material). */
        public static Cell flashlight() {
            return FLASHLIGHT;
        }

        /**
         * A non-flashlight item, identified by its base {@link Material}; whether it counts as a fuel
         * is decided by {@link FuelProfiles#forMaterial}.
         *
         * @throws NullPointerException if {@code material} is null
         */
        public static Cell item(Material material) {
            return new Cell(false, Objects.requireNonNull(material, "material"));
        }
    }

    /**
     * Decides whether {@code cells} form a valid refuel and, if so, returns the resolved fuel id.
     *
     * <p>Matches iff exactly one cell is a flashlight, exactly one is an item whose material {@link
     * FuelProfiles#forMaterial} resolves to a fuel, and every remaining cell is empty. A null element
     * in {@code cells} is treated as an empty slot ({@code CraftingInventory#getMatrix} yields null
     * for empty slots).
     *
     * @param cells the grid slots as plain data; must not be null (individual elements may be null)
     * @param fuels the fuel roster used to resolve materials; must not be null
     * @return the matched fuel id, or {@link Optional#empty()} for every non-matching grid
     * @throws NullPointerException if {@code cells} or {@code fuels} is null
     */
    public static Optional<String> match(List<Cell> cells, FuelProfiles fuels) {
        Objects.requireNonNull(cells, "cells");
        Objects.requireNonNull(fuels, "fuels");

        int flashlights = 0;
        int fuelCount = 0;
        String fuelId = null;
        for (Cell cell : cells) {
            if (cell == null || (!cell.flashlight && cell.material == null)) {
                continue; // empty slot
            }
            if (cell.flashlight) {
                flashlights++;
                continue;
            }
            Optional<FuelProfile> resolved = fuels.forMaterial(cell.material);
            if (resolved.isEmpty()) {
                return Optional.empty(); // a non-empty, non-flashlight, non-fuel item breaks the rule
            }
            fuelCount++;
            fuelId = resolved.get().id();
        }
        return flashlights == 1 && fuelCount == 1 ? Optional.of(fuelId) : Optional.empty();
    }
}
