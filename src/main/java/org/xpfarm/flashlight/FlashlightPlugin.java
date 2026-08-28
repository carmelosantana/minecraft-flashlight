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

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.xpfarm.flashlight.command.FlashlightCommand;
import org.xpfarm.flashlight.config.FlashlightConfig;
import org.xpfarm.flashlight.delivery.BedrockDetector;
import org.xpfarm.flashlight.delivery.ResourcePackDeliveryListener;
import org.xpfarm.flashlight.geyser.GeyserAssetInstaller;
import org.xpfarm.flashlight.item.FlashlightItem;
import org.xpfarm.flashlight.item.FlashlightRecipes;
import org.xpfarm.flashlight.light.BeamEngine;
import org.xpfarm.flashlight.light.LightPositionStore;
import org.xpfarm.flashlight.light.PlacedLightIndex;
import org.xpfarm.flashlight.listener.CleanupListeners;
import org.xpfarm.flashlight.listener.FlashlightInteractListener;
import org.xpfarm.flashlight.listener.InteractDebounce;
import org.xpfarm.flashlight.listener.RefuelListener;

/**
 * Plugin entry point. Wires the config, item/recipe, beam engine, listeners, Geyser asset installer,
 * and resource-pack delivery pieces built by earlier tasks into the Paper plugin lifecycle, and
 * registers {@code /flashlight}.
 *
 * <p>This is the live-server integration shell (gate 7a): the wiring itself carries no unit tests
 * because every collaborator below reaches into a running server, so the lifecycle order and the
 * fail-closed light cleanup are verified on a real server rather than in JUnit. Each collaborator is
 * already thin and independently unit-tested where it can run headless.
 *
 * <h2>Why {@link #onLoad()} installs the Bedrock assets, and only {@link #onLoad()}</h2>
 *
 * <p>The Geyser asset installer must run in {@code onLoad}, not {@code onEnable}. Geyser reads its
 * {@code custom_mappings} directory during its own {@code onEnable}, so anything written from this
 * plugin's {@code onEnable} arrives one restart too late. Paper runs every plugin's {@code onLoad()}
 * before any plugin's {@code onEnable()}, which makes the ordering safe regardless of the order
 * plugins load in -- and is why {@code plugin.yml} declares no dependency on Geyser: a {@code
 * depend}/{@code softdepend} would only constrain <em>enable</em> order, the wrong phase.
 *
 * <h2>Fail-closed light lifecycle</h2>
 *
 * <p>{@code minecraft:light} blocks are transient and invisible, so a stranded one is invisible
 * litter. {@link #onEnable()} sweeps any orphan a prior hard crash left behind <em>before</em>
 * starting the engine, and {@link #onDisable()} stops the engine, which removes every tracked light
 * and clears the crash-recovery store -- a clean shutdown therefore leaves zero orphaned light.
 *
 * <h2>Listeners are rebuilt, never mutated, on reload</h2>
 *
 * <p>Every listener takes its config/collaborators as {@code final} fields, so a reload cannot mutate
 * one in place. {@link #reload()} unregisters each old instance with {@link HandlerList#unregisterAll}
 * and registers a fresh one; without the unregister a {@code /flashlight reload} would leave both the
 * old and new instances listening and double-fire every event.
 */
public final class FlashlightPlugin extends JavaPlugin {

    /**
     * Filename of the crash-recovery store under this plugin's data folder. Mirrors the live placed
     * light so {@link #onEnable()} can sweep orphans a hard crash left behind.
     */
    private static final String LIGHT_STORE_FILENAME = "light-positions.yml";

    /**
     * Ignore window for the Bedrock double-fire guard: Geyser fires {@code RIGHT_CLICK} twice for a
     * single Bedrock tap, so a second interact within this span of the last accepted one is dropped.
     */
    private static final long INTERACT_DEBOUNCE_WINDOW_NANOS = TimeUnit.MILLISECONDS.toNanos(200);

    private FlashlightConfig config;

    private PlacedLightIndex lightIndex;
    private LightPositionStore lightStore;
    private BeamEngine beamEngine;

    private FlashlightInteractListener interactListener;
    private RefuelListener refuelListener;
    private CleanupListeners cleanupListeners;
    private ResourcePackDeliveryListener packDeliveryListener;

    @Override
    public void onLoad() {
        saveDefaultConfig();
        config = FlashlightConfig.from(getConfig(), getLogger());
        FlashlightItem.setMaxDurability(config.beam().maxDurability());

        if (config.geyserInstallAssets()) {
            Path pluginsDirectory = getDataFolder().toPath().getParent();
            GeyserAssetInstaller.install(pluginsDirectory, getPluginMeta().getVersion(), getLogger());
        }
    }

    @Override
    public void onEnable() {
        // Fresh light index/store/engine, then sweep any orphan a prior hard crash left behind
        // BEFORE the engine starts placing new light.
        rebuildBeamEngine();
        beamEngine.sweepOrphansOnEnable(lightStore);

        applyRecipeRegistration();
        beamEngine.start(this, config, lightIndex, lightStore);
        rebuildListeners();
        FlashlightCommand.register(this, "flashlight");

        // Deliberately here and not in onLoad, where the assets are installed. Geyser writes and
        // upgrades its own config.yml during its enable, so reading it from onLoad races that and
        // warns spuriously on a fresh volume. See GeyserAssetInstaller#verifyCustomContentEnabled.
        if (config.geyserInstallAssets()) {
            GeyserAssetInstaller.verifyCustomContentEnabled(
                    getDataFolder().toPath().getParent(), getLogger());
        }

        getLogger().info("Flashlight enabled.");
    }

    @Override
    public void onDisable() {
        // Fail-closed: stop() cancels the tick, removes ALL tracked light from the world, and clears
        // the crash-recovery store, so a clean shutdown leaves zero orphaned light blocks.
        if (beamEngine != null) {
            beamEngine.stop();
        }
        // Unregister so a reload (disable followed by enable) never leaves a duplicate registration
        // under the same recipe key.
        FlashlightRecipes.unregister(this);
    }

    /**
     * Re-reads {@code config.yml} and rebuilds everything that depends on it: the item's max
     * durability, the recipe registration, the beam engine (fresh index/store/engine), and every
     * listener. Called by {@code /flashlight reload}.
     *
     * <p>The beam engine is stopped before it is rebuilt, which removes every currently placed light
     * and clears the store; the fresh engine re-places light for any player still holding an ON
     * flashlight on its next tick. Listeners are rebuilt rather than mutated because their config
     * fields are {@code final} (see the class javadoc).
     *
     * <p>Never throws on a malformed config: {@link FlashlightConfig#from} degrades invalid values to
     * safe defaults and logs a WARNING rather than throwing.
     */
    public void reload() {
        reloadConfig();
        config = FlashlightConfig.from(getConfig(), getLogger());
        FlashlightItem.setMaxDurability(config.beam().maxDurability());
        applyRecipeRegistration();

        // Stop clears all current light and the store, then a fresh engine takes over.
        if (beamEngine != null) {
            beamEngine.stop();
        }
        rebuildBeamEngine();
        beamEngine.start(this, config, lightIndex, lightStore);
        rebuildListeners();
    }

    /** The current validated config snapshot; the live roster {@code /flashlight} reads per invocation. */
    public FlashlightConfig getFlashlightConfig() {
        return config;
    }

    private void applyRecipeRegistration() {
        // recipe.enabled has no FlashlightConfig accessor (it gates only registration, nothing reads
        // it at runtime), so it is read straight from the live config here.
        if (getConfig().getBoolean("recipe.enabled", true)) {
            FlashlightRecipes.register(this);
        } else {
            FlashlightRecipes.unregister(this);
        }
    }

    /** Builds a fresh light index, crash-recovery store, and (unstarted) beam engine. */
    private void rebuildBeamEngine() {
        lightIndex = new PlacedLightIndex();
        lightStore = new LightPositionStore(getDataFolder().toPath().resolve(LIGHT_STORE_FILENAME));
        beamEngine = new BeamEngine();
    }

    /**
     * (Re)builds and registers every listener against the current {@link #config} and
     * {@link #beamEngine}, unregistering any previous instance of each first. A fresh instance is
     * built each call rather than mutated, because every listener's config/collaborators are
     * {@code final} fields set at construction.
     */
    private void rebuildListeners() {
        if (interactListener != null) {
            HandlerList.unregisterAll(interactListener);
        }
        interactListener = new FlashlightInteractListener(
                new InteractDebounce(INTERACT_DEBOUNCE_WINDOW_NANOS), beamEngine);
        getServer().getPluginManager().registerEvents(interactListener, this);

        if (refuelListener != null) {
            HandlerList.unregisterAll(refuelListener);
        }
        refuelListener = new RefuelListener(config);
        getServer().getPluginManager().registerEvents(refuelListener, this);

        if (cleanupListeners != null) {
            HandlerList.unregisterAll(cleanupListeners);
        }
        cleanupListeners = new CleanupListeners(beamEngine);
        getServer().getPluginManager().registerEvents(cleanupListeners, this);

        if (packDeliveryListener != null) {
            HandlerList.unregisterAll(packDeliveryListener);
        }
        packDeliveryListener = new ResourcePackDeliveryListener(
                config, BedrockDetector.create(getLogger()), getLogger());
        getServer().getPluginManager().registerEvents(packDeliveryListener, this);
    }
}
