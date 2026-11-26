package com.yourserver.servercore.gui;

import com.yourserver.servercore.util.Text;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.util.List;

/** Base class for every chest GUI in the plugin. MenuListener routes events here. */
public abstract class Menu implements InventoryHolder {

    protected Inventory inventory;

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** If true, players can freely move items in and out (used by the sell GUI). */
    public boolean allowItemMovement() {
        return false;
    }

    /** Called when the player clicks a slot in the top (menu) inventory. */
    public void onClick(Player player, int slot, ClickType click) {}

    public void onClose(Player player) {}

    public void open(Player player) {
        player.openInventory(inventory);
    }

    /** Opening inventories inside a click event is unsafe, so always defer a tick. */
    public static void openLater(Plugin plugin, Player player, Menu menu) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) menu.open(player);
        });
    }

    public static void closeLater(Plugin plugin, Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
    }

    public static ItemStack icon(Material material, String name, List<String> lore, TagResolver... resolvers) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.item(name, resolvers));
            if (lore != null && !lore.isEmpty()) meta.lore(Text.itemLines(lore, resolvers));
            item.setItemMeta(meta);
        }
        return item;
    }

    protected void fill(Material filler) {
        if (filler == null || filler.isAir()) return;
        ItemStack pane = icon(filler, " ", null);
        for (int i = 0; i < inventory.getSize(); i++) {
            if (inventory.getItem(i) == null) inventory.setItem(i, pane);
        }
    }

    protected static Material material(String name, Material fallback) {
        if (name == null) return fallback;
        Material m = Material.matchMaterial(name);
        return m == null || !m.isItem() ? fallback : m;
    }
}
