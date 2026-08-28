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

/**
 * An immutable, validated beam profile for one fuel.
 *
 * <p>A fuel is the material last loaded into a flashlight via the crafting-grid refuel; its profile
 * sets the beam's brightness, reach, runtime, and Java-only accent colour. Instances come only from
 * {@link FuelProfiles} (its built-in roster or a tolerant config read), so by the time one exists
 * every field has already passed range validation -- this record carries data, it does not police
 * it.
 *
 * @param id the canonical fuel id (e.g. {@code "coal"}); the key both {@link FuelProfiles#byId} and
 *     the config subtree use
 * @param lightLevel the emitted world light level, {@code 0..15}
 * @param reach the beam's maximum reach in blocks, {@code >= 1} (a per-fuel cap that may be shorter
 *     than the variant's {@code beam.max-range})
 * @param runtimeTicks how long a full load lasts, in ticks, {@code >= 1}
 * @param particleColor the beam-shaft accent as a packed {@code 0xRRGGBB} int; a Java-only hint
 *     (colored dust loses its colour on Bedrock, so the shaft uses {@code END_ROD} there)
 */
public record FuelProfile(
        String id, int lightLevel, int reach, int runtimeTicks, int particleColor) {
}
