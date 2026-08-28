/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.beam;

/**
 * The beam mode of a flashlight: a tightly focused {@link #DIRECT} spotlight or a soft {@link #GLOW}
 * pool around the holder.
 *
 * <p>Each constant's {@link #id()} string is persisted verbatim in the item's persistent data
 * container (Task 6), so those strings are a stability contract and must never change.
 */
public enum Variant {

    /** Focused directional spotlight (the safe default). */
    DIRECT("direct"),

    /** Soft glow pool around the holder. */
    GLOW("glow");

    private final String id;

    Variant(String id) {
        this.id = id;
    }

    /**
     * The stable persistence string for this variant.
     *
     * @return {@code "direct"} or {@code "glow"}
     */
    public String id() {
        return id;
    }

    /**
     * Resolves a persisted id back to its variant. Any unrecognized or {@code null} value falls back
     * to {@link #DIRECT}, the safe default. Matching is exact and case-sensitive.
     *
     * @param id a persisted variant id, or {@code null}
     * @return the matching variant, or {@link #DIRECT} when none matches
     */
    public static Variant fromId(String id) {
        if (id != null) {
            for (Variant variant : values()) {
                if (variant.id.equals(id)) {
                    return variant;
                }
            }
        }
        return DIRECT;
    }
}
