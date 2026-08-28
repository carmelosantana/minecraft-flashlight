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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ItemRegistry}'s id-to-definition lookup.
 *
 * <p>These tests call {@link ItemRegistry#factory(String)}, never invoking a present factory, so
 * nothing here calls {@link FlashlightItem#build()} or touches CraftBukkit -- {@code create()} is
 * only exercised for the ids that resolve to an empty result. That keeps the lookup logic (unknown
 * id empty, null id empty, known id present) genuinely server-free, per the task brief.
 */
final class ItemRegistryTest {

    @Test
    void unknownIdReturnsEmpty() {
        assertFalse(ItemRegistry.factory("does_not_exist").isPresent());
        assertFalse(ItemRegistry.create("does_not_exist").isPresent());
    }

    @Test
    void nullIdReturnsEmptyRatherThanThrowing() {
        // DEFINITIONS is a Map.of(...), whose get(null) throws NullPointerException rather than
        // returning null -- factory() must guard against that to keep its documented contract.
        assertFalse(ItemRegistry.factory(null).isPresent());
        assertFalse(ItemRegistry.create(null).isPresent());
    }

    @Test
    void knownIdReturnsPresentFactory() {
        assertTrue(ItemRegistry.factory(Keys.ID).isPresent());
    }

    @Test
    void idsContainsFlashlight() {
        assertTrue(ItemRegistry.ids().contains(Keys.ID));
        assertEquals(1, ItemRegistry.ids().size(), "only one item is registered as of this task");
    }
}
