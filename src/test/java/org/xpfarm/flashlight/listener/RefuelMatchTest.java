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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.xpfarm.flashlight.fuel.FuelProfiles;
import org.xpfarm.flashlight.listener.RefuelMatch.Cell;

/**
 * Unit tests for {@link RefuelMatch}: the pure crafting-grid refuel decision. A grid refuels exactly
 * when it holds one flashlight, one resolvable fuel, and nothing else non-empty; every other shape
 * yields no match. Fuel resolution is delegated to the already-tested {@link FuelProfiles#forMaterial}
 * (which maps {@code CHARCOAL} onto {@code coal}), so this class is server-free: {@link Material} is a
 * plain enum and {@link FuelProfiles#defaults()} builds without a Bukkit server.
 */
final class RefuelMatchTest {

    private final FuelProfiles fuels = FuelProfiles.defaults();

    @Test
    void flashlightPlusCoalMatchesCoal() {
        assertEquals(
                Optional.of("coal"),
                RefuelMatch.match(List.of(Cell.flashlight(), Cell.item(Material.COAL)), fuels));
    }

    @Test
    void flashlightPlusCharcoalMatchesCoal() {
        assertEquals(
                Optional.of("coal"),
                RefuelMatch.match(List.of(Cell.flashlight(), Cell.item(Material.CHARCOAL)), fuels));
    }

    @Test
    void flashlightPlusGlowstoneDustMatchesGlowstoneDust() {
        assertEquals(
                Optional.of("glowstone_dust"),
                RefuelMatch.match(
                        List.of(Cell.flashlight(), Cell.item(Material.GLOWSTONE_DUST)), fuels));
    }

    @Test
    void flashlightPlusRedstoneMatchesRedstone() {
        assertEquals(
                Optional.of("redstone"),
                RefuelMatch.match(List.of(Cell.flashlight(), Cell.item(Material.REDSTONE)), fuels));
    }

    @Test
    void flashlightPlusAmethystShardMatchesAmethystShard() {
        assertEquals(
                Optional.of("amethyst_shard"),
                RefuelMatch.match(
                        List.of(Cell.flashlight(), Cell.item(Material.AMETHYST_SHARD)), fuels));
    }

    @Test
    void restOfTheGridMayBeEmpty() {
        // A 3x3 grid with the flashlight and fuel placed anywhere and every other slot empty.
        List<Cell> grid = List.of(
                Cell.empty(), Cell.empty(), Cell.empty(),
                Cell.empty(), Cell.flashlight(), Cell.empty(),
                Cell.empty(), Cell.item(Material.REDSTONE), Cell.empty());
        assertEquals(Optional.of("redstone"), RefuelMatch.match(grid, fuels));
    }

    @Test
    void flashlightPlusNonFuelItemDoesNotMatch() {
        assertTrue(RefuelMatch.match(
                List.of(Cell.flashlight(), Cell.item(Material.DIRT)), fuels).isEmpty());
    }

    @Test
    void flashlightPlusTwoFuelsDoesNotMatch() {
        assertTrue(RefuelMatch.match(
                List.of(Cell.flashlight(), Cell.item(Material.COAL), Cell.item(Material.REDSTONE)),
                fuels).isEmpty());
    }

    @Test
    void twoFlashlightsDoNotMatch() {
        assertTrue(RefuelMatch.match(
                List.of(Cell.flashlight(), Cell.flashlight(), Cell.item(Material.COAL)),
                fuels).isEmpty());
    }

    @Test
    void fuelWithoutAFlashlightDoesNotMatch() {
        assertTrue(RefuelMatch.match(List.of(Cell.item(Material.COAL)), fuels).isEmpty());
    }

    @Test
    void emptyGridDoesNotMatch() {
        assertTrue(RefuelMatch.match(
                List.of(Cell.empty(), Cell.empty(), Cell.empty()), fuels).isEmpty());
        assertTrue(RefuelMatch.match(List.of(), fuels).isEmpty());
    }

    @Test
    void flashlightAloneDoesNotMatch() {
        assertTrue(RefuelMatch.match(List.of(Cell.flashlight()), fuels).isEmpty());
    }

    @Test
    void flashlightPlusFuelPlusJunkDoesNotMatch() {
        // The fuel is resolvable, but the extra non-empty junk item breaks "everything else empty".
        assertTrue(RefuelMatch.match(
                List.of(Cell.flashlight(), Cell.item(Material.COAL), Cell.item(Material.STONE)),
                fuels).isEmpty());
    }

    @Test
    void nullCellsAreTreatedAsEmpty() {
        // getMatrix() yields null for empty slots; a null Cell must not blow up the scan.
        List<Cell> grid = java.util.Arrays.asList(Cell.flashlight(), Cell.item(Material.COAL), null);
        assertEquals(Optional.of("coal"), RefuelMatch.match(grid, fuels));
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThrows(NullPointerException.class, () -> RefuelMatch.match(null, fuels));
        assertThrows(NullPointerException.class,
                () -> RefuelMatch.match(List.of(Cell.flashlight()), null));
    }

    @Test
    void cellItemRejectsNullMaterial() {
        assertThrows(NullPointerException.class, () -> Cell.item(null));
    }
}
