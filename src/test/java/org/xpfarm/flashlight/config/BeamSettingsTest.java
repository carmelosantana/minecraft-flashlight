/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BeamSettings}. Configs are built from in-memory YAML strings via {@link
 * YamlConfiguration#loadConfiguration(Reader)} -- no server, no plugin instance. The one exception
 * is {@link #theShippedConfigYmlMatchesTheRecordDefaults()}, which reads the real
 * {@code src/main/resources/config.yml} off disk on purpose.
 */
final class BeamSettingsTest {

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
                BeamSettingsTest.class.getName() + "." + LOGGER_SEQ.incrementAndGet());
        logger.setUseParentHandlers(false);
        RecordingHandler handler = new RecordingHandler();
        logger.addHandler(handler);
        out[0] = logger;
        return handler;
    }

    private static ConfigurationSection section(String yaml) {
        return YamlConfiguration.loadConfiguration(new StringReader(yaml));
    }

    @Test
    void aFullyValidConfigParses() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section("""
                beam:
                  update-ticks: 2
                  smoothing-ticks: 5
                  max-range:
                    direct: 30
                    glow: 8
                  glow:
                    pitch-min-degrees: 20.0
                    pitch-max-degrees: 60.0
                  shaft:
                    start: 2.0
                    spacing: 2.5
                    dust-size: 1.4
                light:
                  spawn-suppress: false
                item:
                  max-durability: 250
                """), log[0]);

        assertEquals(2, settings.updateTicks());
        assertEquals(5, settings.smoothingTicks());
        assertEquals(30, settings.maxRangeDirect());
        assertEquals(8, settings.maxRangeGlow());
        assertEquals(20.0, settings.pitchMinDegrees());
        assertEquals(60.0, settings.pitchMaxDegrees());
        assertFalse(settings.spawnSuppress());
        assertEquals(250, settings.maxDurability());
        assertEquals(2.0, settings.shaftStart());
        assertEquals(2.5, settings.shaftSpacing());
        assertEquals(1.4, settings.shaftDustSize());
        assertTrue(handler.level(Level.WARNING).isEmpty(), "no warnings expected for a valid config");
    }

    @Test
    void anEmptyConfigYieldsDefaultsWithNoWarnings() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section("{}"), log[0]);

        assertEquals(BeamSettings.defaults(), settings);
        assertTrue(handler.level(Level.WARNING).isEmpty(), "an absent key is not a misconfiguration");
    }

    @Test
    void aZeroUpdateTicksWarnsAndFallsBack() {
        assertIntKeyWarnsAndFallsBack("beam:\n  update-ticks: 0\n", "update-ticks",
                BeamSettings.defaults().updateTicks(), BeamSettings::updateTicks);
    }

    @Test
    void aZeroSmoothingTicksWarnsAndFallsBack() {
        assertIntKeyWarnsAndFallsBack("beam:\n  smoothing-ticks: 0\n", "smoothing-ticks",
                BeamSettings.defaults().smoothingTicks(), BeamSettings::smoothingTicks);
    }

    @Test
    void aZeroDirectRangeWarnsAndFallsBack() {
        assertIntKeyWarnsAndFallsBack("beam:\n  max-range:\n    direct: 0\n", "max-range.direct",
                BeamSettings.defaults().maxRangeDirect(), BeamSettings::maxRangeDirect);
    }

    @Test
    void aZeroGlowRangeWarnsAndFallsBack() {
        assertIntKeyWarnsAndFallsBack("beam:\n  max-range:\n    glow: 0\n", "max-range.glow",
                BeamSettings.defaults().maxRangeGlow(), BeamSettings::maxRangeGlow);
    }

    @Test
    void aMaxDurabilityBelowTwoWarnsAndFallsBack() {
        assertIntKeyWarnsAndFallsBack("item:\n  max-durability: 1\n", "max-durability",
                BeamSettings.defaults().maxDurability(), BeamSettings::maxDurability);
    }

    /** A durability of exactly 2 is the smallest legal value and is accepted as written. */
    @Test
    void aMaxDurabilityOfTwoIsAccepted() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section("item:\n  max-durability: 2\n"), log[0]);

        assertEquals(2, settings.maxDurability());
        assertTrue(handler.level(Level.WARNING).isEmpty());
    }

    /**
     * The pitch band is a cross-field rule: an inverted band (min greater than max) is refused as a
     * pair -- a WARNING naming both keys, and BOTH values reset to their defaults, never one silently
     * kept over the other.
     */
    @Test
    void anInvertedPitchBandWarnsOnceAndResetsBothToDefaults() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section("""
                beam:
                  glow:
                    pitch-min-degrees: 50.0
                    pitch-max-degrees: 10.0
                """), log[0]);

        assertEquals(BeamSettings.defaults().pitchMinDegrees(), settings.pitchMinDegrees());
        assertEquals(BeamSettings.defaults().pitchMaxDegrees(), settings.pitchMaxDegrees());
        assertEquals(1, handler.level(Level.WARNING).size());
        String message = handler.level(Level.WARNING).get(0).getMessage();
        assertTrue(message.contains("pitch-min-degrees"), "warning must name the min key");
        assertTrue(message.contains("pitch-max-degrees"), "warning must name the max key");
    }

    /** A band where min equals max is legal (a degenerate but valid single-angle band). */
    @Test
    void aPitchBandWithMinEqualToMaxIsAccepted() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section("""
                beam:
                  glow:
                    pitch-min-degrees: 30.0
                    pitch-max-degrees: 30.0
                """), log[0]);

        assertEquals(30.0, settings.pitchMinDegrees());
        assertEquals(30.0, settings.pitchMaxDegrees());
        assertTrue(handler.level(Level.WARNING).isEmpty());
    }

    @Test
    void aNonFinitePitchWarnsAndFallsBack() {
        for (String literal : List.of(".inf", "-.inf", ".nan", "1.0e+400")) {
            Logger[] log = new Logger[1];
            RecordingHandler handler = newLogger(log);

            BeamSettings settings = BeamSettings.from(section(
                    "beam:\n  glow:\n    pitch-min-degrees: " + literal + "\n"), log[0]);

            assertEquals(BeamSettings.defaults().pitchMinDegrees(), settings.pitchMinDegrees(), literal);
            assertEquals(1, handler.level(Level.WARNING).size(), literal);
            assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains("pitch-min-degrees"),
                    literal);
        }
    }

    @Test
    void oneInvalidValueDoesNotDiscardTheOthers() {
        Logger[] log = new Logger[1];
        newLogger(log);

        BeamSettings settings = BeamSettings.from(section("""
                beam:
                  update-ticks: 0
                  smoothing-ticks: 7
                """), log[0]);

        assertEquals(BeamSettings.defaults().updateTicks(), settings.updateTicks());
        assertEquals(7, settings.smoothingTicks(), "a valid neighbour must survive");
    }

    /** A wrong-typed value is indistinguishable from an absent one: silent default, no WARNING. */
    @Test
    void aWrongTypedNumericValueIsSilentlyTheDefault() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section("beam:\n  update-ticks: banana\n"), log[0]);

        assertEquals(BeamSettings.defaults().updateTicks(), settings.updateTicks());
        assertTrue(handler.level(Level.WARNING).isEmpty(), "a wrong-typed value warns like absence: not at all");
    }

    @Test
    void noHostileValueEverThrows() {
        List<String> hostile = List.of(
                "{}",
                "beam:\n",
                "beam: false\n",
                "beam:\n  max-range: false\n",
                "beam:\n  update-ticks: [1, 2]\n",
                "beam:\n  glow:\n    pitch-min-degrees: [1, 2]\n",
                "beam:\n  update-ticks:\n    nested: 1\n",
                "beam:\n  glow:\n    pitch-min-degrees:\n      nested: 1\n",
                "beam:\n  update-ticks: 9000000000000000000\n",
                "item:\n  max-durability: -9000000000000000000\n",
                "beam:\n  glow:\n    pitch-min-degrees: .nan\n    pitch-max-degrees: .inf\n",
                "light:\n  spawn-suppress: fasle\n",
                "light:\n  spawn-suppress: 0\n");

        for (String yaml : hostile) {
            Logger[] log = new Logger[1];
            RecordingHandler handler = newLogger(log);
            BeamSettings settings =
                    assertDoesNotThrow(() -> BeamSettings.from(section(yaml), log[0]), yaml);
            assertNotNull(settings, yaml);
            for (LogRecord record : handler.level(Level.WARNING)) {
                assertFalse(record.getMessage().contains("MemorySection"),
                        "a Bukkit internal toString must never reach an operator: " + record.getMessage());
            }
        }
    }

    @Test
    void nullArgumentsThrowNullPointerException() {
        Logger[] log = new Logger[1];
        newLogger(log);

        NullPointerException nullRoot =
                assertThrows(NullPointerException.class, () -> BeamSettings.from(null, log[0]));
        assertEquals("root", nullRoot.getMessage());

        NullPointerException nullLogger =
                assertThrows(NullPointerException.class, () -> BeamSettings.from(section("{}"), null));
        assertEquals("logger", nullLogger.getMessage());
    }

    /**
     * Pins the shipped {@code config.yml} against {@link BeamSettings#defaults()}: a fresh install
     * reads the YAML while an upgraded server reads the record, so any divergence would split
     * behaviour across servers running the same JAR. Zero WARNINGs is asserted alongside equality
     * because an invalid value would fall back to its default and satisfy equality on its own.
     */
    @Test
    void theShippedConfigYmlMatchesTheRecordDefaults() throws IOException {
        Path shipped = Path.of("src", "main", "resources", "config.yml");
        assertTrue(Files.exists(shipped), "shipped config.yml is missing: " + shipped);

        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        YamlConfiguration shippedConfig;
        try (Reader reader = Files.newBufferedReader(shipped)) {
            shippedConfig = YamlConfiguration.loadConfiguration(reader);
        }

        assertEquals(BeamSettings.defaults(), BeamSettings.from(shippedConfig, log[0]),
                "the beam/light/item values in src/main/resources/config.yml must equal "
                        + "BeamSettings.defaults()");
        assertTrue(handler.level(Level.WARNING).isEmpty(),
                "the shipped config.yml must not contain a value this plugin warns about");
    }

    @Test
    void aShaftStartBelowZeroWarnsAndFallsBack() {
        assertDoubleKeyWarnsAndFallsBack("beam:\n  shaft:\n    start: -1.0\n", "shaft.start",
                BeamSettings.defaults().shaftStart(), BeamSettings::shaftStart);
    }

    @Test
    void aShaftStartAboveSixtyFourWarnsAndFallsBack() {
        assertDoubleKeyWarnsAndFallsBack("beam:\n  shaft:\n    start: 65.0\n", "shaft.start",
                BeamSettings.defaults().shaftStart(), BeamSettings::shaftStart);
    }

    @Test
    void aShaftSpacingBelowTheMinimumWarnsAndFallsBack() {
        assertDoubleKeyWarnsAndFallsBack("beam:\n  shaft:\n    spacing: 0.0\n", "shaft.spacing",
                BeamSettings.defaults().shaftSpacing(), BeamSettings::shaftSpacing);
    }

    @Test
    void aShaftDustSizeAboveFourWarnsAndFallsBack() {
        assertDoubleKeyWarnsAndFallsBack("beam:\n  shaft:\n    dust-size: 5.0\n", "shaft.dust-size",
                BeamSettings.defaults().shaftDustSize(), BeamSettings::shaftDustSize);
    }

    /** A shaft start of exactly 0 (particles begin at the eye) is legal and accepted as written. */
    @Test
    void aShaftStartOfZeroIsAccepted() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section("beam:\n  shaft:\n    start: 0.0\n"), log[0]);

        assertEquals(0.0, settings.shaftStart());
        assertTrue(handler.level(Level.WARNING).isEmpty());
    }

    private static void assertDoubleKeyWarnsAndFallsBack(
            String yaml, String keyFragment, double expectedFallback,
            java.util.function.ToDoubleFunction<BeamSettings> reader) {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section(yaml), log[0]);

        assertEquals(expectedFallback, reader.applyAsDouble(settings));
        assertEquals(1, handler.level(Level.WARNING).size(), yaml);
        assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains(keyFragment),
                "warning must name the key: " + handler.level(Level.WARNING).get(0).getMessage());
    }

    private static void assertIntKeyWarnsAndFallsBack(
            String yaml, String keyFragment, int expectedFallback,
            java.util.function.ToIntFunction<BeamSettings> reader) {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        BeamSettings settings = BeamSettings.from(section(yaml), log[0]);

        assertEquals(expectedFallback, reader.applyAsInt(settings));
        assertEquals(1, handler.level(Level.WARNING).size(), yaml);
        assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains(keyFragment),
                "warning must name the key: " + handler.level(Level.WARNING).get(0).getMessage());
    }
}
