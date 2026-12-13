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

import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.xpfarm.flashlight.item.FlashlightItem;
import org.xpfarm.flashlight.light.BeamEngine;

/**
 * Fail-closed light removal: any transition that takes an ON flashlight out of a player's main hand
 * removes its {@code minecraft:light} block, so a beam is never stranded when its source leaves.
 *
 * <p>A thin live-server shell (gate 7a). Each handler translates a Bukkit event into a single {@link
 * BeamEngine#deactivate} call keyed by the owner's {@link java.util.UUID}; {@code deactivate} is
 * idempotent and a no-op when the owner has no tracked light, so deactivating a player who was not lit
 * is harmless. That is what makes the fail-closed bias safe: it is always correct to remove, and the
 * engine's next tick re-places the light if the player still holds an ON flashlight in the main hand.
 *
 * <h2>The transitions covered</h2>
 *
 * <ul>
 *   <li>{@code PlayerQuitEvent} -- the holder logs out.
 *   <li>{@code PlayerDeathEvent} -- the holder dies (the flashlight drops with the rest of the
 *       inventory).
 *   <li>{@code PlayerChangedWorldEvent} -- a cross-world teleport; the old world's light block must
 *       not linger.
 *   <li>{@code PlayerItemHeldEvent} -- the hotbar selection moves; only kept alight when the
 *       <em>new</em> slot itself holds an ON flashlight.
 *   <li>{@code PlayerSwapHandItemsEvent} -- an F-swap moves the flashlight to the off-hand, where the
 *       engine does not light it.
 *   <li>{@code PlayerDropItemEvent} -- the held flashlight is thrown out of the hand.
 * </ul>
 *
 * <h2>Not the only line of defence</h2>
 *
 * <p>These events are a prompt fast-path, not the whole fail-closed guarantee. They do not fire when
 * an ON flashlight leaves the main hand by other means -- an inventory-GUI move, {@code /clear}, or any
 * external item removal. That gap (spec &sect;6 "unhold") is closed authoritatively by {@link
 * BeamEngine}'s per-tick index reconciliation, which deactivates any indexed owner who is no longer
 * lighting regardless of how the flashlight left the hand. This listener simply removes the light a
 * fraction of a tick sooner on the common transitions.
 *
 * <p>All of these need a running server (real players and events), so this class carries no JUnit
 * tests; the light-removal behaviour on each trigger is verified at gate 7a.
 */
public final class CleanupListeners implements Listener {

    private final BeamEngine beamEngine;

    /**
     * @param beamEngine the engine whose {@link BeamEngine#deactivate} clears a player's light; must
     *     not be null
     */
    public CleanupListeners(BeamEngine beamEngine) {
        this.beamEngine = Objects.requireNonNull(beamEngine, "beamEngine");
    }

    /** A holder who logged out with an ON flashlight in hand lights again on join. */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (isOnFlashlight(player.getInventory().getItemInMainHand())) {
            beamEngine.track(player.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        beamEngine.deactivate(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        beamEngine.deactivate(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        beamEngine.deactivate(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        ItemStack next = player.getInventory().getItem(event.getNewSlot());
        // Keep the light only when the newly selected slot itself holds an ON flashlight; any other
        // selection (a different item, or an off flashlight) removes it.
        if (isOnFlashlight(next)) {
            beamEngine.track(player.getUniqueId());
            return;
        }
        beamEngine.deactivate(player.getUniqueId());
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        // The flashlight moves to the off-hand, which the engine never lights.
        beamEngine.deactivate(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDropItem(PlayerDropItemEvent event) {
        // Only a dropped flashlight matters; dropping some other item leaves a held beam alone so it
        // does not flicker off for a tick.
        if (FlashlightItem.isFlashlight(event.getItemDrop().getItemStack())) {
            beamEngine.deactivate(event.getPlayer().getUniqueId());
        }
    }

    private static boolean isOnFlashlight(ItemStack stack) {
        return FlashlightItem.isFlashlight(stack) && FlashlightItem.readState(stack).on();
    }
}
