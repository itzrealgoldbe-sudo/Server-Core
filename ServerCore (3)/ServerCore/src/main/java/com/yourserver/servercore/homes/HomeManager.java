package com.yourserver.servercore.homes;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.SavedLocation;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Player homes, stored in homes.yml. */
public class HomeManager {

    private static final String LIMIT_PERM = "servercore.homes.";

    private final ServerCore plugin;
    private final File file;
    private final Map<UUID, LinkedHashMap<String, SavedLocation>> homes = new HashMap<>();
    private boolean dirty;

    public HomeManager(ServerCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "homes.yml");
    }

    public void load() {
        homes.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("homes");
        if (root == null) return;
        for (String uuidKey : root.getKeys(false)) {
            ConfigurationSection playerSec = root.getConfigurationSection(uuidKey);
            if (playerSec == null) continue;
            try {
                LinkedHashMap<String, SavedLocation> map = new LinkedHashMap<>();
                for (String name : playerSec.getKeys(false)) {
                    SavedLocation loc = SavedLocation.read(playerSec.getConfigurationSection(name));
                    if (loc != null) map.put(name, loc);
                }
                homes.put(UUID.fromString(uuidKey), map);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Skipping bad UUID in homes.yml: " + uuidKey);
            }
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, LinkedHashMap<String, SavedLocation>> e : homes.entrySet()) {
            for (Map.Entry<String, SavedLocation> h : e.getValue().entrySet()) {
                h.getValue().write(yaml.createSection("homes." + e.getKey() + "." + h.getKey()));
            }
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save homes.yml: " + e.getMessage());
        }
    }

    public Map<String, SavedLocation> homes(UUID player) {
        Map<String, SavedLocation> map = homes.get(player);
        return map == null ? Collections.emptyMap() : Collections.unmodifiableMap(map);
    }

    public SavedLocation get(UUID player, String name) {
        return homes(player).get(name.toLowerCase());
    }

    public void set(UUID player, String name, SavedLocation loc) {
        homes.computeIfAbsent(player, k -> new LinkedHashMap<>()).put(name.toLowerCase(), loc);
        dirty = true;
    }

    public boolean delete(UUID player, String name) {
        Map<String, SavedLocation> map = homes.get(player);
        if (map == null || map.remove(name.toLowerCase()) == null) return false;
        dirty = true;
        return true;
    }

    /** Default from config (3), raised by permission servercore.homes.<number>. */
    public int maxHomes(Player player) {
        int max = plugin.getConfig().getInt("homes.default-max", 3);
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            String perm = info.getPermission();
            if (!info.getValue() || !perm.startsWith(LIMIT_PERM)) continue;
            try {
                max = Math.max(max, Integer.parseInt(perm.substring(LIMIT_PERM.length())));
            } catch (NumberFormatException ignored) {}
        }
        return max;
    }
}
