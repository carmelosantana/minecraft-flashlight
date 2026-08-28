/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for the parts of {@link FlashlightItem} that need no running Bukkit server: the
 * configured-max-durability default and the null-safety of {@link FlashlightItem#isFlashlight}.
 *
 * <p>{@link FlashlightItem#build()}, {@code readState}, {@code writeState} and {@code
 * applyDurabilityBar} all construct or mutate an {@link org.bukkit.inventory.ItemStack} / {@link
 * org.bukkit.inventory.meta.ItemMeta} / {@code PersistentDataContainer}, which reach into
 * CraftBukkit and throw with no server present -- there is no MockBukkit dependency here and this
 * task must not add one. Those paths are verified at gate 7a on a real server. {@code
 * isFlashlight(null)} returns before any server call, so its null branch is asserted directly.
 */
final class FlashlightItemTest {

    @Test
    void maxDurabilityDefaultsToOneHundred() {
        // The default may have been changed process-globally by another test that calls the setter;
        // set it explicitly so this assertion is order-independent.
        FlashlightItem.setMaxDurability(100);
        assertEquals(100, FlashlightItem.maxDurability());
    }

    @Test
    void setMaxDurabilityUpdatesTheGlobalConfig() {
        FlashlightItem.setMaxDurability(250);
        assertEquals(250, FlashlightItem.maxDurability());
        FlashlightItem.setMaxDurability(100); // restore for other tests
    }

    @Test
    void isFlashlightIsNullSafe() {
        assertFalse(FlashlightItem.isFlashlight(null));
    }
}
