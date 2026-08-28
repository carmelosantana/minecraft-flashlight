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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.xpfarm.flashlight.fuel.FuelProfiles;

/**
 * Exercises {@link FlashlightCommandParser#parse(String[], Set)} directly, with plain {@code
 * String[]} inputs and no {@code CommandSender}, {@code Player}, or Bukkit event of any kind, per
 * the task brief's testing constraints.
 */
final class FlashlightCommandParserTest {

    /** The shipped fuel roster's ids, the same set the live dispatcher validates against. */
    private static final Set<String> FUEL_IDS = FuelProfiles.defaults().profiles().keySet();

    private static CommandRequest parse(String... args) {
        return FlashlightCommandParser.parse(args, FUEL_IDS);
    }

    private static String reasonOf(CommandRequest result) {
        return assertInstanceOf(CommandRequest.Unknown.class, result).reason();
    }

    // -- empty / unknown -----------------------------------------------------

    @Test
    void nullArgsIsUnknown() {
        assertInstanceOf(CommandRequest.Unknown.class, FlashlightCommandParser.parse(null, FUEL_IDS));
    }

    @Test
    void noArgsIsUnknown() {
        assertInstanceOf(CommandRequest.Unknown.class, parse());
    }

    @Test
    void unknownSubcommandIsUnknownAndNamesTheBadInput() {
        String reason = reasonOf(parse("teleport"));
        assertTrue(reason.contains("teleport"), "reason should name the unrecognised subcommand: " + reason);
    }

    // -- give ----------------------------------------------------------------

    @Test
    void giveWithNoFurtherArgsTargetsSelf() {
        CommandRequest result = parse("give");
        CommandRequest.Give give = assertInstanceOf(CommandRequest.Give.class, result);
        assertEquals("", give.target(), "no target argument means the caller resolves it to the sender");
    }

    @Test
    void giveWithPlayer() {
        CommandRequest result = parse("give", "Notch");
        CommandRequest.Give give = assertInstanceOf(CommandRequest.Give.class, result);
        assertEquals("Notch", give.target());
    }

    @Test
    void giveSubcommandIsCaseInsensitive() {
        assertInstanceOf(CommandRequest.Give.class, parse("GiVe", "Notch"));
    }

    @Test
    void giveWithTooManyArgsIsUnknown() {
        assertInstanceOf(CommandRequest.Unknown.class, parse("give", "Notch", "extra"));
    }

    // -- refuel --------------------------------------------------------------

    @Test
    void refuelCoalIsRefuel() {
        assertEquals("coal", assertInstanceOf(CommandRequest.Refuel.class, parse("refuel", "coal")).fuelId());
    }

    @Test
    void refuelGlowstoneDustIsRefuel() {
        assertEquals("glowstone_dust",
                assertInstanceOf(CommandRequest.Refuel.class, parse("refuel", "glowstone_dust")).fuelId());
    }

    @Test
    void refuelRedstoneIsRefuel() {
        assertEquals("redstone",
                assertInstanceOf(CommandRequest.Refuel.class, parse("refuel", "redstone")).fuelId());
    }

    @Test
    void refuelAmethystShardIsRefuel() {
        assertEquals("amethyst_shard",
                assertInstanceOf(CommandRequest.Refuel.class, parse("refuel", "amethyst_shard")).fuelId());
    }

    @Test
    void refuelFuelIdIsCaseInsensitiveAndNormalised() {
        assertEquals("coal",
                assertInstanceOf(CommandRequest.Refuel.class, parse("refuel", "CoAl")).fuelId());
    }

    @Test
    void refuelWithUnknownFuelIsUnknownAndNamesTheBadInput() {
        String reason = reasonOf(parse("refuel", "lava"));
        assertTrue(reason.contains("lava"), "reason should name the unrecognised fuel: " + reason);
    }

    @Test
    void refuelWithMissingFuelIsUnknown() {
        assertInstanceOf(CommandRequest.Unknown.class, parse("refuel"));
    }

    @Test
    void refuelWithTooManyArgsIsUnknown() {
        assertInstanceOf(CommandRequest.Unknown.class, parse("refuel", "coal", "extra"));
    }

    // -- reload --------------------------------------------------------------

    @Test
    void reloadWithNoArgsIsReload() {
        assertInstanceOf(CommandRequest.Reload.class, parse("reload"));
    }

    @Test
    void reloadWithExtraArgsIsUnknown() {
        assertInstanceOf(CommandRequest.Unknown.class, parse("reload", "extra"));
    }

    @Test
    void reloadSubcommandIsCaseInsensitive() {
        assertInstanceOf(CommandRequest.Reload.class, parse("Reload"));
    }
}
