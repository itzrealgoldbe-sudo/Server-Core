package com.yourserver.servercore.shop;

import com.yourserver.servercore.ServerCore;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Loads shop.yml: categories, buy prices and sell prices. */
public class ShopManager {

    /** spawner is non-null for spawner items (e.g. ZOMBIE_SPAWNER in shop.yml). Spawners are buy-only. */
    public record ShopItem(Material material, double buy, double sell, EntityType spawner) {
        public boolean canBuy() { return buy >= 0; }
        public boolean canSell() { return sell >= 0 && spawner == null; }
    }

    public record Category(String id, String name, List<String> lore, Material icon, int slot,
                           String title, List<ShopItem> items) {}

    private final ServerCore plugin;
    private final List<Category> categories = new ArrayList<>();
    private final Map<Material, Double> sellPrices = new HashMap<>();

    public ShopManager(ServerCore plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "shop.yml");
        if (!file.exists()) plugin.saveResource("shop.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        categories.clear();
        sellPrices.clear();

        ConfigurationSection cats = yaml.getConfigurationSection("categories");
        if (cats != null) {
            for (String id : cats.getKeys(false)) {
                ConfigurationSection c = cats.getConfigurationSection(id);
                if (c == null) continue;
                List<ShopItem> items = new ArrayList<>();
                ConfigurationSection itemSec = c.getConfigurationSection("items");
                if (itemSec != null) {
                    for (String key : itemSec.getKeys(false)) {
                        double buy = itemSec.getDouble(key + ".buy", -1);
                        double sell = itemSec.getDouble(key + ".sell", -1);
                        String upper = key.toUpperCase(java.util.Locale.ROOT);
                        if (upper.endsWith("_SPAWNER") && !upper.equals("TRIAL_SPAWNER")) {
                            EntityType type = plugin.spawners().parse(upper.substring(0, upper.length() - "_SPAWNER".length()));
                            if (type == null) {
                                plugin.getLogger().warning("shop.yml: unknown spawner mob '" + key + "'");
                                continue;
                            }
                            items.add(new ShopItem(Material.SPAWNER, buy, -1, type));
                            continue;
                        }
                        Material m = parse(key);
                        if (m == null) continue;
                        items.add(new ShopItem(m, buy, sell, null));
                        if (sell >= 0) sellPrices.put(m, sell);
                    }
                }
                Material icon = parse(c.getString("icon", "CHEST"));
                categories.add(new Category(id,
                        c.getString("name", "<yellow>" + id),
                        c.getStringList("lore"),
                        icon == null ? Material.CHEST : icon,
                        c.getInt("slot", -1),
                        c.getString("title", id),
                        Collections.unmodifiableList(items)));
            }
        }

        ConfigurationSection sellOnly = yaml.getConfigurationSection("sell-only");
        if (sellOnly != null) {
            for (String key : sellOnly.getKeys(false)) {
                Material m = parse(key);
                if (m != null) sellPrices.put(m, sellOnly.getDouble(key));
            }
        }
        plugin.getLogger().info("Loaded " + categories.size() + " shop categories, " + sellPrices.size() + " sellable items.");
    }

    private Material parse(String name) {
        Material m = name == null ? null : Material.matchMaterial(name);
        if (m == null || m.isAir() || !m.isItem()) {
            plugin.getLogger().warning("shop.yml: unknown item '" + name + "'");
            return null;
        }
        return m;
    }

    public List<Category> categories() {
        return categories;
    }

    /** Sell price for one of this material, or -1 if it can't be sold. */
    public double sellPrice(Material material) {
        return sellPrices.getOrDefault(material, -1.0);
    }
}
