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

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.xpfarm.flashlight.beam.Variant;
import org.xpfarm.flashlight.power.ChargeMath;

/**
 * The thin Bukkit shell for the flashlight item: a vanilla {@link Material#CARROT_ON_A_STICK}
 * wearing the {@code flashlight:flashlight} model and carrying a {@link FlashlightState} in its
 * persistent data container.
 *
 * <p>Paper 26.1 has no custom item registry, so a custom item is a vanilla material selected by the
 * {@code minecraft:item_model} data component via {@link ItemMeta#setItemModel(
 * org.bukkit.NamespacedKey)} (resolving against the resource pack). Carrot-on-a-stick is the base
 * because it is a natural handheld with an existing durability bar we repurpose as the charge meter.
 *
 * <h2>No attribute modifiers, on purpose</h2>
 *
 * <p>{@link #build()} sets no {@code ATTRIBUTE_MODIFIERS}: any modifier replaces the entire vanilla
 * prototype attribute set and also breaks Bedrock display (Geyser #6266). The flashlight is cosmetic
 * plus its light behaviour; it needs no combat stats.
 *
 * <h2>Why the durable methods are not unit-tested</h2>
 *
 * <p>{@link #build()}, {@link #readState(ItemStack)}, {@link #writeState(ItemStack,
 * FlashlightState)} and {@link #applyDurabilityBar(ItemStack, FlashlightState)} all construct or
 * mutate an {@link ItemStack} / {@link ItemMeta} / {@link PersistentDataContainer}, each of which
 * reaches into CraftBukkit and throws with no server present. There is no MockBukkit dependency in
 * this project and none is to be added; these paths are verified at gate 7a on a real server,
 * exactly as the reference {@code RedstoneSword.build()} is. Only {@link #isFlashlight(ItemStack)}'s
 * null branch and the max-durability config are server-free and unit-tested.
 *
 * <h2>Process-global max durability</h2>
 *
 * <p>Because {@link ItemRegistry} stores a no-arg {@code Supplier<ItemStack>}, {@link #build()}
 * cannot take the configured max durability as a parameter. It is instead held in the static {@link
 * #maxDurability()} field, set once from config in {@code onEnable} via {@link
 * #setMaxDurability(int)} and refreshed on reload. This is deliberately process-global: there is a
 * single flashlight definition per server, so a single configured durability suffices.
 */
public final class FlashlightItem {

    private static final Component ITEM_NAME =
            Component.translatable("item.flashlight.flashlight", "Flashlight");

    private static final Component LORE_LINE =
            Component.translatable("item.flashlight.flashlight.lore", "A craftable copper flashlight.")
                    .decoration(TextDecoration.ITALIC, false);

    /** Process-global configured max durability; see the class-level note. Defaults to 100. */
    private static int maxDurability = 100;

    private FlashlightItem() {
        throw new AssertionError("no instances");
    }

    /**
     * The configured durability-bar resolution, in item damage points. Read by {@link #build()} and
     * {@link #applyDurabilityBar(ItemStack, FlashlightState)}.
     */
    public static int maxDurability() {
        return maxDurability;
    }

    /**
     * Sets the process-global configured max durability. Called once from {@code onEnable} and again
     * on reload; there is a single flashlight definition per server so a single value suffices.
     */
    public static void setMaxDurability(int value) {
        maxDurability = value;
    }

    /**
     * Builds a fresh flashlight {@link ItemStack} in its {@link FlashlightState#initial()} state.
     *
     * <p>Requires a running Bukkit server (item/meta construction reach into CraftBukkit), so this
     * cannot run in a plain JUnit test -- verified at gate 7a.
     */
    public static ItemStack build() {
        ItemStack stack = new ItemStack(Material.CARROT_ON_A_STICK);
        ItemMeta meta = stack.getItemMeta();

        meta.setItemModel(Keys.ITEM_MODEL_KEY);
        meta.itemName(ITEM_NAME);
        meta.lore(List.of(LORE_LINE));

        if (meta instanceof Damageable damageable) {
            damageable.setMaxDamage(maxDurability);
        }

        meta.getPersistentDataContainer().set(Keys.ITEM_ID, PersistentDataType.STRING, Keys.ID);

        stack.setItemMeta(meta);

        // Write the initial state (fuel/charge/capacity/on/variant) through the same codec the
        // runtime uses, so a fresh item and a mutated one are read back identically.
        writeState(stack, FlashlightState.initial());
        return stack;
    }

    /**
     * Null-safe, empty-safe predicate for whether {@code stack} is a flashlight, decided solely by
     * the {@link Keys#ITEM_ID} PDC marker -- never by display name or lore, both anvil-forgeable.
     */
    public static boolean isFlashlight(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return false;
        }
        String value =
                meta.getPersistentDataContainer().get(Keys.ITEM_ID, PersistentDataType.STRING);
        return Keys.ID.equals(value);
    }

    /**
     * Reads the {@link FlashlightState} out of {@code stack}'s persistent data container. A stack
     * with no meta, or one whose container has never had state written (a fresh or foreign item),
     * yields {@link FlashlightState#initial()}. Requires a running server -- verified at gate 7a.
     */
    public static FlashlightState readState(ItemStack stack) {
        if (stack == null) {
            return FlashlightState.initial();
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return FlashlightState.initial();
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!pdc.has(Keys.CHARGE, PersistentDataType.INTEGER)) {
            // No state written yet -- treat as a fresh, empty flashlight.
            return FlashlightState.initial();
        }
        String fuelId = pdc.getOrDefault(Keys.FUEL_ID, PersistentDataType.STRING, "");
        int charge = pdc.getOrDefault(Keys.CHARGE, PersistentDataType.INTEGER, 0);
        int capacity = pdc.getOrDefault(Keys.CAPACITY, PersistentDataType.INTEGER, 0);
        boolean on = pdc.getOrDefault(Keys.ON, PersistentDataType.BYTE, (byte) 0) != 0;
        Variant variant =
                Variant.fromId(pdc.getOrDefault(Keys.VARIANT, PersistentDataType.STRING, Variant.DIRECT.id()));
        return new FlashlightState(fuelId, charge, capacity, on, variant);
    }

    /**
     * Writes {@code state} into {@code stack}'s persistent data container: fuel id and variant as
     * {@code STRING}, charge and capacity as {@code INTEGER}, the power flag as a {@code BYTE}
     * (0/1). Requires a running server -- verified at gate 7a.
     */
    public static void writeState(ItemStack stack, FlashlightState state) {
        ItemMeta meta = stack.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(Keys.FUEL_ID, PersistentDataType.STRING, state.fuelId());
        pdc.set(Keys.CHARGE, PersistentDataType.INTEGER, state.charge());
        pdc.set(Keys.CAPACITY, PersistentDataType.INTEGER, state.capacity());
        pdc.set(Keys.ON, PersistentDataType.BYTE, (byte) (state.on() ? 1 : 0));
        pdc.set(Keys.VARIANT, PersistentDataType.STRING, state.variant().id());
        stack.setItemMeta(meta);
    }

    /**
     * Sets the item's damage bar from {@code state}'s charge, using {@link
     * ChargeMath#damageValue(int, int, int)} against the configured {@link #maxDurability()}: full
     * charge is a full bar, empty is a nearly-consumed bar. No-op on a non-damageable meta. Requires
     * a running server -- verified at gate 7a.
     */
    public static void applyDurabilityBar(ItemStack stack, FlashlightState state) {
        ItemMeta meta = stack.getItemMeta();
        if (meta instanceof Damageable damageable) {
            damageable.setDamage(
                    ChargeMath.damageValue(state.charge(), state.capacity(), maxDurability));
            stack.setItemMeta(meta);
        }
    }
}
