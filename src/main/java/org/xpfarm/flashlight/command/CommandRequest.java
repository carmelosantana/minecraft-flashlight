/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.command;

/**
 * The result of parsing {@code /flashlight}'s {@code String[] args}, as a small closed set of
 * plain-value outcomes.
 *
 * <p>Deliberately holds no {@code CommandSender}, {@code Player}, or Bukkit type of any kind --
 * every value here is a plain {@link String} or nothing at all -- so {@link
 * FlashlightCommandParser#parse(String[], java.util.Set)} is exercisable by a plain JUnit test with
 * no server running, per the task brief's testing constraints. The Bukkit-dependent half (resolving
 * a target name to an online {@code Player}, checking permissions, mutating a held item, sending
 * messages) lives entirely in {@link FlashlightCommand}, which is a thin dispatcher over this sealed
 * type and is not unit-tested for that reason.
 */
public sealed interface CommandRequest {

    /**
     * {@code /flashlight give [player]}.
     *
     * @param target the raw player name argument, or the empty string if omitted (the caller
     *     resolves the empty string to the command sender, when the sender is a player). Never
     *     {@code null}.
     */
    record Give(String target) implements CommandRequest {}

    /**
     * {@code /flashlight refuel <fuel>}.
     *
     * @param fuelId the fuel id to load, already validated against the known fuel ids and normalised
     *     to lowercase -- never an id the fuel roster does not recognise, and never {@code null}
     */
    record Refuel(String fuelId) implements CommandRequest {}

    /** {@code /flashlight reload}, with no arguments. */
    record Reload() implements CommandRequest {}

    /**
     * Every input the parser rejects, with a player-facing explanation of why. Covers no args, an
     * unrecognised subcommand, too many arguments for a given subcommand, and a missing or
     * unrecognised fuel id for {@code refuel}.
     *
     * @param reason a complete, player-facing sentence -- {@link FlashlightCommand} sends this
     *     verbatim, it does not wrap or rephrase it
     */
    record Unknown(String reason) implements CommandRequest {}
}
