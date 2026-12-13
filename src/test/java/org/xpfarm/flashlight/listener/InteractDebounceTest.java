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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link InteractDebounce}: the pure double-fire guard (Bedrock fires RIGHT_CLICK
 * twice). No Bukkit, no server — the clock is passed in as {@code nowNanos}.
 */
final class InteractDebounceTest {

    private static final long WINDOW = 100L;

    private final UUID player = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    @Test
    void firstInteractIsAccepted() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        assertFalse(debounce.shouldIgnore(player, 1_000L));
    }

    @Test
    void secondInteractWithinTheWindowIsIgnored() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        assertFalse(debounce.shouldIgnore(player, 1_000L));
        assertTrue(debounce.shouldIgnore(player, 1_050L));
    }

    @Test
    void interactAfterTheWindowIsAccepted() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        assertFalse(debounce.shouldIgnore(player, 1_000L));
        assertTrue(debounce.shouldIgnore(player, 1_050L));
        assertFalse(debounce.shouldIgnore(player, 1_101L));
    }

    @Test
    void aBurstOfIgnoredCallsAllIgnoreRelativeToTheFirstAccept() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        // First accepted at t=1000.
        assertFalse(debounce.shouldIgnore(player, 1_000L));
        // Every call inside [1000, 1100) is ignored and does NOT advance the last-accepted time,
        // so even a call at t=1099 (which would fall outside a naive "since last call" window)
        // is still ignored relative to the first accept.
        assertTrue(debounce.shouldIgnore(player, 1_050L));
        assertTrue(debounce.shouldIgnore(player, 1_099L));
        // t=1100 is exactly one window after the accept -> no longer within -> accepted.
        assertFalse(debounce.shouldIgnore(player, 1_100L));
    }

    @Test
    void ignoredCallsDoNotAdvanceTheLastAcceptedTime() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        assertFalse(debounce.shouldIgnore(player, 0L));
        // An ignored call at t=90 must not push the accepted time to 90; otherwise t=150 would be
        // ignored. Since the last accept stays at 0, t=150 is well past the window -> accepted.
        assertTrue(debounce.shouldIgnore(player, 90L));
        assertFalse(debounce.shouldIgnore(player, 150L));
    }

    @Test
    void playersAreIndependent() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        assertFalse(debounce.shouldIgnore(player, 1_000L));
        // A different player firing inside the first player's window is still their first accept.
        assertFalse(debounce.shouldIgnore(other, 1_010L));
        // And the first player is still debounced independently.
        assertTrue(debounce.shouldIgnore(player, 1_020L));
    }

    @Test
    void exactlyAtTheWindowBoundaryIsAccepted() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        assertFalse(debounce.shouldIgnore(player, 1_000L));
        // Elapsed == window is NOT "within" the window -> accepted.
        assertFalse(debounce.shouldIgnore(player, 1_100L));
    }

    @Test
    void forgetDropsTheEntrySoTheMapDoesNotGrowForever() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        assertFalse(debounce.shouldIgnore(player, 1_000L));
        assertFalse(debounce.shouldIgnore(other, 1_000L));
        assertEquals(2, debounce.size());
        debounce.forget(player);
        assertEquals(1, debounce.size());
        // A forgotten player starts fresh: an interact inside the old window is accepted.
        assertFalse(debounce.shouldIgnore(player, 1_010L));
    }

    @Test
    void forgetOfNullOrUnknownPlayerIsANoOp() {
        InteractDebounce debounce = new InteractDebounce(WINDOW);
        debounce.forget(null);
        debounce.forget(player);
        assertEquals(0, debounce.size());
    }
}
