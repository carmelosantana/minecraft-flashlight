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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Flat-file persistence of the current owner&rarr;light-cell set, backing the fail-closed
 * <strong>startup sweep</strong>.
 *
 * <p>Flashlight's {@code minecraft:light} blocks are transient and invisible: a hard crash (no clean
 * {@code onDisable}) would leave them orphaned in the world with nothing to reveal them. So the live
 * {@link PlacedLightIndex} is mirrored to disk here; on the next start the plugin loads this file,
 * clears every recorded cell, then deletes the file. Only {@link YamlConfiguration} file I/O — no
 * server types — so it is headless-testable against a {@code @TempDir}.
 *
 * <p>Tolerant by design: a missing file, a corrupt file, or an individual entry whose UUID or
 * {@link BlockKey} does not parse never throws — {@link #load()} degrades to an empty (or partial)
 * map so a bad file can never abort startup, matching the fail-closed convention.
 *
 * <p>Not thread-safe: called on the server main thread during enable/disable.
 */
public final class LightPositionStore {

    private final Path file;

    /**
     * @param file the YAML file to persist to (its parent directories are created on save)
     * @throws NullPointerException if {@code file} is {@code null}
     */
    public LightPositionStore(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    /**
     * Overwrites the file with {@code positions} as a small YAML map of owner-UUID string to
     * {@link BlockKey#format()} string. Best-effort: an I/O failure is swallowed (the sweep is a
     * safety net, not a correctness requirement) so a full disk can never crash a disable.
     *
     * @param positions the owner&rarr;cell mapping to persist
     */
    public void save(Map<UUID, BlockKey> positions) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, BlockKey> entry : positions.entrySet()) {
            yaml.set(entry.getKey().toString(), entry.getValue().format());
        }
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            yaml.save(file.toFile());
        } catch (IOException | RuntimeException failed) {
            // Best-effort: a missed save only means the next start skips the sweep for these cells.
        }
    }

    /**
     * Loads the persisted owner&rarr;cell mapping. A missing or corrupt file yields an empty map;
     * an entry whose UUID or {@link BlockKey} does not parse is skipped rather than fatal. Never
     * throws.
     *
     * @return the parsed owner&rarr;cell mapping, possibly empty
     */
    public Map<UUID, BlockKey> load() {
        Map<UUID, BlockKey> result = new HashMap<>();
        File onDisk = file.toFile();
        if (!onDisk.isFile()) {
            return result;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(onDisk);
        } catch (IOException | InvalidConfigurationException | RuntimeException corrupt) {
            return result;
        }
        for (String ownerKey : yaml.getKeys(false)) {
            UUID owner = parseUuid(ownerKey);
            if (owner == null) {
                continue;
            }
            String formatted = yaml.getString(ownerKey);
            if (formatted == null) {
                continue;
            }
            Optional<BlockKey> cell = BlockKey.parse(formatted);
            if (cell.isEmpty()) {
                continue;
            }
            result.put(owner, cell.get());
        }
        return result;
    }

    /**
     * Deletes the file; a no-op if it is absent. Called after a successful sweep. Never throws.
     */
    public void clear() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException | RuntimeException failed) {
            // Best-effort: a leftover file is re-swept (and re-cleared) on the following start.
        }
    }

    /** Parses a UUID, returning {@code null} instead of throwing on a malformed key. */
    private static UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException notAUuid) {
            return null;
        }
    }
}
