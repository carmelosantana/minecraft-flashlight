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
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Pins the Java resource pack's manifest, item definition, model, and language file against the
 * exact values the brief and {@link org.xpfarm.flashlight.item.Keys} require.
 *
 * <h2>Why this exists</h2>
 *
 * <p>Maven copies everything under {@code pack/} into the JAR verbatim ({@code filtering=false} in
 * the POM, deliberately, so PNGs are not corrupted). Nothing in the build ever parses these files.
 * A typo here -- a wrong {@code min_format}, a model key that no longer matches {@link
 * org.xpfarm.flashlight.item.Keys#ITEM_MODEL_KEY}, a stale {@code supported_formats} key copied
 * from pre-1.21.9 documentation -- would surface only as a missing texture or an ignored resource
 * pack on a real client. These tests read the real shipped files, not fixtures, so they catch that
 * here instead.
 *
 * <h2>Why SnakeYAML for JSON</h2>
 *
 * <p>JSON is a syntactic subset of YAML, so {@code new Yaml().load(json)} parses these {@code
 * .json} files correctly. SnakeYAML is already on the test classpath transitively via {@code
 * paper-api}; this avoids adding Jackson or Gson as a new Maven dependency, which the task brief
 * forbids.
 */
final class PackManifestTest {

    private static final Path PACK_ROOT = Path.of("src", "main", "resources", "pack");
    private static final Path ASSETS_ROOT = PACK_ROOT.resolve("assets").resolve("flashlight");

    private static Map<String, Object> parseJson(Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            Object loaded = new Yaml().load(in);
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) loaded;
            return map;
        }
    }

    @Test
    void packMcmetaParsesAndDeclaresTheMinecraft26FormatRange() throws IOException {
        Map<String, Object> parsed = parseJson(PACK_ROOT.resolve("pack.mcmeta"));

        @SuppressWarnings("unchecked")
        Map<String, Object> pack = (Map<String, Object>) parsed.get("pack");
        assertNotNull(pack, "pack.mcmeta must have a top-level \"pack\" object");

        // 84 is the resource pack format for Minecraft 26.1.x, matching the Paper version pinned
        // in pom.xml (26.1.2 build 74).
        assertEquals(84, pack.get("min_format"), "min_format must be 84 for Minecraft 26.1.x");
        assertEquals(84, pack.get("max_format"), "max_format must be 84 for Minecraft 26.1.x");
    }

    @Test
    void packMcmetaDoesNotUseTheRemovedSupportedFormatsKey() throws IOException {
        Map<String, Object> parsed = parseJson(PACK_ROOT.resolve("pack.mcmeta"));

        @SuppressWarnings("unchecked")
        Map<String, Object> pack = (Map<String, Object>) parsed.get("pack");
        assertFalse(pack.containsKey("supported_formats"),
                "supported_formats was removed in 1.21.9; its presence means this file was "
                        + "written against outdated documentation");
    }

    @Test
    void itemDefinitionExistsAndPointsAtTheModel() throws IOException {
        Path itemDefinition = ASSETS_ROOT.resolve("items").resolve("flashlight.json");
        assertTrue(Files.exists(itemDefinition), "item definition is missing: " + itemDefinition);

        Map<String, Object> parsed = parseJson(itemDefinition);
        @SuppressWarnings("unchecked")
        Map<String, Object> model = (Map<String, Object>) parsed.get("model");
        assertNotNull(model, "item definition must declare a \"model\" object");
        assertEquals("flashlight:item/flashlight", model.get("model"));
    }

    @Test
    void itemModelExistsWithHandheldParentAndCorrectLayer0() throws IOException {
        Path modelFile = ASSETS_ROOT.resolve("models").resolve("item").resolve("flashlight.json");
        assertTrue(Files.exists(modelFile), "item model is missing: " + modelFile);

        Map<String, Object> parsed = parseJson(modelFile);
        // minecraft:item/handheld is what makes a held item render in the player's hand like a
        // tool/weapon instead of flat like minecraft:item/generic.
        assertEquals("minecraft:item/handheld", parsed.get("parent"));

        @SuppressWarnings("unchecked")
        Map<String, Object> textures = (Map<String, Object>) parsed.get("textures");
        assertNotNull(textures, "model must declare a \"textures\" object");
        assertEquals("flashlight:item/flashlight", textures.get("layer0"));
    }

    @Test
    void everyReferencedTextureResolvesToARealPng() throws IOException {
        Path modelFile = ASSETS_ROOT.resolve("models").resolve("item").resolve("flashlight.json");
        Map<String, Object> parsed = parseJson(modelFile);
        @SuppressWarnings("unchecked")
        Map<String, Object> textures = (Map<String, Object>) parsed.get("textures");

        for (Object textureRef : textures.values()) {
            Path png = resolveTexture((String) textureRef);
            assertTrue(Files.exists(png), "referenced texture does not exist on disk: " + png);
        }
    }

    /**
     * Resolves a {@code namespace:path} texture reference (e.g. {@code
     * flashlight:item/flashlight}) to the PNG file it names, following Minecraft's
     * resource-location convention of {@code assets/<namespace>/textures/<path>.png}.
     */
    private static Path resolveTexture(String reference) {
        int colon = reference.indexOf(':');
        String namespace = reference.substring(0, colon);
        String path = reference.substring(colon + 1);
        return PACK_ROOT.resolve("assets").resolve(namespace).resolve("textures")
                .resolve(path + ".png");
    }

    @Test
    void langFileExistsAndContainsTheExactKeysFlashlightItemUses() throws IOException {
        Path langFile = ASSETS_ROOT.resolve("lang").resolve("en_us.json");
        assertTrue(Files.exists(langFile), "lang file is missing: " + langFile);

        Map<String, Object> parsed = parseJson(langFile);

        // These two literals are pinned against org.xpfarm.flashlight.item.FlashlightItem, where
        // they are the exact first arguments passed to Component.translatable() for the item name
        // and its lore line respectively. FlashlightItem builds those Components privately, so
        // there is no public constant to read them from at test time; keep this file's keys and
        // FlashlightItem's Component.translatable() calls in sync by hand.
        assertEquals("Flashlight", parsed.get("item.flashlight.flashlight"),
                "lang file must translate the item name key to \"Flashlight\"");
        assertEquals("A craftable copper flashlight.",
                parsed.get("item.flashlight.flashlight.lore"),
                "lang file must translate the item lore key");
    }
}
