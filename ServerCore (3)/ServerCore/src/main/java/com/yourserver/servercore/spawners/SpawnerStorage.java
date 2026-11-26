package com.yourserver.servercore.spawners;

import com.yourserver.servercore.ServerCore;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Stacked spawners placed by players. They don't spawn mobs; every cycle they generate
 * that mob's loot straight into their storage, which the owner can take or sell.
 */
public class SpawnerStorage {

    public static class Stacked {
        final String world;
        final int x, y, z;
        final EntityType type;
        UUID owner;
        int stack;
        final Map<Material, Long> items = new LinkedHashMap<>();

        Stacked(String world, int x, int y, int z, EntityType type, UUID owner, int stack) {
            this.world = world; this.x = x; this.y = y; this.z = z;
            this.type = type; this.owner = owner; this.stack = stack;
        }

        public EntityType type() { return type; }
        public UUID owner() { return owner; }
        public int stack() { return stack; }
        public Map<Material, Long> items() { return items; }

        public long totalItems() {
            long t = 0;
            for (long v : items.values()) t += v;
            return t;
        }

        public Location location() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z);
        }
    }

    /** One line of a mob's loot table: material, min-max per mob, and chance per mob. */
    private record Drop(Material material, int min, int max, double chance) {}

    private final ServerCore plugin;
    private final File file;
    private final Map<String, Stacked> spawners = new HashMap<>();
    private final Map<EntityType, List<Drop>> loot = new HashMap<>();
    private boolean dirty;

    public SpawnerStorage(ServerCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "spawners.yml");
    }

    private static String key(String world, int x, int y, int z) {
        return world + ";" + x + ";" + y + ";" + z;
    }

    private static String key(Block b) {
        return key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    // ---------------------------------------------------------------- config / storage

    public void loadLoot() {
        loot.clear();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("spawner-stacking.loot");
        if (sec == null) return;
        for (String mob : sec.getKeys(false)) {
            EntityType type = plugin.spawners().parse(mob);
            if (type == null) {
                plugin.getLogger().warning("spawner-stacking.loot: unknown mob " + mob);
                continue;
            }
            List<Drop> drops = new ArrayList<>();
            for (String line : sec.getStringList(mob)) {
                String[] parts = line.trim().split("\\s+");
                Material m = Material.matchMaterial(parts[0]);
                if (m == null || parts.length < 3) {
                    plugin.getLogger().warning("spawner-stacking.loot." + mob + ": bad line '" + line + "'");
                    continue;
                }
                try {
                    int min = Integer.parseInt(parts[1]);
                    int max = Math.max(min, Integer.parseInt(parts[2]));
                    double chance = parts.length > 3 ? Double.parseDouble(parts[3]) : 1.0;
                    drops.add(new Drop(m, min, max, chance));
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("spawner-stacking.loot." + mob + ": bad numbers in '" + line + "'");
                }
            }
            loot.put(type, drops);
        }
    }

    public void load() {
        spawners.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file).getConfigurationSection("spawners");
        if (root == null) return;
        for (String k : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(k);
            if (s == null) continue;
            EntityType type = plugin.spawners().parse(s.getString("type"));
            if (type == null) continue;
            UUID owner = null;
            try {
                if (s.getString("owner") != null) owner = UUID.fromString(s.getString("owner"));
            } catch (IllegalArgumentException ignored) {}
            Stacked sp = new Stacked(s.getString("world", "world"), s.getInt("x"), s.getInt("y"), s.getInt("z"),
                    type, owner, Math.max(1, s.getInt("stack", 1)));
            ConfigurationSection items = s.getConfigurationSection("items");
            if (items != null) {
                for (String mat : items.getKeys(false)) {
                    Material m = Material.matchMaterial(mat);
                    if (m != null) sp.items.put(m, items.getLong(mat));
                }
            }
            spawners.put(key(sp.world, sp.x, sp.y, sp.z), sp);
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration y = new YamlConfiguration();
        int i = 0;
        for (Stacked sp : spawners.values()) {
            String p = "spawners." + (i++) + ".";
            y.set(p + "world", sp.world);
            y.set(p + "x", sp.x);
            y.set(p + "y", sp.y);
            y.set(p + "z", sp.z);
            y.set(p + "type", sp.type.getKey().getKey());
            y.set(p + "owner", sp.owner == null ? null : sp.owner.toString());
            y.set(p + "stack", sp.stack);
            for (Map.Entry<Material, Long> e : sp.items.entrySet()) {
                if (e.getValue() > 0) y.set(p + "items." + e.getKey().name(), e.getValue());
            }
        }
        try {
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save spawners.yml: " + e.getMessage());
        }
    }

    public void markDirty() {
        dirty = true;
    }

    // ---------------------------------------------------------------- access

    public Stacked get(Block block) {
        return spawners.get(key(block));
    }

    public Collection<Stacked> all() {
        return spawners.values();
    }

    public Stacked create(Block block, EntityType type, UUID owner) {
        Stacked sp = new Stacked(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), type, owner, 1);
        spawners.put(key(block), sp);
        dirty = true;
        return sp;
    }

    public void remove(Block block) {
        if (spawners.remove(key(block)) != null) dirty = true;
    }

    public int maxStack() {
        return Math.max(1, plugin.getConfig().getInt("spawner-stacking.max-stack", 1000));
    }

    public long capacity(Stacked sp) {
        return (long) Math.max(64, plugin.getConfig().getInt("spawner-stacking.storage-per-spawner", 1728)) * sp.stack;
    }

    public boolean canAccess(Player p, Stacked sp) {
        if (p.hasPermission("servercore.spawner.admin")) return true;
        if (sp.owner == null || sp.owner.equals(p.getUniqueId())) return true;
        return plugin.teams().sameTeam(sp.owner, p.getUniqueId());
    }

    // ---------------------------------------------------------------- loot generation

    /** Runs every cycle: each active spawner adds loot for (stack x random mobs). */
    public void tick() {
        double range = plugin.getConfig().getDouble("spawner-stacking.player-range", 128);
        double rangeSq = range * range;
        int minMobs = plugin.getConfig().getInt("spawner-stacking.mobs-per-cycle-min", 1);
        int maxMobs = Math.max(minMobs, plugin.getConfig().getInt("spawner-stacking.mobs-per-cycle-max", 4));
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        for (Stacked sp : spawners.values()) {
            World w = Bukkit.getWorld(sp.world);
            if (w == null || !w.isChunkLoaded(sp.x >> 4, sp.z >> 4)) continue;
            List<Drop> drops = loot.get(sp.type);
            if (drops == null || drops.isEmpty()) continue;
            if (range > 0) {
                Location loc = new Location(w, sp.x + 0.5, sp.y + 0.5, sp.z + 0.5);
                boolean near = false;
                for (Player p : w.getPlayers()) {
                    if (p.getLocation().distanceSquared(loc) <= rangeSq) {
                        near = true;
                        break;
                    }
                }
                if (!near) continue;
            }
            long room = capacity(sp) - sp.totalItems();
            if (room <= 0) continue;

            // Roughly (min..max) mobs per spawner, times the stack size.
            double mobs = sp.stack * (minMobs + rnd.nextDouble() * (maxMobs - minMobs));
            for (Drop d : drops) {
                double expected = mobs * d.chance() * (d.min() + d.max()) / 2.0;
                long amount;
                if (expected < 1) amount = rnd.nextDouble() < expected ? 1 : 0;
                else amount = Math.round(expected * (0.8 + rnd.nextDouble() * 0.4));
                amount = Math.min(amount, room);
                if (amount <= 0) continue;
                sp.items.merge(d.material(), amount, Long::sum);
                room -= amount;
                dirty = true;
                if (room <= 0) break;
            }
        }
    }

    // ---------------------------------------------------------------- actions

    /** Sells everything sellable inside. Returns {itemsSold, money}. */
    public double[] sellAll(Player p, Stacked sp) {
        long count = 0;
        double money = 0;
        Iterator<Map.Entry<Material, Long>> it = sp.items.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Material, Long> e = it.next();
            double price = plugin.shop().sellPrice(e.getKey());
            if (price < 0 || e.getValue() <= 0) continue;
            count += e.getValue();
            money += price * e.getValue();
            it.remove();
        }
        if (count > 0) {
            plugin.sellService().payout(p, money);
            dirty = true;
        }
        return new double[]{count, money};
    }

    /** Moves up to {@code max} of a material into the player's inventory. Returns how many moved. */
    public long withdraw(Player p, Stacked sp, Material m, long max) {
        long have = sp.items.getOrDefault(m, 0L);
        long want = Math.min(have, max);
        if (want <= 0) return 0;
        long given = 0;
        int stackSize = m.getMaxStackSize();
        while (given < want) {
            int batch = (int) Math.min(stackSize, want - given);
            Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(m, batch));
            int notGiven = left.values().stream().mapToInt(ItemStack::getAmount).sum();
            given += batch - notGiven;
            if (notGiven > 0) break;
        }
        if (given > 0) {
            long rest = have - given;
            if (rest <= 0) sp.items.remove(m);
            else sp.items.put(m, rest);
            dirty = true;
        }
        return given;
    }

    public static String mobName(EntityType type) {
        return SpawnerManager.pretty(type);
    }

    public static String materialName(Material m) {
        StringBuilder sb = new StringBuilder();
        for (String w : m.name().toLowerCase(Locale.ROOT).split("_")) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}
