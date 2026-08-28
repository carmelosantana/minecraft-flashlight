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

import org.bukkit.NamespacedKey;

/**
 * The namespaced keys and id constants that pin the flashlight item's on-disk and resource-pack
 * contract in one place.
 *
 * <h2>Explicit namespace, always</h2>
 *
 * <p>Every {@link NamespacedKey} here is built with the two-string constructor {@code new
 * NamespacedKey("flashlight", "...")}, never the {@link NamespacedKey#NamespacedKey(
 * org.bukkit.plugin.Plugin, String)} overload. The plugin-derived form lowercases the plugin name
 * and would be fragile if the plugin were ever renamed; the strings below are a persistence and
 * resource-pack contract and must stay stable regardless. (The {@code flashlight} namespace has no
 * underscore to drop, but the same rule is followed for stability -- see the reference map.)
 *
 * <h2>{@link #ITEM_MODEL_KEY} is load-bearing</h2>
 *
 * <p>{@code ITEM_MODEL_KEY} stringifies to {@code flashlight:flashlight} and is the {@code
 * minecraft:item_model} value passed to {@link org.bukkit.inventory.meta.ItemMeta#setItemModel(
 * NamespacedKey)}. It MUST match the pack's future {@code items/flashlight.json} filename exactly --
 * that file, not this constant, is the source of truth; this only has to keep agreeing with it.
 *
 * <p>The remaining keys are {@link org.bukkit.persistence.PersistentDataContainer} entry keys for
 * the fields of a {@link FlashlightState}; {@link FlashlightItem} reads and writes them.
 */
public final class Keys {

    /** The id this item is registered under in {@link ItemRegistry} and stored under {@link #ITEM_ID}. */
    public static final String ID = "flashlight";

    /**
     * The {@code minecraft:item_model} value. Must match {@code
     * pack/assets/flashlight/items/flashlight.json} exactly.
     */
    public static final NamespacedKey ITEM_MODEL_KEY = new NamespacedKey("flashlight", "flashlight");

    /** PDC marker identifying a built stack as a flashlight; its value is {@link #ID}. */
    public static final NamespacedKey ITEM_ID = new NamespacedKey("flashlight", "item_id");

    /** PDC key for the loaded fuel's id (a {@code STRING}); empty string when unfuelled. */
    public static final NamespacedKey FUEL_ID = new NamespacedKey("flashlight", "fuel");

    /** PDC key for the remaining charge in runtime ticks (an {@code INTEGER}). */
    public static final NamespacedKey CHARGE = new NamespacedKey("flashlight", "charge");

    /** PDC key for the full-load capacity in runtime ticks (an {@code INTEGER}). */
    public static final NamespacedKey CAPACITY = new NamespacedKey("flashlight", "capacity");

    /** PDC key for the power flag, stored as a {@code BYTE} (0 = off, 1 = on). */
    public static final NamespacedKey ON = new NamespacedKey("flashlight", "on");

    /** PDC key for the beam variant, stored as its {@code Variant.id()} {@code STRING}. */
    public static final NamespacedKey VARIANT = new NamespacedKey("flashlight", "variant");

    private Keys() {
        throw new AssertionError("no instances");
    }
}
