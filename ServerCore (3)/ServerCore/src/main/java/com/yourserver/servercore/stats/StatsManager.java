package com.yourserver.servercore.stats;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tracks player stats for leaderboards. Saved to stats.yml. */
public class StatsManager implements Listener {

    public enum Stat {
        MONEY, KILLS, DEATHS, PLAYTIME, BLOCKS_MINED, BLOCKS_PLACED, MOBS_KILLED, MONEY_EARNED, MONEY_SPENT
    }

    public record Entry(UUID id, String name, double value) {}

    private final ServerCore plugin;
    private final File file;
    private final Map<UUID, EnumMap<Stat, Double>> stats = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Map<Stat, List<Entry>> sorted = new EnumMap<>(Stat.class);
    private boolean dirty;

    public StatsManager(ServerCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
    }

    public void start() {
        // +1 minute of playtime for everyone online, every minute.
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) add(p.getUniqueId(), Stat.PLAYTIME, 1);
        }, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::rebuild, 40L, 20L * 60);
        for (Player p : Bukkit.getOnlinePlayers()) names.put(p.getUniqueId(), p.getName());
    }

    // ---------------------------------------------------------------- storage

    public void load() {
        stats.clear();
        names.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("players");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            try {
                UUID id = UUID.fromString(key);
                EnumMap<Stat, Double> map = new EnumMap<>(Stat.class);
                for (Stat st : Stat.values()) {
                    if (st == Stat.MONEY) continue;
                    double v = s.getDouble(st.name().toLowerCase(), 0);
                    if (v != 0) map.put(st, v);
                }
                stats.put(id, map);
                String n = s.getString("name");
                if (n != null) names.put(id, n);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, EnumMap<Stat, Double>> e : stats.entrySet()) {
            String p = "players." + e.getKey() + ".";
            y.set(p + "name", names.get(e.getKey()));
            for (Map.Entry<Stat, Double> s : e.getValue().entrySet()) y.set(p + s.getKey().name().toLowerCase(), s.getValue());
        }
        try {
            y.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save stats.yml: " + ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- access

    public void add(UUID id, Stat stat, double amount) {
        if (amount == 0 || stat == Stat.MONEY) return;
        stats.computeIfAbsent(id, k -> new EnumMap<>(Stat.class)).merge(stat, amount, Double::sum);
        dirty = true;
    }

    public double get(UUID id, Stat stat) {
        if (stat == Stat.MONEY) return plugin.economy().balance(id);
        EnumMap<Stat, Double> map = stats.get(id);
        return map == null ? 0 : map.getOrDefault(stat, 0.0);
    }

    public String name(UUID id) {
        String n = names.get(id);
        if (n != null) return n;
        n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    /** Re-sorts every leaderboard. Runs every minute. */
    public void rebuild() {
        for (Stat stat : Stat.values()) {
            List<Entry> list = new ArrayList<>();
            if (stat == Stat.MONEY) {
                for (Map.Entry<UUID, Double> e : plugin.economy().top(Integer.MAX_VALUE)) {
                    list.add(new Entry(e.getKey(), name(e.getKey()), e.getValue()));
                }
            } else {
                for (Map.Entry<UUID, EnumMap<Stat, Double>> e : stats.entrySet()) {
                    double v = e.getValue().getOrDefault(stat, 0.0);
                    if (v > 0) list.add(new Entry(e.getKey(), name(e.getKey()), v));
                }
                list.sort((a, b) -> Double.compare(b.value(), a.value()));
            }
            sorted.put(stat, list);
        }
    }

    public List<Entry> top(Stat stat, int n) {
        List<Entry> list = sorted.getOrDefault(stat, List.of());
        return list.subList(0, Math.min(n, list.size()));
    }

    /** 1-based rank, or -1 if not ranked. */
    public int rank(Stat stat, UUID id) {
        List<Entry> list = sorted.getOrDefault(stat, List.of());
        for (int i = 0; i < list.size(); i++) if (list.get(i).id().equals(id)) return i + 1;
        return -1;
    }

    public static String format(Stat stat, double value) {
        return switch (stat) {
            case MONEY, MONEY_EARNED, MONEY_SPENT -> "$" + Text.money(value);
            case PLAYTIME -> Text.duration((long) value * 60_000L);
            default -> String.format("%,d", (long) value);
        };
    }

    // ---------------------------------------------------------------- tracking

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        names.put(event.getPlayer().getUniqueId(), event.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        add(event.getPlayer().getUniqueId(), Stat.BLOCKS_MINED, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        add(event.getPlayer().getUniqueId(), Stat.BLOCKS_PLACED, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMobDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player) return;
        Player killer = event.getEntity().getKiller();
        if (killer != null) add(killer.getUniqueId(), Stat.MOBS_KILLED, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        add(victim.getUniqueId(), Stat.DEATHS, 1);
        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) add(killer.getUniqueId(), Stat.KILLS, 1);
    }
}
