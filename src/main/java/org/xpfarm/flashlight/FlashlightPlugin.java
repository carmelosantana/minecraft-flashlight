/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight;

import org.bukkit.plugin.java.JavaPlugin;

/**
 * Plugin entry point.
 *
 * <p>Scaffold stub (gate 2). It writes the default configuration and reports its lifecycle so the
 * JAR is a valid, loadable Paper plugin; the flashlight item, beam engine, fuels, and Geyser/Bedrock
 * assets are implemented at gate 6 (minecraft-plugin-dev) per
 * {@code docs/superpowers/specs/2026-08-28-flashlight-design.md}.
 *
 * <p>Bedrock assets will be written in {@link #onLoad()} — before any plugin's {@code onEnable} — so
 * Geyser reads them regardless of load order (see {@code docs/PLUGIN_CHECKLIST.md} §1).
 */
public final class FlashlightPlugin extends JavaPlugin {

    @Override
    public void onLoad() {
        // Bedrock/Geyser asset installation lands here at gate 6, before Geyser's onEnable.
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getLogger().info("Flashlight enabled (scaffold); features are wired at gate 6.");
    }

    @Override
    public void onDisable() {
        // Fail-closed beam/light-block cleanup lands here at gate 6.
    }
}
