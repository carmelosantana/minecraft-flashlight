/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.light;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Unit tests for {@link LightPositionStore}: the flat-file persistence backing the startup sweep.
 * File I/O runs headless against a {@link TempDir}; no server.
 */
final class LightPositionStoreTest {

    @Test
    void saveThenLoadRoundTripsMultipleOwners(@TempDir Path dir) {
        Path file = dir.resolve("lights.yml");
        LightPositionStore store = new LightPositionStore(file);

        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Map<UUID, BlockKey> positions = new HashMap<>();
        positions.put(a, new BlockKey("world", 1, 2, 3));
        positions.put(b, new BlockKey("my,weird,world", -4, 5, -6));

        store.save(positions);
        assertEquals(positions, store.load());
    }

    @Test
    void loadOfAMissingFileIsEmpty(@TempDir Path dir) {
        LightPositionStore store = new LightPositionStore(dir.resolve("absent.yml"));
        assertTrue(store.load().isEmpty());
    }

    @Test
    void loadOfACorruptFileIsEmptyAndDoesNotThrow(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("corrupt.yml");
        Files.writeString(file, "this: is: not: valid: yaml: [unterminated",
                StandardCharsets.UTF_8);
        LightPositionStore store = new LightPositionStore(file);
        assertTrue(store.load().isEmpty());
    }

    @Test
    void loadSkipsAnEntryWithAnUnparseableUuid(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("mixed.yml");
        UUID good = UUID.randomUUID();
        Files.writeString(file,
                "not-a-uuid: world,1,2,3\n"
                        + good + ": world,4,5,6\n",
                StandardCharsets.UTF_8);
        LightPositionStore store = new LightPositionStore(file);

        Map<UUID, BlockKey> loaded = store.load();
        assertEquals(1, loaded.size());
        assertEquals(new BlockKey("world", 4, 5, 6), loaded.get(good));
    }

    @Test
    void loadSkipsAnEntryWithAnUnparseableBlockKey(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("mixed2.yml");
        UUID bad = UUID.randomUUID();
        UUID good = UUID.randomUUID();
        Files.writeString(file,
                bad + ": not-a-block-key\n"
                        + good + ": world,7,8,9\n",
                StandardCharsets.UTF_8);
        LightPositionStore store = new LightPositionStore(file);

        Map<UUID, BlockKey> loaded = store.load();
        assertEquals(1, loaded.size());
        assertEquals(new BlockKey("world", 7, 8, 9), loaded.get(good));
    }

    @Test
    void saveOverwritesPreviousContent(@TempDir Path dir) {
        Path file = dir.resolve("lights.yml");
        LightPositionStore store = new LightPositionStore(file);
        UUID a = UUID.randomUUID();

        store.save(Map.of(a, new BlockKey("world", 1, 1, 1)));
        store.save(Map.of(a, new BlockKey("world", 2, 2, 2)));

        Map<UUID, BlockKey> loaded = store.load();
        assertEquals(1, loaded.size());
        assertEquals(new BlockKey("world", 2, 2, 2), loaded.get(a));
    }

    @Test
    void saveOfAnEmptyMapLoadsEmpty(@TempDir Path dir) {
        Path file = dir.resolve("lights.yml");
        LightPositionStore store = new LightPositionStore(file);
        store.save(Map.of());
        assertTrue(store.load().isEmpty());
    }

    @Test
    void clearDeletesTheFile(@TempDir Path dir) {
        Path file = dir.resolve("lights.yml");
        LightPositionStore store = new LightPositionStore(file);
        store.save(Map.of(UUID.randomUUID(), new BlockKey("world", 1, 2, 3)));
        assertTrue(Files.exists(file));

        store.clear();
        assertFalse(Files.exists(file));
        assertTrue(store.load().isEmpty());
    }

    @Test
    void clearIsANoOpWhenTheFileIsAbsent(@TempDir Path dir) {
        LightPositionStore store = new LightPositionStore(dir.resolve("absent.yml"));
        store.clear(); // must not throw
    }
}
