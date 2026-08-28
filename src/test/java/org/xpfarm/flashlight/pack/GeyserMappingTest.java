/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.xpfarm.flashlight.item.Keys;
import org.yaml.snakeyaml.Yaml;

/**
 * Pins {@code geyser/flashlight.json}, the Geyser custom-item mapping that gives the Flashlight a
 * Bedrock appearance, against the values Geyser and {@link Keys} both require.
 *
 * <p>The base item remapped is {@code minecraft:carrot_on_a_stick} -- the same vanilla item the
 * plugin builds the Flashlight from on the Java side -- so a Bedrock player sees the custom model
 * instead of a carrot on a stick.
 */
final class GeyserMappingTest {

    private static final Path MAPPING_FILE =
            Path.of("src", "main", "resources", "geyser", "flashlight.json");

    private static Map<String, Object> mapping() throws IOException {
        try (InputStream in = Files.newInputStream(MAPPING_FILE)) {
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = (Map<String, Object>) new Yaml().load(in);
            return parsed;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> firstBaseItemEntry(Map<String, Object> parsed) {
        Map<String, Object> items = (Map<String, Object>) parsed.get("items");
        assertNotNull(items, "mapping must declare an \"items\" object");
        List<Object> entries = (List<Object>) items.get("minecraft:carrot_on_a_stick");
        assertNotNull(entries, "mapping must remap minecraft:carrot_on_a_stick");
        assertFalse(entries.isEmpty());
        return (Map<String, Object>) entries.get(0);
    }

    @Test
    void mappingParsesWithFormatVersion2() throws IOException {
        Map<String, Object> parsed = mapping();
        // v1 custom mappings are deprecated by Geyser; this pack must use v2.
        assertEquals(2, parsed.get("format_version"));
    }

    @Test
    void modelMatchesTheItemModelKeyFlashlightItemSets() throws IOException {
        Map<String, Object> entry = firstBaseItemEntry(mapping());

        // Keys.ITEM_MODEL_KEY is a public constant and NamespacedKey#toString() is plain regex
        // validation with no CraftBukkit dependency, so it is safe and meaningful to read directly
        // from a plain JUnit test (no running server required).
        assertEquals(Keys.ITEM_MODEL_KEY.toString(), entry.get("model"));
        // Spelled out too, so a future accidental change to both sides together still fails loud.
        assertEquals("flashlight:flashlight", entry.get("model"));
    }

    @Test
    void iconMatchesTheItemModelName() throws IOException {
        Map<String, Object> entry = firstBaseItemEntry(mapping());

        @SuppressWarnings("unchecked")
        Map<String, Object> bedrockOptions = (Map<String, Object>) entry.get("bedrock_options");
        assertNotNull(bedrockOptions, "mapping entry must declare bedrock_options");
        // The icon short-name is the model key's value part; it must line up with the Bedrock
        // item_texture.json entry (checked exhaustively in BedrockNameContractTest).
        assertEquals("flashlight", bedrockOptions.get("icon"));
    }

    @Test
    void displayHandheldIsTrue() throws IOException {
        Map<String, Object> entry = firstBaseItemEntry(mapping());

        @SuppressWarnings("unchecked")
        Map<String, Object> bedrockOptions = (Map<String, Object>) entry.get("bedrock_options");
        assertNotNull(bedrockOptions, "mapping entry must declare bedrock_options");

        // Without this, the flashlight renders flat in a Bedrock player's hand instead of held at
        // an angle like a tool.
        assertEquals(Boolean.TRUE, bedrockOptions.get("display_handheld"));
    }

    @Test
    void bedrockIdentifierIsNotInTheMinecraftNamespace() throws IOException {
        Map<String, Object> entry = firstBaseItemEntry(mapping());
        String bedrockIdentifier = (String) entry.get("bedrock_identifier");
        assertNotNull(bedrockIdentifier);

        // Geyser forbids custom items from claiming the minecraft: namespace, which is reserved
        // for vanilla Bedrock items.
        assertFalse(bedrockIdentifier.startsWith("minecraft:"),
                "bedrock_identifier must not be in the minecraft namespace: " + bedrockIdentifier);
        assertTrue(bedrockIdentifier.startsWith("flashlight:"),
                "bedrock_identifier must be in the flashlight namespace: " + bedrockIdentifier);
    }
}
