/*
 * Flashlight - craftable copper flashlight that emits real directional light.
 * Copyright (C) 2026 Carmelo Santana
 *
 * This program is free software: you can redistribute it and/or modify it under the
 * terms of the GNU Affero General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later version.
 * See the LICENSE file at the project root for the full license text.
 */
package org.xpfarm.flashlight.command;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.xpfarm.flashlight.FlashlightPlugin;
import org.xpfarm.flashlight.fuel.FuelProfile;
import org.xpfarm.flashlight.item.FlashlightItem;
import org.xpfarm.flashlight.item.FlashlightState;
import org.xpfarm.flashlight.item.ItemRegistry;
import org.xpfarm.flashlight.item.Keys;

/**
 * The Bukkit-facing half of {@code /flashlight}: a thin dispatcher over {@link
 * FlashlightCommandParser}.
 *
 * <p>Every decision about <em>what</em> the command means is already made by {@link
 * FlashlightCommandParser#parse(String[], Set)} before this class sees it. What is left here --
 * permission checks, resolving a target name to an online {@link Player}, mutating a held item,
 * sending messages -- all requires a live {@link CommandSender}/{@link Player}/server and is not
 * unit-tested, per the task brief's testing constraints (no MockBukkit, no constructing {@code
 * Player} or {@code CommandSender}); it is verified at gate 7a on a real server. Every branch below
 * ends in a message to {@code sender}: no failure path is silent, and none lets an exception escape
 * as a stack trace in chat.
 *
 * <p>All three action subcommands ({@code give}, {@code refuel}, {@code reload}) are admin/testing
 * tools and gate on {@code flashlight.admin} (default op), per the design spec §8. An {@link
 * CommandRequest.Unknown} is a parse error and simply echoes its own player-facing reason.
 */
public final class FlashlightCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERMISSION = "flashlight.admin";
    private static final List<String> SUBCOMMANDS = List.of("give", "refuel", "reload");

    private final FlashlightPlugin plugin;

    public FlashlightCommand(FlashlightPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin must not be null");
    }

    /** Registers this instance as both the executor and the tab completer for {@code commandName}. */
    public static void register(FlashlightPlugin plugin, String commandName) {
        PluginCommand command = plugin.getCommand(commandName);
        if (command == null) {
            // plugin.yml declares this command; a null PluginCommand here would mean the
            // descriptor and the running server disagree, which PluginDescriptorTest guards
            // against at gate 6. Logging rather than throwing keeps startup from failing over a
            // command that, per that test, cannot actually be missing.
            plugin.getLogger().warning("Command '" + commandName + "' is not registered in "
                    + "plugin.yml; /" + commandName + " will not respond.");
            return;
        }
        FlashlightCommand executor = new FlashlightCommand(plugin);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // The fuel id set the parser validates against comes from the plugin's LIVE config, looked up
        // per invocation so a /flashlight reload is reflected without re-registering the command.
        CommandRequest request = FlashlightCommandParser.parse(args, fuelIds());
        if (request instanceof CommandRequest.Give give) {
            handleGive(sender, give);
        } else if (request instanceof CommandRequest.Refuel refuel) {
            handleRefuel(sender, refuel);
        } else if (request instanceof CommandRequest.Reload) {
            handleReload(sender);
        } else if (request instanceof CommandRequest.Unknown unknown) {
            sender.sendMessage(error(unknown.reason()));
        }
        return true;
    }

    private void handleGive(CommandSender sender, CommandRequest.Give give) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(noPermission());
            return;
        }

        Player target;
        if (!give.target().isEmpty()) {
            Player online = Bukkit.getPlayerExact(give.target());
            if (online == null) {
                sender.sendMessage(error("Player '" + give.target() + "' is not online."));
                return;
            }
            target = online;
        } else if (sender instanceof Player senderPlayer) {
            target = senderPlayer;
        } else {
            sender.sendMessage(error(
                    "Console must specify a player: /flashlight give <player>"));
            return;
        }

        ItemStack item = ItemRegistry.create(Keys.ID).orElse(null);
        if (item == null) {
            // Keys.ID is always registered in ItemRegistry, so this is unreachable in practice;
            // kept as a defensive, clearly-worded failure rather than an NPE if that ever changes.
            sender.sendMessage(error("The flashlight item is not available."));
            return;
        }

        Map<Integer, ItemStack> leftover = target.getInventory().addItem(item);
        boolean droppedAny = !leftover.isEmpty();
        if (droppedAny) {
            for (ItemStack remaining : leftover.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), remaining);
            }
            sender.sendMessage(warning(target.getName() + "'s inventory is full; the flashlight was "
                    + "dropped at their location instead."));
        } else {
            sender.sendMessage(success("Gave a Flashlight to " + target.getName() + "."));
        }
        if (!target.equals(sender)) {
            if (droppedAny) {
                target.sendMessage(warning("Your inventory is full; a Flashlight was dropped at "
                        + "your location instead."));
            } else {
                target.sendMessage(success("You received a Flashlight."));
            }
        }
    }

    private void handleRefuel(CommandSender sender, CommandRequest.Refuel refuel) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(noPermission());
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(error("Only a player can refuel a held Flashlight."));
            return;
        }

        ItemStack held = player.getInventory().getItemInMainHand();
        if (!FlashlightItem.isFlashlight(held)) {
            sender.sendMessage(error("Hold a Flashlight in your main hand to refuel it."));
            return;
        }

        FuelProfile fuel = plugin.getFlashlightConfig().fuels().byId(refuel.fuelId()).orElse(null);
        if (fuel == null) {
            // FlashlightCommandParser already validates the fuel id against the live roster before
            // this is reached; this is the honest, unreachable default rather than an NPE.
            sender.sendMessage(error("Unknown fuel '" + refuel.fuelId() + "'."));
            return;
        }

        FlashlightState refuelled = FlashlightItem.readState(held).refuelled(fuel);
        FlashlightItem.writeState(held, refuelled);
        FlashlightItem.applyDurabilityBar(held, refuelled);
        sender.sendMessage(success("Refuelled your Flashlight with " + fuel.id() + "."));
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage(noPermission());
            return;
        }
        // Full reload: rebuilds the config the command reads, the item durability, the recipe, the
        // beam engine, and every listener -- not just reloadConfig(). The live fuel roster this
        // command tab-completes and validates against is therefore refreshed too.
        plugin.reload();
        sender.sendMessage(success("Flashlight configuration reloaded."));
    }

    /** The live fuel-id roster, from the plugin's current config, refreshed by {@code reload}. */
    private Set<String> fuelIds() {
        return plugin.getFlashlightConfig().fuels().profiles().keySet();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 0) {
            return List.of();
        }
        if (args.length == 1) {
            return matchingPrefix(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("give")) {
                return matchingPrefix(
                        Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
            }
            if (args[0].equalsIgnoreCase("refuel")) {
                return matchingPrefix(List.copyOf(fuelIds()), args[1]);
            }
        }
        return List.of();
    }

    private static List<String> matchingPrefix(List<String> options, String prefix) {
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(lowerPrefix))
                .sorted()
                .toList();
    }

    private static Component noPermission() {
        return error("You do not have permission to do that.");
    }

    private static Component error(String message) {
        return Component.text(message, NamedTextColor.RED);
    }

    private static Component warning(String message) {
        return Component.text(message, NamedTextColor.YELLOW);
    }

    private static Component success(String message) {
        return Component.text(message, NamedTextColor.GREEN);
    }
}
