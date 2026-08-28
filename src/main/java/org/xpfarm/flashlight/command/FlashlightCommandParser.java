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

import java.util.Locale;
import java.util.Set;

/**
 * Turns {@code /flashlight}'s raw {@code String[] args} into a {@link CommandRequest}.
 *
 * <p>This is the entire argument-parsing and decision surface of the command, deliberately pulled
 * out of {@link FlashlightCommand} so it is a pure function of plain values -- no {@code
 * CommandSender}, no {@code Player}, no Bukkit server -- and therefore unit-testable per the task
 * brief. {@link FlashlightCommand} is reduced to resolving a {@link CommandRequest} into Bukkit
 * calls (permission checks, resolving an online player, mutating a held item, sending messages),
 * which is why that class is not unit-tested: everything it depends on that *can* be tested, is
 * tested here instead.
 *
 * <h2>Case handling</h2>
 *
 * <p>The subcommand name and the {@code refuel} fuel id are both matched case-insensitively and
 * normalised to lowercase before being placed in the returned {@link CommandRequest}. Bedrock
 * players type into a Java-style chat box through Geyser's on-screen keyboard, where accidental
 * capitalisation is common; refusing an otherwise-correct command over case would be an
 * accessibility regression, not a safety feature. The {@code give} target player name is left
 * exactly as typed -- Bukkit's own player lookups are already case-insensitive, and no normalisation
 * of a player name is meaningful here.
 *
 * <h2>Fuel ids are passed in, not looked up</h2>
 *
 * <p>The valid fuel id set is a parameter rather than a call into {@code FuelProfiles} so this class
 * keeps no dependency on the fuel roster's construction and stays a pure function of its arguments.
 * The live dispatcher passes {@code FuelProfiles.defaults().profiles().keySet()}; the test passes
 * the same set.
 */
public final class FlashlightCommandParser {

    private static final String USAGE = "Usage: /flashlight <give|refuel|reload>";
    private static final String GIVE_USAGE = "Usage: /flashlight give [player]";
    private static final String REFUEL_USAGE = "Usage: /flashlight refuel <fuel>";

    private FlashlightCommandParser() {
        throw new AssertionError("no instances");
    }

    /**
     * Parses {@code args} (the portion after {@code /flashlight} itself) into a request.
     *
     * @param args the raw command arguments; {@code null} or empty yields {@link
     *     CommandRequest.Unknown}
     * @param fuelIds the known fuel ids a {@code refuel} argument is validated against, lowercase
     */
    public static CommandRequest parse(String[] args, Set<String> fuelIds) {
        if (args == null || args.length == 0) {
            return new CommandRequest.Unknown("No subcommand given. " + USAGE);
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        return switch (subcommand) {
            case "give" -> parseGive(args);
            case "refuel" -> parseRefuel(args, fuelIds);
            case "reload" -> parseReload(args);
            default -> new CommandRequest.Unknown("Unknown subcommand '" + args[0] + "'. " + USAGE);
        };
    }

    private static CommandRequest parseGive(String[] args) {
        // args[0] is "give"; at most one more argument (the target player) is accepted.
        if (args.length > 2) {
            return new CommandRequest.Unknown(
                    "Too many arguments for give (" + (args.length - 1) + " given, at most 1 "
                            + "expected). " + GIVE_USAGE);
        }
        String target = args.length >= 2 ? args[1] : "";
        return new CommandRequest.Give(target);
    }

    private static CommandRequest parseRefuel(String[] args, Set<String> fuelIds) {
        // args[0] is "refuel"; exactly one more argument (the fuel id) is required.
        if (args.length < 2) {
            return new CommandRequest.Unknown(
                    "refuel needs a fuel. Valid fuels: " + join(fuelIds) + ". " + REFUEL_USAGE);
        }
        if (args.length > 2) {
            return new CommandRequest.Unknown(
                    "Too many arguments for refuel (" + (args.length - 1) + " given, exactly 1 "
                            + "expected). " + REFUEL_USAGE);
        }
        String fuelId = args[1].toLowerCase(Locale.ROOT);
        if (!fuelIds.contains(fuelId)) {
            return new CommandRequest.Unknown(
                    "Unknown fuel '" + args[1] + "'. Valid fuels: " + join(fuelIds) + ".");
        }
        return new CommandRequest.Refuel(fuelId);
    }

    private static CommandRequest parseReload(String[] args) {
        if (args.length > 1) {
            return new CommandRequest.Unknown(
                    "reload takes no arguments. Usage: /flashlight reload");
        }
        return new CommandRequest.Reload();
    }

    private static String join(Set<String> fuelIds) {
        return String.join(", ", fuelIds);
    }
}
