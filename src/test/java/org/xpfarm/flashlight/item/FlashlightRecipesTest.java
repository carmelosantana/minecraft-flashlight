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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the plain shape/ingredient data {@link FlashlightRecipes} exposes with no Bukkit
 * server needed.
 *
 * <p>{@link FlashlightRecipes#build()}, {@link FlashlightRecipes#register(org.bukkit.plugin.Plugin)}
 * and {@link FlashlightRecipes#unregister(org.bukkit.plugin.Plugin)} are <strong>not</strong>
 * covered here: {@code build()} constructs a {@link org.bukkit.inventory.ShapedRecipe} via {@link
 * FlashlightItem#build()}, which reaches into CraftBukkit and throws with no server present, and
 * {@code register}/{@code unregister} need a real {@link org.bukkit.plugin.Plugin} to reach a
 * {@link org.bukkit.Server}. There is no MockBukkit dependency in this project; those paths are
 * exercised at gate 7a on a real server, exactly as {@link FlashlightItem#build()} is.
 *
 * <p>{@link FlashlightRecipes#key()}, by contrast, <strong>is</strong> covered: it builds a {@link
 * org.bukkit.NamespacedKey} through the two-string constructor, which needs no server.
 */
final class FlashlightRecipesTest {

    @Test
    void keyUsesTheExplicitFlashlightNamespaceAndBodyValue() {
        // Must read "flashlight:flashlight_body", distinct from the item-model key
        // "flashlight:flashlight" (Keys.ITEM_MODEL_KEY) so the recipe key does not collide with it.
        assertEquals("flashlight:flashlight_body", FlashlightRecipes.key().toString());
    }

    @Test
    void keyIsDistinctFromTheItemModelKey() {
        assertFalse(
                FlashlightRecipes.key().equals(Keys.ITEM_MODEL_KEY),
                "recipe key must not collide with the flashlight:flashlight item-model key");
    }

    @Test
    void shapeMatchesBrief() {
        assertArrayEquals(new String[] {"CGC", "CRC", "CBC"}, FlashlightRecipes.SHAPE_ROWS);
    }

    @Test
    void shapeIsExactlyThreeRowsOfThreeChars() {
        assertEquals(3, FlashlightRecipes.SHAPE_ROWS.length, "a 3x3 recipe has 3 rows");
        for (String row : FlashlightRecipes.SHAPE_ROWS) {
            assertEquals(3, row.length(), "each row of a 3x3 recipe is 3 chars: '" + row + "'");
        }
    }

    @Test
    void ingredientsMatchBrief() {
        assertEquals(4, FlashlightRecipes.INGREDIENTS.size());
        assertEquals(Material.COPPER_INGOT, FlashlightRecipes.INGREDIENTS.get('C'));
        assertEquals(Material.GLASS_PANE, FlashlightRecipes.INGREDIENTS.get('G'));
        assertEquals(Material.REDSTONE, FlashlightRecipes.INGREDIENTS.get('R'));
        assertEquals(Material.TORCH, FlashlightRecipes.INGREDIENTS.get('B'));
    }

    @Test
    void everyShapeCharHasAnIngredientAndNoneIsAirFiller() {
        for (char c : String.join("", FlashlightRecipes.SHAPE_ROWS).toCharArray()) {
            if (c == ' ') {
                continue;
            }
            // Every non-space character in the shape must be a mapped ingredient -- no filler
            // character silently falls through to Material.AIR, which Bukkit errors on.
            assertTrue(
                    FlashlightRecipes.INGREDIENTS.containsKey(c),
                    "shape character '" + c + "' has no mapped ingredient");
        }
        assertFalse(
                FlashlightRecipes.INGREDIENTS.containsValue(Material.AIR),
                "no ingredient may be Material.AIR filler");
    }

    @Test
    void ingredientsHasNoKeysAbsentFromTheShape() {
        String shape = String.join("", FlashlightRecipes.SHAPE_ROWS);
        for (char c : FlashlightRecipes.INGREDIENTS.keySet()) {
            assertTrue(
                    shape.indexOf(c) >= 0,
                    "ingredient key '" + c + "' does not appear in the shape");
        }
    }
}
