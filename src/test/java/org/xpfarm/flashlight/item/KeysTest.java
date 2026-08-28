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

import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link Keys}: the namespaced-key and id constants that pin the item's on-disk and
 * resource-pack contract.
 *
 * <p>{@link NamespacedKey} construction does not touch CraftBukkit -- it is plain regex validation
 * over the namespace/key strings -- so every constant is asserted directly here, with no running
 * server. The single most important invariant, checked below, is that every key uses the explicit
 * {@code flashlight} namespace (never the plugin-derived one) and that {@link Keys#ITEM_MODEL_KEY}
 * stringifies to {@code flashlight:flashlight}, which must match the pack's future
 * {@code items/flashlight.json}.
 */
final class KeysTest {

    @Test
    void idMatchesBrief() {
        assertEquals("flashlight", Keys.ID);
    }

    @Test
    void itemModelKeyIsFlashlightFlashlight() {
        assertEquals("flashlight:flashlight", Keys.ITEM_MODEL_KEY.toString());
    }

    @Test
    void everyKeyUsesTheExplicitFlashlightNamespace() {
        for (NamespacedKey key : new NamespacedKey[] {
            Keys.ITEM_MODEL_KEY, Keys.ITEM_ID, Keys.FUEL_ID, Keys.CHARGE,
            Keys.CAPACITY, Keys.ON, Keys.VARIANT
        }) {
            assertEquals("flashlight", key.getNamespace(), key + " must use the flashlight namespace");
        }
    }

    @Test
    void pdcKeysMatchBrief() {
        assertEquals("flashlight:item_id", Keys.ITEM_ID.toString());
        assertEquals("flashlight:fuel", Keys.FUEL_ID.toString());
        assertEquals("flashlight:charge", Keys.CHARGE.toString());
        assertEquals("flashlight:capacity", Keys.CAPACITY.toString());
        assertEquals("flashlight:on", Keys.ON.toString());
        assertEquals("flashlight:variant", Keys.VARIANT.toString());
    }
}
