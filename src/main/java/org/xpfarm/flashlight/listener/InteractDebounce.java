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

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * A pure double-fire guard for right-click interacts.
 *
 * <p>Bedrock clients (via Geyser) fire {@code RIGHT_CLICK} twice for a single tap, which would
 * toggle a flashlight straight back off. This debounce ignores a player's second interact if it
 * arrives within {@code windowNanos} of their last <em>accepted</em> interact.
 *
 * <p>The last-accepted time advances <strong>only</strong> on an accepted (non-ignored) call, so a
 * burst of rapid fires inside the window all measure from the first accept — never chaining forward
 * to hold the guard open indefinitely. Each player is tracked independently.
 *
 * <p>The clock is passed in as {@code nowNanos} (e.g. {@code System.nanoTime()}), keeping the class
 * pure and unit-testable with no server. Not thread-safe: called on the server main thread.
 */
public final class InteractDebounce {

    private final long windowNanos;
    private final Map<UUID, Long> lastAcceptedNanos = new HashMap<>();

    /**
     * @param windowNanos the ignore window in nanoseconds; a second interact strictly within this
     *                    span of the last accepted one is ignored
     */
    public InteractDebounce(long windowNanos) {
        this.windowNanos = windowNanos;
    }

    /**
     * Whether this interact should be ignored as a double-fire. Returns {@code true} (ignore) when
     * {@code player} last had an accepted interact strictly less than {@code windowNanos} ago;
     * otherwise returns {@code false} (accept) and records {@code nowNanos} as the new last-accepted
     * time for {@code player}.
     *
     * @param player   the interacting player
     * @param nowNanos the current time in nanoseconds
     * @return {@code true} to ignore, {@code false} to accept
     * @throws NullPointerException if {@code player} is {@code null}
     */
    public boolean shouldIgnore(UUID player, long nowNanos) {
        Objects.requireNonNull(player, "player");
        Long lastAccepted = lastAcceptedNanos.get(player);
        if (lastAccepted != null && nowNanos - lastAccepted < windowNanos) {
            return true;
        }
        lastAcceptedNanos.put(player, nowNanos);
        return false;
    }

    /**
     * Drops {@code player}'s last-accepted time (call on quit) so the map holds only online players.
     *
     * @param player the departing player; a null or untracked player is a no-op
     */
    public void forget(UUID player) {
        if (player != null) {
            lastAcceptedNanos.remove(player);
        }
    }

    /** @return how many players are currently tracked (for tests and diagnostics) */
    public int size() {
        return lastAcceptedNanos.size();
    }
}
