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

import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Validated view of the beam-shaping keys of {@code config.yml}: the {@code beam}, {@code light},
 * and {@code item} subtrees.
 *
 * <p>Follows the same tolerant discipline as the rest of the plugin's config layer: {@link #from}
 * never throws for a bad config <em>value</em>, never blocks the plugin enabling, and an invalid
 * value logs a WARNING naming the key and falls back to that key's default. One bad value never
 * discards its valid neighbours, and an absent key takes its default silently -- absence is an
 * upgrade, not a mistake.
 *
 * <h2>Wrong-typed values are silent; out-of-range numbers warn</h2>
 *
 * <p>As in {@code FuelProfiles}, the numeric keys mirror Bukkit's own coercion: a value that is not
 * a number at all (a string, list, or mapping where a number was expected) is indistinguishable from
 * an absent key and takes the default with no WARNING. Only a value that arrives as a
 * <em>number</em> and fails its range or well-formedness check is reported.
 *
 * <h2>The pitch band is a cross-field rule</h2>
 *
 * <p>{@code beam.glow.pitch-min-degrees} and {@code beam.glow.pitch-max-degrees} bound the downward
 * pitch range in which the flashlight switches to its glow variant. Each is read as an ordinary
 * finite number, but they are also checked as a pair: an inverted band (min greater than max) is not
 * a per-key mistake, so it cannot be fixed by resetting one key while keeping the other -- that would
 * silently pick a winner. Instead the whole band is refused with one WARNING naming both keys and
 * <em>both</em> values reset to their defaults, restoring a band that is known-good as a pair.
 *
 * @param updateTicks how often (in ticks) the active beam and its light block are recomputed; at least 1
 * @param smoothingTicks direct-beam damping window in ticks; at least 1
 * @param maxRangeDirect hard cap on direct-beam reach in blocks; at least 1
 * @param maxRangeGlow hard cap on glow-beam reach in blocks; at least 1
 * @param pitchMinDegrees lower bound of the glow-variant pitch band, in degrees
 * @param pitchMaxDegrees upper bound of the glow-variant pitch band, in degrees; at least the min
 * @param spawnSuppress master switch for real, spawn-suppressing light
 * @param maxDurability the flashlight's durability bar length; at least 2
 * @param shaftStart how far (in blocks) from the eye the visible particle shaft begins, so it does
 *     not fill the holder's own view; from 0 to 64
 * @param shaftSpacing blocks between visible shaft particles -- larger is sparser and less
 *     view-blocking; from 0.25 to 16
 * @param shaftDustSize scale of the fuel-coloured DUST shaft particle on Java; from 0.1 to 4.0
 */
public record BeamSettings(
        int updateTicks,
        int smoothingTicks,
        int maxRangeDirect,
        int maxRangeGlow,
        double pitchMinDegrees,
        double pitchMaxDegrees,
        boolean spawnSuppress,
        int maxDurability,
        double shaftStart,
        double shaftSpacing,
        double shaftDustSize) {

    private static final BeamSettings DEFAULTS =
            new BeamSettings(1, 3, 24, 6, 15.0, 45.0, true, 100, 1.5, 1.25, 0.9);

    /** The shipped defaults, matching the comments in {@code config.yml}. */
    public static BeamSettings defaults() {
        return DEFAULTS;
    }

    /**
     * Reads and validates the beam-shaping subtrees from the plugin's root config section.
     *
     * <p>Never throws for a bad config <em>value</em>. A null {@code root} or {@code logger} is a
     * different thing -- a wiring mistake in the plugin's own code, not an operator's typo -- and
     * fails fast with {@link NullPointerException}.
     *
     * @param root the root section, typically the plugin's {@code FileConfiguration}; must not be
     *     null. An absent subtree is not an error: dotted paths resolve through missing sections, so
     *     every key simply takes its default.
     * @param logger where WARNINGs about invalid values are written; must not be null
     */
    public static BeamSettings from(ConfigurationSection root, Logger logger) {
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(logger, "logger");

        int updateTicks = wholeNumberInRange(
                root, "beam.update-ticks", 1, Integer.MAX_VALUE, DEFAULTS.updateTicks(), logger);
        int smoothingTicks = wholeNumberInRange(
                root, "beam.smoothing-ticks", 1, Integer.MAX_VALUE, DEFAULTS.smoothingTicks(), logger);
        int maxRangeDirect = wholeNumberInRange(
                root, "beam.max-range.direct", 1, Integer.MAX_VALUE, DEFAULTS.maxRangeDirect(), logger);
        int maxRangeGlow = wholeNumberInRange(
                root, "beam.max-range.glow", 1, Integer.MAX_VALUE, DEFAULTS.maxRangeGlow(), logger);

        double pitchMin = finiteReal(
                root, "beam.glow.pitch-min-degrees", DEFAULTS.pitchMinDegrees(), logger);
        double pitchMax = finiteReal(
                root, "beam.glow.pitch-max-degrees", DEFAULTS.pitchMaxDegrees(), logger);
        if (pitchMin > pitchMax) {
            logger.warning("beam.glow.pitch-min-degrees (" + pitchMin
                    + ") must be less than or equal to beam.glow.pitch-max-degrees (" + pitchMax
                    + "); resetting both to the defaults " + DEFAULTS.pitchMinDegrees() + " and "
                    + DEFAULTS.pitchMaxDegrees() + ".");
            pitchMin = DEFAULTS.pitchMinDegrees();
            pitchMax = DEFAULTS.pitchMaxDegrees();
        }

        boolean spawnSuppress = root.getBoolean("light.spawn-suppress", DEFAULTS.spawnSuppress());

        int maxDurability = wholeNumberInRange(
                root, "item.max-durability", 2, Integer.MAX_VALUE, DEFAULTS.maxDurability(), logger);

        double shaftStart = finiteRealInRange(
                root, "beam.shaft.start", 0.0, 64.0, DEFAULTS.shaftStart(), logger);
        double shaftSpacing = finiteRealInRange(
                root, "beam.shaft.spacing", 0.25, 16.0, DEFAULTS.shaftSpacing(), logger);
        double shaftDustSize = finiteRealInRange(
                root, "beam.shaft.dust-size", 0.1, 4.0, DEFAULTS.shaftDustSize(), logger);

        return new BeamSettings(
                updateTicks, smoothingTicks, maxRangeDirect, maxRangeGlow,
                pitchMin, pitchMax, spawnSuppress, maxDurability,
                shaftStart, shaftSpacing, shaftDustSize);
    }

    /**
     * Reads an int key with both bounds inclusive, reporting the value the operator actually wrote.
     *
     * <p>The same raw-object read as {@code FuelProfiles}/{@code ChargeSettings}: {@link
     * ConfigurationSection#getInt} is avoided because it funnels every {@code Number} through {@code
     * intValue()}, which truncates a fraction and <em>wraps</em> an out-of-range magnitude, so a
     * range check downstream would only ever see a value the operator never typed. {@code
     * doubleValue()} is exact for every int-range integer and does not wrap, so an out-of-range
     * magnitude stays out of range and an unrepresentable one (a {@code BigInteger}) becomes infinite
     * rather than a plausible small int. A wrong-typed value is silently the default.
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
     * Reads a double key, rejecting only non-finite values, and reporting the operator's own value.
     *
     * <p>Reads the raw object rather than {@link ConfigurationSection#getDouble} for the same reason
     * the int reader does: {@code getDouble} funnels every {@code Number} through {@code
     * doubleValue()}, so an integer literal too large for a {@code double} arrives as {@code
     * Infinity} and the WARNING then names a value the operator's file does not contain. A
     * wrong-typed value is silently the default; a value that arrives as a number but is not finite
     * ({@code .inf}, {@code .nan}, or an overflowing literal) warns and falls back. No finite value
     * is refused here -- the only cross-value rule is the min/max band check in {@link #from}.
     */
    private static double finiteReal(
            ConfigurationSection root, String key, double fallback, Logger logger) {
        Object raw = root.get(key, null);
        if (!(raw instanceof Number number)) {
            return fallback; // absent, nested under a scalar, or wrong-typed: silently the default
        }
        double value = number.doubleValue();
        if (!Double.isFinite(value)) {
            warn(key, raw, "a finite number", fallback, logger);
            return fallback;
        }
        return value;
    }

    /**
     * Reads a double key with both bounds inclusive, reporting the operator's own value. Shares the
     * raw-object read and wrong-typed-is-silent policy of {@link #finiteReal}; a finite number outside
     * {@code [minimum, maximum]} warns and falls back.
     */
    private static double finiteRealInRange(
            ConfigurationSection root, String key, double minimum, double maximum, double fallback,
            Logger logger) {
        Object raw = root.get(key, null);
        if (!(raw instanceof Number number)) {
            return fallback; // absent, nested under a scalar, or wrong-typed: silently the default
        }
        double value = number.doubleValue();
        if (!Double.isFinite(value) || value < minimum || value > maximum) {
            warn(key, raw, "a number from " + minimum + " to " + maximum, fallback, logger);
            return fallback;
        }
        return value;
    }

    private static void warn(
            String key, Object value, String requirement, Object fallback, Logger logger) {
        logger.warning(key + " is " + value + " but must be " + requirement
                + "; falling back to " + fallback + ".");
    }
}
