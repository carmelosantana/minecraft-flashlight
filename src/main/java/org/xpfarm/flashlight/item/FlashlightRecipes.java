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

import java.util.Map;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.Plugin;

/**
 * The copper-themed 3x3 crafting recipe that yields an empty {@link FlashlightItem}.
 *
 * <pre>
 * C G C   C = Material.COPPER_INGOT  (the casing)
 * C R C   G = Material.GLASS_PANE    (the lens)
 * C B C   R = Material.REDSTONE      (the wiring)
 *         B = Material.TORCH         (the "bulb")
 * </pre>
 *
 * <p>The copper body follows design section 9. The output is the fully built {@link
 * FlashlightItem#build()} stack, so the PDC marker, item model and initial {@link FlashlightState}
 * are present on the crafted result by construction -- nothing is propagated from the ingredients.
 *
 * <h2>Refuel is not a recipe</h2>
 *
 * <p>This class registers only the body recipe. Refuelling a flashlight is <strong>not</strong> a
 * registered {@link ShapedRecipe}; it is handled dynamically by a later listener task (Task 11), so
 * it does not appear here.
 *
 * <h2>Registration and the config gate belong to a later task</h2>
 *
 * <p>{@link #register(Plugin)} and {@link #unregister(Plugin)} exist so a later wiring task can call
 * them from the plugin lifecycle. The {@code recipe.enabled} config gate is applied by the plugin
 * (Task 15), not by this class -- {@code FlashlightPlugin} is untouched by this task.
 */
public final class FlashlightRecipes {

    /**
     * The recipe shape, as plain data -- one row per array element, in reading order. Kept separate
     * from {@link #build()} so the shape itself is assertable in a JUnit test with no Bukkit server:
     * constructing a {@link ShapedRecipe} requires one, but referencing {@link Material} constants
     * and building this array does not.
     */
    public static final String[] SHAPE_ROWS = {"CGC", "CRC", "CBC"};

    /**
     * Ingredient-character to {@link Material} mapping, as plain data: copper casing, glass lens,
     * redstone wiring, torch "bulb". See {@link #SHAPE_ROWS}.
     */
    public static final Map<Character, Material> INGREDIENTS =
            Map.of(
                    'C', Material.COPPER_INGOT,
                    'G', Material.GLASS_PANE,
                    'R', Material.REDSTONE,
                    'B', Material.TORCH);

    private FlashlightRecipes() {
        throw new AssertionError("no instances");
    }

    /**
     * The key this recipe is registered under: {@code flashlight:flashlight_body}.
     *
     * <p>Built with the explicit two-string {@link NamespacedKey#NamespacedKey(String, String)}
     * constructor, following the {@link Keys} rule. The value is {@code flashlight_body}, distinct
     * from the item-model key {@link Keys#ITEM_MODEL_KEY} ({@code flashlight:flashlight}), so the
     * recipe key does not collide with it.
     */
    public static NamespacedKey key() {
        return new NamespacedKey("flashlight", "flashlight_body");
    }

    /**
     * Builds the {@link ShapedRecipe}. Requires a running Bukkit server ({@link
     * FlashlightItem#build()} does), so this is not unit-tested; {@link #SHAPE_ROWS} and {@link
     * #INGREDIENTS} carry the part of this definition that is.
     */
    public static ShapedRecipe build() {
        ShapedRecipe recipe = new ShapedRecipe(key(), FlashlightItem.build());
        recipe.shape(SHAPE_ROWS);
        for (Map.Entry<Character, Material> ingredient : INGREDIENTS.entrySet()) {
            recipe.setIngredient(ingredient.getKey(), ingredient.getValue());
        }
        return recipe;
    }

    /**
     * Registers the recipe with {@code plugin}'s server, safe to call twice: the previous
     * registration under {@link #key()} is removed first, so a config reload does not throw a
     * duplicate-key error.
     *
     * <p>Uses the two-arg {@code removeRecipe}/{@code addRecipe} overloads with {@code
     * resendRecipes=true} (the single-arg overloads default to {@code false}) so a reload that
     * toggles {@code recipe.enabled} reaches players already online, instead of leaving their recipe
     * books stale until they relog.
     */
    public static void register(Plugin plugin) {
        plugin.getServer().removeRecipe(key(), true);
        plugin.getServer().addRecipe(build(), true);
    }

    /**
     * Removes the recipe from {@code plugin}'s server, if present. Safe to call when absent. Uses
     * the two-arg {@code removeRecipe} overload with {@code resendRecipes=true} for the same reason
     * {@link #register(Plugin)} does.
     */
    public static void unregister(Plugin plugin) {
        plugin.getServer().removeRecipe(key(), true);
    }
}
