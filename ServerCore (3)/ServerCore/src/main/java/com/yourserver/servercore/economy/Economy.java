package com.yourserver.servercore.economy;

import com.yourserver.servercore.ServerCore;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Simple built-in economy stored in balances.yml. */
public class Economy {

    private final ServerCore plugin;
    private final File file;
    private final Map<UUID, Double> balances = new HashMap<>();
    private boolean dirty;

    public Economy(ServerCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "balances.yml");
    }

    public void load() {
        balances.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("balances");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try {
                balances.put(UUID.fromString(key), section.getDouble(key));
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Skipping bad UUID in balances.yml: " + key);
            }
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Double> e : balances.entrySet()) {
            yaml.set("balances." + e.getKey(), e.getValue());
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save balances.yml: " + e.getMessage());
        }
    }

    public boolean hasAccount(UUID id) {
        return balances.containsKey(id);
    }

    public void ensureAccount(UUID id) {
        if (!balances.containsKey(id)) {
            balances.put(id, round(plugin.getConfig().getDouble("economy.starting-balance", 0)));
            dirty = true;
        }
    }

    public double balance(UUID id) {
        return balances.getOrDefault(id, 0.0);
    }

    public boolean has(UUID id, double amount) {
        return balance(id) + 0.0001 >= amount;
    }

    public void deposit(UUID id, double amount) {
        if (amount <= 0) return;
        set(id, balance(id) + amount);
    }

    public boolean withdraw(UUID id, double amount) {
        if (amount <= 0) return true;
        if (!has(id, amount)) return false;
        set(id, balance(id) - amount);
        return true;
    }

    public void set(UUID id, double amount) {
        balances.put(id, round(Math.max(0, amount)));
        dirty = true;
    }

    public List<Map.Entry<UUID, Double>> top(int limit) {
        List<Map.Entry<UUID, Double>> list = new ArrayList<>(balances.entrySet());
        list.sort(Map.Entry.<UUID, Double>comparingByValue().reversed());
        return list.subList(0, Math.min(limit, list.size()));
    }

    public static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
