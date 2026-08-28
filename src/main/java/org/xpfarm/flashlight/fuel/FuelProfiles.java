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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * The fuel roster: the canonical set of {@link FuelProfile}s every later feature reads.
 *
 * <p>Follows the same tolerant discipline as the rest of the plugin's config layer: {@link #from}
 * never throws for a bad config <em>value</em>, never blocks the plugin enabling, and an invalid
 * value logs a WARNING naming the key and falls back to that key's default. One bad field never
 * discards the fuel's other valid fields, and an absent fuel (or an absent {@code fuels} section)
 * takes its default silently -- absence is an upgrade, not a mistake.
 *
 * <h2>The roster is the four canonical fuels, fixed in code</h2>
 *
 * <p>{@link #from} reads exactly {@code coal}, {@code glowstone_dust}, {@code redstone}, and
 * {@code amethyst_shard} -- the ids the {@link #forMaterial} mapping and the shipped {@code
 * config.yml} name. An operator can retune those four but cannot invent a fifth from config: a fuel
 * with no {@link Material} that loads it and no downstream feature that knows its id would be inert,
 * so the roster's membership is code, only its values are config.
 *
 * <h2>Wrong-typed values are silent; out-of-range numbers warn</h2>
 *
 * <p>As in {@code ChargeSettings}, the numeric keys mirror Bukkit's own coercion: a value that is
 * not a number at all (a string, list, or mapping where a number was expected) is indistinguishable
 * from an absent key and takes the default with no WARNING. Only a value that arrives as a
 * <em>number</em> and fails its range or well-formedness check is reported. {@code particle-color}
 * is the exception, because its valid form <em>is</em> a string: any present value that is not a
 * 6-hex-digit string warns and falls back.
 */
public record FuelProfiles(Map<String, FuelProfile> profiles) {

    private static final String BASE = "fuels.";

    private static final int MIN_LIGHT_LEVEL = 0;
    private static final int MAX_LIGHT_LEVEL = 15;

    /** A present {@code particle-color} must be exactly six hexadecimal digits, case-insensitive. */
    private static final Pattern SIX_HEX = Pattern.compile("[0-9a-fA-F]{6}");

    private static final FuelProfiles DEFAULTS = new FuelProfiles(orderedRoster(
            new FuelProfile("coal", 10, 8, 6000, 0xFFC864),
            new FuelProfile("glowstone_dust", 15, 20, 18000, 0xFFFFF0),
            new FuelProfile("redstone", 9, 10, 18000, 0xFF3030),
            new FuelProfile("amethyst_shard", 14, 24, 12000, 0xC8B0FF)));

    /**
     * Defensively copies the roster so an instance is immutable regardless of the caller's map.
     *
     * <p>The copy is an insertion-ordered {@link LinkedHashMap} rather than {@link Map#copyOf} so
     * that iteration order stays the config/roster order; equality is unaffected either way.
     */
    public FuelProfiles {
        profiles = new LinkedHashMap<>(Objects.requireNonNull(profiles, "profiles"));
    }

    /** The shipped roster, matching {@code src/main/resources/config.yml} exactly. */
    public static FuelProfiles defaults() {
        return DEFAULTS;
    }

    /**
     * Reads and validates the {@code fuels.*} subtree from the plugin's root config section.
     *
     * <p>Never throws for a bad config <em>value</em>. A null {@code root} or {@code logger} is a
     * different thing -- a wiring mistake in the plugin's own code, not an operator's typo -- and
     * fails fast with {@link NullPointerException}.
     *
     * @param root the root section, typically the plugin's {@code FileConfiguration}; must not be
     *     null. An absent {@code fuels} subtree is not an error: every fuel simply takes its default.
     * @param logger where WARNINGs about invalid values are written; must not be null
     */
    public static FuelProfiles from(ConfigurationSection root, Logger logger) {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(logger, "logger");

        Map<String, FuelProfile> roster = new LinkedHashMap<>();
        for (FuelProfile def : DEFAULTS.profiles.values()) {
            roster.put(def.id(), readFuel(root, def, logger));
        }
        return new FuelProfiles(roster);
    }

    /** Looks up a profile by its canonical fuel id; empty for an unknown id. */
    public Optional<FuelProfile> byId(String fuelId) {
        return Optional.ofNullable(profiles.get(fuelId));
    }

    /**
     * Maps a refuel input item to its fuel profile. The mapping is fixed code, not config:
     * {@code COAL} and {@code CHARCOAL} both load {@code coal}; {@code GLOWSTONE_DUST},
     * {@code REDSTONE}, and {@code AMETHYST_SHARD} load the fuel of the same name. Any other
     * material is not a fuel and yields an empty result.
     */
    public Optional<FuelProfile> forMaterial(Material material) {
        String fuelId = switch (material) {
            case COAL, CHARCOAL -> "coal";
            case GLOWSTONE_DUST -> "glowstone_dust";
            case REDSTONE -> "redstone";
            case AMETHYST_SHARD -> "amethyst_shard";
            default -> null;
        };
        return fuelId == null ? Optional.empty() : byId(fuelId);
    }

    private static FuelProfile readFuel(ConfigurationSection root, FuelProfile def, Logger logger) {
        String base = BASE + def.id() + ".";
        int lightLevel = wholeNumberInRange(
                root, base + "light-level", MIN_LIGHT_LEVEL, MAX_LIGHT_LEVEL, def.lightLevel(),
                logger);
        int reach = wholeNumberInRange(
                root, base + "reach", 1, Integer.MAX_VALUE, def.reach(), logger);
        int runtimeTicks = wholeNumberInRange(
                root, base + "runtime-ticks", 1, Integer.MAX_VALUE, def.runtimeTicks(), logger);
        int particleColor = particleColor(
                root, base + "particle-color", def.particleColor(), logger);
        return new FuelProfile(def.id(), lightLevel, reach, runtimeTicks, particleColor);
    }

    /**
     * Reads an int key with both bounds inclusive, reporting the value the operator actually wrote.
     *
     * <p>The same raw-object read as {@code ChargeSettings}: {@link ConfigurationSection#getInt} is
     * avoided because it funnels every {@code Number} through {@code intValue()}, which truncates a
     * fraction and <em>wraps</em> an out-of-range magnitude -- so a range check downstream would
     * only ever see a value the operator never typed. {@code doubleValue()} is exact for every
     * int-range integer and does not wrap, so an out-of-range magnitude stays out of range and an
     * unrepresentable one (a {@code BigInteger}) becomes infinite rather than a plausible small int.
     * A wrong-typed value is silently the default, matching the documented policy.
     */
    private static int wholeNumberInRange(
            ConfigurationSection root, String key, int minimum, int maximum, int fallback,
            Logger logger) {
        Object raw = root.get(key, null);
        if (raw == null) {
            return fallback; // absent, or nested under a scalar: the default, silently
        }
        if (!(raw instanceof Number number)) {
            return fallback; // wrong type: indistinguishable from absent, by documented policy
        }
        double written = number.doubleValue();
        if (!Double.isFinite(written)
                || written != Math.floor(written)
                || written < minimum
                || written > maximum) {
            warn(key, raw, "a whole number from " + minimum + " to " + maximum, fallback, logger);
            return fallback;
        }
        return (int) written;
    }

    /**
     * Reads a {@code particle-color} key, parsing a 6-hex-digit string into a packed {@code
     * 0xRRGGBB} int.
     *
     * <p>Absent takes the default silently; any other present value -- a short or non-hex string, or
     * a non-string such as an all-digit value YAML resolved to a number -- warns and falls back to
     * that fuel's default colour. The raw object is read (rather than {@code getString}) for the
     * same defaults-source-of-truth reason as the numeric keys, and so a mapping written where a
     * scalar was expected is rejected as "not a 6-hex-digit string" without its {@code MemorySection}
     * {@code toString} reaching the WARNING.
     */
    private static int particleColor(
            ConfigurationSection root, String key, int fallback, Logger logger) {
        Object raw = root.get(key, null);
        if (raw == null) {
            return fallback; // absent: the default, silently
        }
        if (raw instanceof String text && SIX_HEX.matcher(text).matches()) {
            return Integer.parseInt(text, 16);
        }
        warn(key, describe(raw), "a 6-hex-digit colour string (RRGGBB)",
                String.format("%06X", fallback), logger);
        return fallback;
    }

    /**
     * Renders a rejected {@code particle-color} value for the WARNING. A {@link ConfigurationSection}
     * (the shape a nested mapping produces) has a noisy internal {@code toString}; naming its type
     * keeps a Bukkit internal out of an operator-facing message. Every other value prints itself.
     */
    private static Object describe(Object raw) {
        return raw instanceof ConfigurationSection ? "a nested section" : raw;
    }

    private static void warn(
            String key, Object value, String requirement, Object fallback, Logger logger) {
        logger.warning(key + " is " + value + " but must be " + requirement
                + "; falling back to " + fallback + ".");
    }

    private static Map<String, FuelProfile> orderedRoster(FuelProfile... fuels) {
        Map<String, FuelProfile> roster = new LinkedHashMap<>();
        for (FuelProfile fuel : fuels) {
            roster.put(fuel.id(), fuel);
        }
        return roster;
    }
}
