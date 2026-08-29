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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.xpfarm.flashlight.fuel.FuelProfiles;

/**
 * Unit tests for {@link FlashlightConfig}. All configs are built with {@link
 * YamlConfiguration#loadConfiguration(Reader)} from an in-memory YAML string -- no server, no plugin
 * instance -- except {@link #theShippedConfigYmlParsesWithNoWarnings()}, which reads the real
 * {@code src/main/resources/config.yml} off disk.
 */
final class ConfigValidationTest {

    private static final String VALID_SHA1 = "da39a3ee5e6b4b0d3255bfef95601890afd80709";
    private static final String BUILT_IN_SHA1 = "0123456789abcdef0123456789abcdef01234567";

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
                ConfigValidationTest.class.getName() + "." + LOGGER_SEQ.incrementAndGet());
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
    void fullyValidConfigEnablesPackDelivery() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        ConfigurationSection config = section("""
                resource-pack:
                  enabled: true
                  url: 'https://example.com/pack.zip'
                  sha1: '%s'
                geyser:
                  install-assets: true
                """.formatted(VALID_SHA1));

        FlashlightConfig result = FlashlightConfig.from(config, log[0], PackDefaults.empty());

        assertTrue(result.packDeliveryEnabled());
        assertEquals("https://example.com/pack.zip", result.resourcePackUrl());
        assertEquals(VALID_SHA1, result.resourcePackSha1());
        assertTrue(result.geyserInstallAssets());
        assertTrue(handler.level(Level.WARNING).isEmpty(), "no warnings expected for a valid config");
    }

    @Test
    void httpUrlIsRefused() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: 'http://example.com/pack.zip'
                  sha1: '%s'
                """.formatted(VALID_SHA1)), log[0], PackDefaults.empty());

        assertFalse(result.packDeliveryEnabled());
        assertEquals(1, handler.level(Level.WARNING).size());
        assertTrue(handler.level(Level.WARNING).get(0).getMessage().contains("http"));
    }

    @Test
    void malformedUrlIsRefused() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: 'https://exa mple.com/pack zip file.zip'
                  sha1: '%s'
                """.formatted(VALID_SHA1)), log[0], PackDefaults.empty());

        assertFalse(result.packDeliveryEnabled());
        assertEquals(1, handler.level(Level.WARNING).size());
    }

    @Test
    void uppercaseHexSha1IsRefused() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: 'https://example.com/pack.zip'
                  sha1: '%s'
                """.formatted(VALID_SHA1.toUpperCase(Locale.ROOT))), log[0], PackDefaults.empty());

        assertFalse(result.packDeliveryEnabled());
        assertEquals(1, handler.level(Level.WARNING).size());
        assertTrue(handler.level(Level.WARNING).get(0).getMessage().toLowerCase(Locale.ROOT)
                .contains("uppercase"));
    }

    @Test
    void aSha1OfTheWrongLengthIsRefused() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: 'https://example.com/pack.zip'
                  sha1: '%s'
                """.formatted(VALID_SHA1.substring(0, 39))), log[0], PackDefaults.empty());

        assertFalse(result.packDeliveryEnabled());
        assertEquals(1, handler.level(Level.WARNING).size());
    }

    @Test
    void emptyUrlAndSha1WithNoBuiltInDefaultsDisableDeliveryViaInfoNotWarning() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: ''
                  sha1: ''
                """), log[0], PackDefaults.empty());

        assertFalse(result.packDeliveryEnabled());
        assertTrue(handler.level(Level.WARNING).isEmpty(), "empty values must not warn");
        assertEquals(1, handler.level(Level.INFO).size());
    }

    @Test
    void missingSectionsFallBackToDefaults() {
        Logger[] log = new Logger[1];
        newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section(""), log[0], PackDefaults.empty());

        assertTrue(result.resourcePackEnabled());
        assertEquals("", result.resourcePackUrl());
        assertEquals("", result.resourcePackSha1());
        assertTrue(result.geyserInstallAssets());
        assertFalse(result.packDeliveryEnabled());
        assertEquals(BeamSettings.defaults(), result.beam());
        assertEquals(FuelProfiles.defaults(), result.fuels());
    }

    @Test
    void booleansReadCorrectly() {
        Logger[] log = new Logger[1];
        newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  enabled: false
                geyser:
                  install-assets: false
                """), log[0], PackDefaults.empty());

        assertFalse(result.resourcePackEnabled());
        assertFalse(result.geyserInstallAssets());
    }

    @Test
    void packDeliveryDisabledWhenResourcePackDisabledEvenIfUrlAndSha1AreValid() {
        Logger[] log = new Logger[1];
        newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  enabled: false
                  url: 'https://example.com/pack.zip'
                  sha1: '%s'
                """.formatted(VALID_SHA1)), log[0], PackDefaults.empty());

        assertFalse(result.packDeliveryEnabled());
    }

    @Test
    void emptyConfigFallsBackToBuiltInDefaultsAndEnablesDelivery() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: ''
                  sha1: ''
                """), log[0], PackDefaults.of("https://example.com/built-in-pack.zip", BUILT_IN_SHA1));

        assertTrue(result.packDeliveryEnabled(), "built-in values must be used when config is empty");
        assertEquals("https://example.com/built-in-pack.zip", result.resourcePackUrl());
        assertEquals(BUILT_IN_SHA1, result.resourcePackSha1());
        assertTrue(handler.level(Level.WARNING).isEmpty(), "a built-in default is not itself stale");
    }

    @Test
    void nonEmptyConfigValuesWinOverBuiltInDefaults() {
        Logger[] log = new Logger[1];
        newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: 'https://example.com/operator-pack.zip'
                  sha1: '%s'
                """.formatted(VALID_SHA1)),
                log[0], PackDefaults.of("https://example.com/built-in-pack.zip", BUILT_IN_SHA1));

        assertTrue(result.packDeliveryEnabled());
        assertEquals("https://example.com/operator-pack.zip", result.resourcePackUrl());
        assertEquals(VALID_SHA1, result.resourcePackSha1());
    }

    /**
     * {@code url} and {@code sha1} resolve independently, so an operator who sets only one of the two
     * pairs a custom value with a built-in default that almost certainly belongs to a different pack.
     * Both halves pass validation on their own, so this must be caught as a partial override: WARNING
     * naming both keys, delivery disabled.
     */
    @Test
    void aPartialOverrideIsRefused() {
        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: 'https://example.com/custom-pack.zip'
                  sha1: ''
                """), log[0], PackDefaults.of("https://example.com/built-in-pack.zip", BUILT_IN_SHA1));

        assertFalse(result.packDeliveryEnabled(), "a partial override must disable pack delivery");
        assertEquals(1, handler.level(Level.WARNING).size());
        String message = handler.level(Level.WARNING).get(0).getMessage();
        assertTrue(message.contains("resource-pack.url"));
        assertTrue(message.contains("resource-pack.sha1"));
        assertTrue(handler.level(Level.INFO).isEmpty(),
                "the partial-override warning replaces the unrelated 'not configured' INFO message");
    }

    @Test
    void beamSettingsArePopulatedFromTheConfig() {
        Logger[] log = new Logger[1];
        newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                beam:
                  update-ticks: 4
                item:
                  max-durability: 200
                """), log[0], PackDefaults.empty());

        assertEquals(4, result.beam().updateTicks());
        assertEquals(200, result.beam().maxDurability());
    }

    @Test
    void fuelProfilesArePopulatedFromTheConfig() {
        Logger[] log = new Logger[1];
        newLogger(log);

        FlashlightConfig result = FlashlightConfig.from(section("""
                fuels:
                  coal:
                    light-level: 12
                """), log[0], PackDefaults.empty());

        assertEquals(12, result.fuels().byId("coal").orElseThrow().lightLevel());
    }

    /**
     * The canonical constructor re-derives {@code packDeliveryEnabled}, so an inconsistent instance
     * cannot be built even deliberately -- a malformed URL forces delivery off regardless of what was
     * passed for the derived flag.
     */
    @Test
    void canonicalConstructorCannotProduceAnInconsistentInstance() {
        FlashlightConfig lyingAboutABadUrl = new FlashlightConfig(
                true, "not a url", VALID_SHA1, true, true,
                BeamSettings.defaults(), FuelProfiles.defaults());
        assertFalse(lyingAboutABadUrl.packDeliveryEnabled(),
                "a malformed URL must force packDeliveryEnabled false regardless of what was passed");

        FlashlightConfig lyingAboutHttp = new FlashlightConfig(
                true, "http://example.com/pack.zip", VALID_SHA1, true, true,
                BeamSettings.defaults(), FuelProfiles.defaults());
        assertFalse(lyingAboutHttp.packDeliveryEnabled(), "an http URL must force delivery false");

        FlashlightConfig lyingAboutSha1 = new FlashlightConfig(
                true, "https://example.com/pack.zip", "NOTAHASH", true, true,
                BeamSettings.defaults(), FuelProfiles.defaults());
        assertFalse(lyingAboutSha1.packDeliveryEnabled(), "an invalid sha1 must force delivery false");

        FlashlightConfig genuinelyValid = new FlashlightConfig(
                true, "https://example.com/pack.zip", VALID_SHA1, true, false,
                BeamSettings.defaults(), FuelProfiles.defaults());
        assertTrue(genuinelyValid.packDeliveryEnabled(),
                "valid inputs must enable delivery even if false was passed for the derived value");
    }

    @Test
    void enabledPlusEmptyUrlResolvesToDeliveryDisabled() {
        FlashlightConfig config = new FlashlightConfig(
                true, "", VALID_SHA1, true, true,
                BeamSettings.defaults(), FuelProfiles.defaults());
        assertFalse(config.packDeliveryEnabled(),
                "resource-pack.enabled with an empty url cannot resolve to delivery enabled");
    }

    /**
     * The convenience {@code from(config, logger)} overload loads {@link PackDefaults} from the
     * classpath. It must never throw, and with an otherwise-empty config its delivery-enabled result
     * must agree with whatever the built-in PackDefaults hold -- disabled on a plain build (empty
     * url/sha1), enabled on a release build where CI baked in {@code -Dflashlight.pack.sha1} and the
     * filtered url. Asserting a fixed "disabled" here would wrongly fail the very build that ships the
     * pack, so the assertion tracks the built-in defaults instead of the plain-build case alone.
     */
    @Test
    void theClasspathOverloadNeverThrowsAndTracksTheBuiltInDefaults() {
        Logger[] log = new Logger[1];
        newLogger(log);

        PackDefaults builtIn = PackDefaults.load(log[0]);
        boolean builtInDeliverable = !builtIn.url().isEmpty() && !builtIn.sha1().isEmpty();

        FlashlightConfig result = FlashlightConfig.from(section("""
                resource-pack:
                  url: ''
                  sha1: ''
                """), log[0]);

        assertEquals(builtInDeliverable, result.packDeliveryEnabled(),
                "the classpath overload must enable delivery exactly when the built-in PackDefaults "
                        + "carry both a url and a sha1");
    }

    @Test
    void theShippedConfigYmlParsesWithNoWarnings() throws Exception {
        Path shipped = Path.of("src", "main", "resources", "config.yml");
        assertTrue(Files.exists(shipped), "shipped config.yml is missing: " + shipped);

        Logger[] log = new Logger[1];
        RecordingHandler handler = newLogger(log);

        YamlConfiguration shippedConfig;
        try (Reader reader = Files.newBufferedReader(shipped)) {
            shippedConfig = YamlConfiguration.loadConfiguration(reader);
        }

        FlashlightConfig result = FlashlightConfig.from(shippedConfig, log[0], PackDefaults.empty());

        assertTrue(result.resourcePackEnabled());
        assertEquals("", result.resourcePackUrl());
        assertEquals("", result.resourcePackSha1());
        assertTrue(result.geyserInstallAssets());
        assertFalse(result.packDeliveryEnabled());
        assertEquals(BeamSettings.defaults(), result.beam());
        assertEquals(FuelProfiles.defaults(), result.fuels());
        assertTrue(handler.level(Level.WARNING).isEmpty(),
                "the shipped config.yml must not contain a value this plugin warns about");
    }
}
