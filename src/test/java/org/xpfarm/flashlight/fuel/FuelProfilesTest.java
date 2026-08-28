/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.fuel;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link FuelProfiles}. Configs are built from YAML strings; no server. The one
 * exception is {@link #theShippedConfigYmlMatchesTheDefaults()}, which reads the real
 * {@code src/main/resources/config.yml} off disk on purpose.
 */
final class FuelProfilesTest {

    private static final class RecordingHandler extends Handler {
        final List<LogRecord> records = new ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            records.add(record);
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }

        List<LogRecord> level(Level level) {
            return records.stream().filter(r -> r.getLevel().equals(level)).toList();
        }
    }

    private static final AtomicInteger LOGGER_SEQ = new AtomicInteger();

    private static RecordingHandler newLogger(Logger[] out) {
        Logger logger = Logger.getLogger(
                FuelProfilesTest.class.getName() + "." + LOGGER_SEQ.incrementAndGet());
        logger.setUseParentHandlers(false);
        RecordingHandler handler = new RecordingHandler();
        logger.addHandler(handler);
        out[0] = logger;
        return handler;
    }

    private static ConfigurationSection section(String yaml) {
        return YamlConfiguration.loadConfiguration(new StringReader(yaml));
    }

    // --- The four canonical defaults, pinned to the numbers in the brief and config.yml. -------

    @Test
    void defaultsMatchTheShippedRoster() {
        FuelProfiles defaults = FuelProfiles.defaults();

        assertEquals(new FuelProfile("coal", 10, 8, 6000, 0xFFC864),
                defaults.byId("coal").orElseThrow());
        assertEquals(new FuelProfile("glowstone_dust", 15, 20, 18000, 0xFFFFF0),
                defaults.byId("glowstone_dust").orElseThrow());
        assertEquals(new FuelProfile("redstone", 9, 10, 18000, 0xFF3030),
                defaults.byId("redstone").orElseThrow());
        assertEquals(new FuelProfile("amethyst_shard", 14, 24, 12000, 0xC8B0FF),
                defaults.byId("amethyst_shard").orElseThrow());
    }

    // --- Parsing a fully valid config. ---------------------------------------------------------

    @Test
    void aFullyValidConfigParsesEveryFuel() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FuelProfiles profiles = FuelProfiles.from(section("""
                fuels:
                  coal:
                    light-level: 7
                    reach: 5
                    runtime-ticks: 1000
                    particle-color: '112233'
                  glowstone_dust:
                    light-level: 15
                    reach: 20
                    runtime-ticks: 18000
                    particle-color: 'AABBCC'
                  redstone:
                    light-level: 9
                    reach: 10
                    runtime-ticks: 18000
                    particle-color: 'FF3030'
                  amethyst_shard:
                    light-level: 14
                    reach: 24
                    runtime-ticks: 12000
                    particle-color: 'C8B0FF'
                """), log[0]);

        assertEquals(new FuelProfile("coal", 7, 5, 1000, 0x112233),
                profiles.byId("coal").orElseThrow());
        assertEquals(new FuelProfile("glowstone_dust", 15, 20, 18000, 0xAABBCC),
                profiles.byId("glowstone_dust").orElseThrow());
        assertTrue(handler.level(Level.WARNING).isEmpty());
    }

    // --- Absence is not misconfiguration. ------------------------------------------------------

    @Test
    void anAbsentFuelsSectionYieldsDefaultsWithNoWarning() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        assertEquals(FuelProfiles.defaults(), FuelProfiles.from(section("{}"), log[0]));
        assertTrue(handler.level(Level.WARNING).isEmpty(), "an absent section is not a misconfiguration");
    }

    @Test
    void anAbsentIndividualFuelYieldsThatFuelsDefaultWithNoWarning() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FuelProfiles profiles = FuelProfiles.from(section("""
                fuels:
                  coal:
                    light-level: 3
                """), log[0]);

        // coal's other fields fall back to its defaults; the three absent fuels are untouched.
        assertEquals(new FuelProfile("coal", 3, 8, 6000, 0xFFC864),
                profiles.byId("coal").orElseThrow());
        assertEquals(FuelProfiles.defaults().byId("redstone"), profiles.byId("redstone"));
        assertEquals(FuelProfiles.defaults().byId("amethyst_shard"), profiles.byId("amethyst_shard"));
        assertTrue(handler.level(Level.WARNING).isEmpty());
    }

    // --- Validation: each invalid field warns once and falls back to that key's default. --------

    @Test
    void aLightLevelOutsideZeroToFifteenWarnsAndFallsBack() {
        for (String bad : List.of("16", "-1")) {
            Logger[] log = new Logger[1];
            RecordingHandler handler = newLogger(log);

            FuelProfiles profiles = FuelProfiles.from(section("""
                    fuels:
                      coal:
                        light-level: %s
                    """.formatted(bad)), log[0]);

            assertEquals(FuelProfiles.defaults().byId("coal").orElseThrow().lightLevel(),
                    profiles.byId("coal").orElseThrow().lightLevel(), bad);
            assertEquals(1, handler.level(Level.WARNING).size(), bad);
            assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains("light-level"), bad);
        }
    }

    @Test
    void aReachBelowOneWarnsAndFallsBack() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FuelProfiles profiles = FuelProfiles.from(section("""
                fuels:
                  coal:
                    reach: 0
                """), log[0]);

        assertEquals(FuelProfiles.defaults().byId("coal").orElseThrow().reach(),
                profiles.byId("coal").orElseThrow().reach());
        assertEquals(1, handler.level(Level.WARNING).size());
        assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains("reach"));
    }

    @Test
    void aRuntimeTicksBelowOneWarnsAndFallsBack() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FuelProfiles profiles = FuelProfiles.from(section("""
                fuels:
                  coal:
                    runtime-ticks: 0
                """), log[0]);

        assertEquals(FuelProfiles.defaults().byId("coal").orElseThrow().runtimeTicks(),
                profiles.byId("coal").orElseThrow().runtimeTicks());
        assertEquals(1, handler.level(Level.WARNING).size());
        assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains("runtime-ticks"));
    }

    @Test
    void aParticleColorThatIsNotSixHexDigitsWarnsAndFallsBack() {
        for (String bad : List.of("FF", "GGGGGG", "1234567", "'#FFC864'")) {
            Logger[] log = new Logger[1];
            RecordingHandler handler = newLogger(log);

            FuelProfiles profiles = FuelProfiles.from(section("""
                    fuels:
                      coal:
                        particle-color: %s
                    """.formatted(bad)), log[0]);

            assertEquals(FuelProfiles.defaults().byId("coal").orElseThrow().particleColor(),
                    profiles.byId("coal").orElseThrow().particleColor(), bad);
            assertEquals(1, handler.level(Level.WARNING).size(), bad);
            assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains("particle-color"), bad);
        }
    }

    @Test
    void aSixHexDigitParticleColorParsesToThePackedInt() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FuelProfiles profiles = FuelProfiles.from(section("""
                fuels:
                  coal:
                    particle-color: 'aabbcc'
                """), log[0]);

        assertEquals(0xAABBCC, profiles.byId("coal").orElseThrow().particleColor(),
                "lowercase hex parses, and the value is packed 0xRRGGBB");
        assertTrue(handler.level(Level.WARNING).isEmpty());
    }

    @Test
    void oneInvalidFieldDoesNotDiscardTheFuelsOtherValidFields() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FuelProfiles profiles = FuelProfiles.from(section("""
                fuels:
                  coal:
                    light-level: 99
                    reach: 12
                    runtime-ticks: 2000
                    particle-color: '010203'
                """), log[0]);

        FuelProfile coal = profiles.byId("coal").orElseThrow();
        assertEquals(FuelProfiles.defaults().byId("coal").orElseThrow().lightLevel(), coal.lightLevel(),
                "the invalid light-level falls back");
        assertEquals(12, coal.reach(), "a valid neighbour must survive");
        assertEquals(2000, coal.runtimeTicks(), "a valid neighbour must survive");
        assertEquals(0x010203, coal.particleColor(), "a valid neighbour must survive");
        assertEquals(1, handler.level(Level.WARNING).size(), "only the one bad field warns");
    }

    // --- forMaterial mapping (fixed code, not config). -----------------------------------------

    @Test
    void forMaterialResolvesCoalForBothCoalAndCharcoal() {
        FuelProfiles defaults = FuelProfiles.defaults();
        Optional<FuelProfile> coal = defaults.byId("coal");

        assertEquals(coal, defaults.forMaterial(Material.COAL));
        assertEquals(coal, defaults.forMaterial(Material.CHARCOAL));
    }

    @Test
    void forMaterialResolvesTheRemainingThreeInputs() {
        FuelProfiles defaults = FuelProfiles.defaults();

        assertEquals(defaults.byId("glowstone_dust"), defaults.forMaterial(Material.GLOWSTONE_DUST));
        assertEquals(defaults.byId("redstone"), defaults.forMaterial(Material.REDSTONE));
        assertEquals(defaults.byId("amethyst_shard"), defaults.forMaterial(Material.AMETHYST_SHARD));
    }

    @Test
    void forMaterialIsEmptyForAnUnmappedMaterial() {
        assertTrue(FuelProfiles.defaults().forMaterial(Material.DIRT).isEmpty());
    }

    @Test
    void byIdIsEmptyForAnUnknownId() {
        assertTrue(FuelProfiles.defaults().byId("nope").isEmpty());
    }

    // --- Never-throw discipline, and the wiring-error guards. ----------------------------------

    @Test
    void nullArgumentsThrowNullPointerException() {
        Logger[] log = new Logger[1];
        newLogger(log);

        NullPointerException nullRoot =
                assertThrows(NullPointerException.class, () -> FuelProfiles.from(null, log[0]));
        assertEquals("root", nullRoot.getMessage());

        NullPointerException nullLogger = assertThrows(
                NullPointerException.class, () -> FuelProfiles.from(section("{}"), null));
        assertEquals("logger", nullLogger.getMessage());
    }

    @Test
    void noHostileValueEverThrows() {
        List<String> hostile = List.of(
                "{}",
                "fuels:\n",
                "fuels: false\n",
                "fuels:\n  coal: false\n",
                "fuels:\n  coal:\n    light-level: banana\n",
                "fuels:\n  coal:\n    light-level: [1, 2]\n",
                "fuels:\n  coal:\n    light-level:\n      nested: 1\n",
                "fuels:\n  coal:\n    reach: .inf\n",
                "fuels:\n  coal:\n    runtime-ticks: .nan\n",
                "fuels:\n  coal:\n    runtime-ticks: 9000000000000000000\n",
                "fuels:\n  coal:\n    particle-color: 123456\n",
                "fuels:\n  coal:\n    particle-color: [1, 2]\n",
                "fuels:\n  coal:\n    particle-color:\n      nested: 1\n");

        for (String yaml : hostile) {
            Logger[] log = new Logger[1];
            RecordingHandler handler = newLogger(log);
            FuelProfiles profiles =
                    assertDoesNotThrow(() -> FuelProfiles.from(section(yaml), log[0]), yaml);
            assertNotNull(profiles, yaml);
            for (LogRecord record : handler.level(Level.WARNING)) {
                assertTrue(!record.getMessage().contains("MemorySection"),
                        "a Bukkit internal toString must never reach an operator: "
                                + record.getMessage());
            }
        }
    }

    // --- The shipped YAML must agree with the built-in roster. ---------------------------------

    @Test
    void theShippedConfigYmlMatchesTheDefaults() throws IOException {
        Path shipped = Path.of("src", "main", "resources", "config.yml");
        assertTrue(Files.exists(shipped), "shipped config.yml is missing: " + shipped);

        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        YamlConfiguration shippedConfig;
        try (Reader reader = Files.newBufferedReader(shipped)) {
            shippedConfig = YamlConfiguration.loadConfiguration(reader);
        }

        assertEquals(FuelProfiles.defaults(), FuelProfiles.from(shippedConfig, log[0]),
                "the fuel values in src/main/resources/config.yml must equal FuelProfiles.defaults(); "
                        + "a fresh install reads the YAML while an upgraded server reads the record, so "
                        + "any difference splits behaviour across servers running the same JAR");
        assertTrue(handler.level(Level.WARNING).isEmpty(),
                "the shipped config.yml must not contain a value this plugin warns about");
    }
}
