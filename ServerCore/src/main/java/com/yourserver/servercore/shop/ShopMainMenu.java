package com.yourserver.servercore.shop;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.gui.Menu;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.HashMap;
import java.util.Map;

public class ShopMainMenu extends Menu {

    private final ServerCore plugin;
    private final Map<Integer, ShopManager.Category> slots = new HashMap<>();

    public ShopMainMenu(ServerCore plugin) {
        this.plugin = plugin;
        int rows = Math.max(1, Math.min(6, plugin.getConfig().getInt("shop.main-rows", 3)));
        inventory = Bukkit.createInventory(this, rows * 9, Text.parse(plugin.getConfig().getString("shop.main-title", "Shop")));

        int next = 0;
        for (ShopManager.Category cat : plugin.shop().categories()) {
            int slot = cat.slot();
            if (slot < 0 || slot >= inventory.getSize() || slots.containsKey(slot)) {
                while (next < inventory.getSize() && slots.containsKey(next)) next++;
                slot = next;
            }
            if (slot >= inventory.getSize()) break;
            inventory.setItem(slot, icon(cat.icon(), cat.name(), cat.lore()));
            slots.put(slot, cat);
        }
        fill(material(plugin.getConfig().getString("shop.filler"), Material.AIR));
    }

    @Override
    public void onClick(Player player, int slot, ClickType click) {
        ShopManager.Category cat = slots.get(slot);
        if (cat != null) openLater(plugin, player, new ShopCategoryMenu(plugin, cat, 0));
    }
}
