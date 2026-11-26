package com.yourserver.servercore.bounty;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** /bounty — put money on a player's head; whoever kills them collects it. */
public class BountyManager implements TabExecutor, Listener {

    private final ServerCore plugin;
    private final File file;
    private final Map<UUID, Double> bounties = new HashMap<>();
    private boolean dirty;

    public BountyManager(ServerCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bounties.yml");
    }

    public void load() {
        bounties.clear();
        ConfigurationSection s = YamlConfiguration.loadConfiguration(file).getConfigurationSection("bounties");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                bounties.put(UUID.fromString(k), s.getDouble(k));
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration y = new YamlConfiguration();
        bounties.forEach((k, v) -> y.set("bounties." + k, v));
        try {
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save bounties.yml: " + e.getMessage());
        }
    }

    public double bountyOn(UUID player) {
        return bounties.getOrDefault(player, 0.0);
    }

    // ---------------------------------------------------------------- commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "set", "add", "place" -> place(sender, args);
            case "check" -> {
                if (args.length < 2) { Text.send(sender, "bounty-usage"); return true; }
                OfflinePlayer t = find(args[1]);
                if (t == null) { Text.send(sender, "player-not-found", Text.ph("player", args[1])); return true; }
                Text.send(sender, "bounty-check", Text.ph("player", name(t)), Text.ph("amount", Text.money(bountyOn(t.getUniqueId()))));
            }
            case "remove" -> {
                if (!sender.hasPermission("servercore.bounty.admin")) { Text.send(sender, "no-permission"); return true; }
                if (args.length < 2) { Text.send(sender, "bounty-usage"); return true; }
                OfflinePlayer t = find(args[1]);
                if (t == null || bounties.remove(t.getUniqueId()) == null) {
                    Text.send(sender, "bounty-none", Text.ph("player", args[1]));
                    return true;
                }
                dirty = true;
                Text.send(sender, "bounty-removed", Text.ph("player", name(t)));
            }
            case "list", "top" -> list(sender);
            default -> Text.send(sender, "bounty-usage");
        }
        return true;
    }

    private void place(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            Text.send(sender, "players-only");
            return;
        }
        if (args.length < 3) {
            Text.send(p, "bounty-usage");
            return;
        }
        OfflinePlayer target = find(args[1]);
        if (target == null) {
            Text.send(p, "player-not-found", Text.ph("player", args[1]));
            return;
        }
        if (target.getUniqueId().equals(p.getUniqueId())) {
            Text.send(p, "bounty-self");
            return;
        }
        Double amount = Text.parseAmount(args[2]);
        double min = plugin.getConfig().getDouble("bounty.min-amount", 100);
        if (amount == null || amount < min) {
            Text.send(p, "bounty-min", Text.ph("amount", Text.money(min)));
            return;
        }
        if (!plugin.economy().withdraw(p.getUniqueId(), amount)) {
            Text.send(p, "not-enough-money", Text.ph("amount", Text.money(amount)));
            return;
        }
        double total = bounties.merge(target.getUniqueId(), amount, Double::sum);
        dirty = true;
        var msg = new net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[]{
                Text.ph("player", p.getName()), Text.ph("target", name(target)),
                Text.ph("amount", Text.money(amount)), Text.ph("total", Text.money(total))};
        if (plugin.getConfig().getBoolean("bounty.broadcast", true)) {
            for (Player o : Bukkit.getOnlinePlayers()) Text.send(o, "bounty-placed", msg);
        } else {
            Text.send(p, "bounty-placed", msg);
        }
    }

    private void list(CommandSender sender) {
        if (bounties.isEmpty()) {
            Text.send(sender, "bounty-list-empty");
            return;
        }
        List<Map.Entry<UUID, Double>> list = new ArrayList<>(bounties.entrySet());
        list.sort(Map.Entry.<UUID, Double>comparingByValue().reversed());
        Text.send(sender, "bounty-list-header");
        int rank = 1;
        for (Map.Entry<UUID, Double> e : list.subList(0, Math.min(10, list.size()))) {
            Text.send(sender, "bounty-list-entry", Text.ph("rank", rank++),
                    Text.ph("player", name(Bukkit.getOfflinePlayer(e.getKey()))), Text.ph("amount", Text.money(e.getValue())));
        }
    }

    // ---------------------------------------------------------------- claiming

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        if (!bounties.containsKey(victim.getUniqueId())) return;
        if (plugin.teams().sameTeam(killer.getUniqueId(), victim.getUniqueId())) {
            Text.send(killer, "bounty-teammate");
            return;
        }
        double amount = bounties.remove(victim.getUniqueId());
        dirty = true;
        plugin.economy().deposit(killer.getUniqueId(), amount);
        for (Player o : Bukkit.getOnlinePlayers()) {
            Text.send(o, "bounty-claimed", Text.ph("player", killer.getName()), Text.ph("target", victim.getName()),
                    Text.ph("amount", Text.money(amount)));
        }
    }

    // ---------------------------------------------------------------- helpers

    private OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null && (cached.hasPlayedBefore() || plugin.economy().hasAccount(cached.getUniqueId()))) return cached;
        return null;
    }

    private static String name(OfflinePlayer p) {
        return p.getName() == null ? p.getUniqueId().toString().substring(0, 8) : p.getName();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("set", "check", "list"));
            if (sender.hasPermission("servercore.bounty.admin")) out.add("remove");
        } else if (args.length == 2) {
            Bukkit.getOnlinePlayers().forEach(o -> out.add(o.getName()));
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
