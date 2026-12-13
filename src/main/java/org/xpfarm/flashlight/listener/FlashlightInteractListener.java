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

import java.util.Locale;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.xpfarm.flashlight.beam.Variant;
import org.xpfarm.flashlight.beam.VariantCycle;
import org.xpfarm.flashlight.item.FlashlightItem;
import org.xpfarm.flashlight.item.FlashlightState;
import org.xpfarm.flashlight.light.BeamEngine;
import org.xpfarm.flashlight.power.ChargeMath;

/**
 * Right-click handling for the flashlight: sneak-right-click cycles the beam variant, plain
 * right-click toggles the beam on and off.
 *
 * <p>A thin live-server shell (gate 7a). Every <em>decision</em> is delegated to the pure,
 * unit-tested units: {@link InteractDebounce} drops the Bedrock double-fire, {@link VariantCycle}
 * chooses the next variant, {@link FlashlightState} carries the transitions, and {@link ChargeMath}
 * computes the percent readout. This class owns only the Bukkit bridging -- reading the event, the
 * main-hand copy write-back, the action bar, and calling {@link BeamEngine#deactivate} on turn-off --
 * none of which can run headless, so the branch order and effects are verified on a real server at
 * gate 7a rather than in JUnit.
 *
 * <h2>Why the event is always cancelled</h2>
 *
 * <p>The flashlight is a {@code CARROT_ON_A_STICK}, whose vanilla right-click steers a ridden pig or
 * strider. Cancelling every flashlight interact suppresses that vanilla use so a right-click only ever
 * means "toggle/cycle the flashlight". Cancellation happens before the debounce and permission checks
 * so even an ignored double-fire or a denied toggle never leaks the vanilla behaviour.
 *
 * <h2>The main-hand copy write-back idiom</h2>
 *
 * <p>{@code getItemInMainHand()} returns a <em>copy</em> in this API version, so mutating it does not
 * touch the live inventory; the mutated copy must be written back with {@code setItemInMainHand}. This
 * class follows the same idiom {@link BeamEngine} documents. The event is already filtered to
 * {@code EquipmentSlot.HAND}, so the main-hand item is exactly the flashlight that was clicked.
 */
public final class FlashlightInteractListener implements Listener {

    private final InteractDebounce debounce;
    private final BeamEngine beamEngine;

    /**
     * @param debounce the shared Bedrock double-fire guard; must not be null
     * @param beamEngine the beam engine whose {@link BeamEngine#deactivate} clears a toggled-off
     *     light; must not be null
     */
    public FlashlightInteractListener(InteractDebounce debounce, BeamEngine beamEngine) {
        this.debounce = Objects.requireNonNull(debounce, "debounce");
        this.beamEngine = Objects.requireNonNull(beamEngine, "beamEngine");
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        // Main hand only: the off-hand fires its own PlayerInteractEvent with EquipmentSlot.OFF_HAND,
        // and acting on both would double-handle a single tap.
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!FlashlightItem.isFlashlight(held)) {
            return;
        }

        // Suppress the vanilla carrot-on-a-stick use for every flashlight interact, even ones the
        // debounce or a permission check will drop below.
        event.setCancelled(true);

        // Drop the Bedrock double-fire (Geyser fires RIGHT_CLICK twice for one tap). nanoTime at the
        // call site keeps InteractDebounce a pure, injected-clock unit.
        if (debounce.shouldIgnore(player.getUniqueId(), System.nanoTime())) {
            return;
        }

        FlashlightState state = FlashlightItem.readState(held);
        if (player.isSneaking()) {
            cycleVariant(player, held, state);
        } else {
            toggle(player, held, state);
        }
    }

    /** Forget the departing player's debounce entry so the map does not grow without bound. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        debounce.forget(event.getPlayer().getUniqueId());
    }

    private void cycleVariant(Player player, ItemStack held, FlashlightState state) {
        FlashlightState next = state.withVariant(VariantCycle.next(state.variant()));
        FlashlightItem.writeState(held, next);
        player.getInventory().setItemInMainHand(held);
        player.sendActionBar(
                Component.text("Variant: " + variantName(next.variant()), NamedTextColor.AQUA));
    }

    private void toggle(Player player, ItemStack held, FlashlightState state) {
        if (!player.hasPermission(BeamEngine.USE_PERMISSION)) {
            player.sendActionBar(
                    Component.text("You may not use a flashlight.", NamedTextColor.RED));
            return;
        }
        // Turning ON an empty flashlight is denied -- there is nothing to light.
        if (!state.on() && state.isEmpty()) {
            player.sendActionBar(Component.text("Out of charge — refuel", NamedTextColor.RED));
            return;
        }
        FlashlightState toggled = state.withOn(!state.on());
        FlashlightItem.writeState(held, toggled);
        player.getInventory().setItemInMainHand(held);
        if (toggled.on()) {
            player.sendActionBar(Component.text(
                    fuelDisplay(toggled.fuelId()) + " · "
                            + ChargeMath.percent(toggled.charge(), toggled.capacity()) + "%",
                    NamedTextColor.YELLOW));
            beamEngine.track(player.getUniqueId());
        } else {
            // The beam block is removed immediately rather than waiting for the next engine tick.
            beamEngine.deactivate(player.getUniqueId());
        }
    }

    /** Title-cases a variant id for the action bar, e.g. {@code direct} -> {@code Direct}. */
    private static String variantName(Variant variant) {
        return titleCase(variant.id());
    }

    /** Title-cases a fuel id for the action bar, e.g. {@code glowstone_dust} -> {@code Glowstone Dust}. */
    private static String fuelDisplay(String fuelId) {
        return titleCase(fuelId);
    }

    private static String titleCase(String id) {
        if (id == null || id.isEmpty()) {
            return "";
        }
        String[] words = id.split("_");
        StringBuilder out = new StringBuilder(id.length());
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (word.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0)))
                    .append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }
}
