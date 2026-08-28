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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.xpfarm.flashlight.config.FlashlightConfig;
import org.xpfarm.flashlight.fuel.FuelProfile;
import org.xpfarm.flashlight.item.FlashlightItem;
import org.xpfarm.flashlight.item.FlashlightState;

/**
 * Dynamic crafting-grid refuel: a flashlight beside one fuel item produces a full flashlight of the
 * same variant, filled from that fuel. Not a registered recipe (the body recipe is; see {@code
 * FlashlightRecipes}) -- the result is computed live because it depends on the input flashlight's
 * persisted state.
 *
 * <p>A thin live-server shell (gate 7a). The whole decision -- "exactly one flashlight, exactly one
 * resolvable fuel, everything else empty -> which fuel?" -- is the pure, unit-tested {@link
 * RefuelMatch}; this class only translates the {@link CraftingInventory} matrix into {@link
 * RefuelMatch.Cell}s, and on a match rebuilds the result stack via {@link FlashlightState#refuelled}.
 * Building or mutating an {@code ItemStack} needs a running server, so the matrix read and the result
 * write are verified at gate 7a, not in JUnit.
 *
 * <h2>Consumption is vanilla</h2>
 *
 * <p>This handler only sets the preview result. When the player takes it, the follow-up {@code
 * CraftItemEvent} consumes one of each input the way it does for any shapeless craft, so no extra
 * consumption handling is needed here. Confirmed at gate 7a.
 *
 * <h2>Non-matching grids are left untouched</h2>
 *
 * <p>On no match the handler returns without calling {@code setResult}, leaving whatever result the
 * server already computed (null for a flashlight-plus-fuel grid, which matches no registered recipe).
 * A player without {@code flashlight.craft} is treated as a non-match, so the refuel result never
 * appears for them.
 */
public final class RefuelListener implements Listener {

    private final FlashlightConfig config;

    /**
     * @param config the validated config; its {@link FlashlightConfig#fuels()} roster resolves the
     *     fuel and supplies its runtime. Must not be null.
     */
    public RefuelListener(FlashlightConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        CraftingInventory inventory = event.getInventory();
        ItemStack[] matrix = inventory.getMatrix();

        List<RefuelMatch.Cell> cells = new ArrayList<>(matrix.length);
        ItemStack flashlight = null;
        for (ItemStack slot : matrix) {
            if (slot == null || slot.getType().isAir()) {
                cells.add(RefuelMatch.Cell.empty());
            } else if (FlashlightItem.isFlashlight(slot)) {
                cells.add(RefuelMatch.Cell.flashlight());
                flashlight = slot;
            } else {
                cells.add(RefuelMatch.Cell.item(slot.getType()));
            }
        }

        Optional<String> matched = RefuelMatch.match(cells, config.fuels());
        if (matched.isEmpty()) {
            return; // non-matching grid: leave the result untouched
        }
        // A match guarantees exactly one flashlight cell, so `flashlight` was assigned above.
        if (!canCraft(event)) {
            return; // no permission: treat as a non-match, no refuel result
        }
        Optional<FuelProfile> fuel = config.fuels().byId(matched.get());
        if (fuel.isEmpty()) {
            return; // the roster changed under us; nothing to load
        }

        FlashlightState refuelled = FlashlightItem.readState(flashlight).refuelled(fuel.get())
                .withOn(false); // a fresh refuel is never already lit; variant is carried by refuelled()
        ItemStack result = flashlight.clone();
        FlashlightItem.writeState(result, refuelled);
        FlashlightItem.applyDurabilityBar(result, refuelled);
        inventory.setResult(result);
    }

    /** Whether the crafter may refuel -- gated on {@code flashlight.craft}. */
    private static boolean canCraft(PrepareItemCraftEvent event) {
        List<HumanEntity> viewers = event.getViewers();
        if (viewers.isEmpty()) {
            return false;
        }
        // The crafter is the viewer of the crafting window; a shared window has a single human viewer.
        return viewers.get(0).hasPermission("flashlight.craft");
    }
}
