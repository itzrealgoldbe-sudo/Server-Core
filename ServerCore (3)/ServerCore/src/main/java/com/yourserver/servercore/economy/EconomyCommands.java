package com.yourserver.servercore.economy;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Handles /balance, /pay, /baltop and /eco. */
public class EconomyCommands implements TabExecutor {

    private final ServerCore plugin;

    public EconomyCommands(ServerCore plugin) {
        this.plugin = plugin;
    }

    private Economy eco() {
        return plugin.economy();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "balance" -> balance(sender, args);
            case "pay" -> pay(sender, args);
            case "baltop" -> baltop(sender);
            case "eco" -> eco(sender, args);
            default -> { return false; }
        }
        return true;
    }

    private void balance(CommandSender sender, String[] args) {
        if (args.length >= 1 && sender.hasPermission("servercore.balance.others")) {
            OfflinePlayer target = find(args[0]);
            if (target == null) {
                Text.send(sender, "player-not-found", Text.ph("player", args[0]));
                return;
            }
            Text.send(sender, "balance-other", Text.ph("player", name(target)),
                    Text.ph("amount", Text.money(eco().balance(target.getUniqueId()))));
            return;
        }
        if (!(sender instanceof Player player)) {
            Text.send(sender, "players-only");
            return;
        }
        Text.send(player, "balance", Text.ph("amount", Text.money(eco().balance(player.getUniqueId()))));
    }

    private void pay(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            Text.send(sender, "players-only");
            return;
        }
        if (args.length < 2) {
            Text.send(player, "pay-usage");
            return;
        }
        OfflinePlayer target = find(args[0]);
        if (target == null) {
            Text.send(player, "player-not-found", Text.ph("player", args[0]));
            return;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            Text.send(player, "cannot-pay-self");
            return;
        }
        Double amount = Text.parseAmount(args[1]);
        if (amount == null) {
            Text.send(player, "invalid-amount");
            return;
        }
        if (!eco().withdraw(player.getUniqueId(), amount)) {
            Text.send(player, "not-enough-money", Text.ph("amount", Text.money(amount)));
            return;
        }
        eco().deposit(target.getUniqueId(), amount);
        Text.send(player, "paid", Text.ph("player", name(target)), Text.ph("amount", Text.money(amount)));
        Player online = target.getPlayer();
        if (online != null) {
            Text.send(online, "received-payment", Text.ph("player", player.getName()), Text.ph("amount", Text.money(amount)));
        }
    }

    private void baltop(CommandSender sender) {
        int size = plugin.getConfig().getInt("economy.baltop-size", 10);
        Text.send(sender, "baltop-header");
        int rank = 1;
        for (Map.Entry<UUID, Double> entry : eco().top(size)) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(entry.getKey());
            Text.send(sender, "baltop-entry", Text.ph("rank", rank++), Text.ph("player", name(op)),
                    Text.ph("amount", Text.money(entry.getValue())));
        }
    }

    private void eco(CommandSender sender, String[] args) {
        if (args.length < 3) {
            Text.send(sender, "eco-usage");
            return;
        }
        OfflinePlayer target = find(args[1]);
        if (target == null) {
            Text.send(sender, "player-not-found", Text.ph("player", args[1]));
            return;
        }
        Double amount;
        if (args[2].equals("0")) amount = 0.0;
        else amount = Text.parseAmount(args[2]);
        if (amount == null) {
            Text.send(sender, "invalid-amount");
            return;
        }
        UUID id = target.getUniqueId();
        eco().ensureAccount(id);
        String who = name(target);
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                eco().deposit(id, amount);
                Text.send(sender, "eco-give", Text.ph("player", who), Text.ph("amount", Text.money(amount)));
            }
            case "take" -> {
                eco().set(id, eco().balance(id) - amount);
                Text.send(sender, "eco-take", Text.ph("player", who), Text.ph("amount", Text.money(amount)));
            }
            case "set" -> {
                eco().set(id, amount);
                Text.send(sender, "eco-set", Text.ph("player", who), Text.ph("amount", Text.money(amount)));
            }
            default -> Text.send(sender, "eco-usage");
        }
    }

    /** Finds a player who has joined before (online or cached). */
    private OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null && (cached.hasPlayedBefore() || eco().hasAccount(cached.getUniqueId()))) return cached;
        return null;
    }

    private static String name(OfflinePlayer player) {
        String n = player.getName();
        return n == null ? player.getUniqueId().toString().substring(0, 8) : n;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("eco")) {
            if (args.length == 1) out.addAll(List.of("give", "take", "set"));
            else if (args.length == 2) Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if ((cmd.equals("pay") || cmd.equals("balance")) && args.length == 1) {
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
