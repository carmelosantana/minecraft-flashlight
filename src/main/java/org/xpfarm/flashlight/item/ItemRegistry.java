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
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.inventory.ItemStack;

/**
 * Id-to-definition indirection for every custom item this plugin ships.
 *
 * <p>Deliberately small: a map from a string id to a {@link Supplier} that builds the stack, plus a
 * lookup. Adding item #2 later is one new map entry, not a refactor. It is not a plugin-wide service
 * locator -- it knows nothing about config, commands, or recipes.
 *
 * <h2>Why a {@code Supplier}, not the built {@link ItemStack}</h2>
 *
 * <p>{@link FlashlightItem#build()} needs a running Bukkit server. Storing the factory rather than
 * an eagerly-built stack keeps the id&rarr;definition lookup -- {@link #factory(String)}, {@link
 * #ids()} -- plain map logic with no server dependency, and that is what {@link ItemRegistryTest}
 * exercises. {@link #create(String)} is the thin server-dependent layer a caller uses once a server
 * is actually running; it is not unit-tested for the same reason {@link FlashlightItem#build()} is
 * not.
 */
public final class ItemRegistry {

    private static final Map<String, Supplier<ItemStack>> DEFINITIONS =
            Map.of(Keys.ID, FlashlightItem::build);

    private ItemRegistry() {
        throw new AssertionError("no instances");
    }

    /**
     * The factory registered for {@code id}, or empty if no item is registered under it -- or if
     * {@code id} is {@code null}. {@code DEFINITIONS} is a {@link Map#of} instance, whose {@code
     * get} throws {@link NullPointerException} on a {@code null} key rather than returning {@code
     * null}, so {@code null} is checked explicitly first to keep the documented "empty for an
     * unregistered id" contract for every {@code String} input, including {@code null}.
     */
    public static Optional<Supplier<ItemStack>> factory(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(DEFINITIONS.get(id));
    }

    /**
     * Builds the item registered under {@code id}, or empty if none is registered. Requires a
     * running Bukkit server whenever a factory is actually present -- see {@link
     * FlashlightItem#build()}.
     */
    public static Optional<ItemStack> create(String id) {
        return factory(id).map(Supplier::get);
    }

    /** Every id currently registered. */
    public static Set<String> ids() {
        return DEFINITIONS.keySet();
    }
}
