package com.yourserver.servercore.sell;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.gui.Menu;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** A free chest: players drop items in, everything sellable is sold on close. */
public class SellMenu extends Menu {

    private final ServerCore plugin;
    private boolean processed;

    public SellMenu(ServerCore plugin) {
        this.plugin = plugin;
        inventory = Bukkit.createInventory(this, 54, Text.parse(plugin.getConfig().getString("sell.gui-title", "Sell")));
    }

    @Override
    public boolean allowItemMovement() {
        return true;
    }

    @Override
    public void onClose(Player player) {
        process(player);
    }

    /** Sells contents and returns unsellable items. Safe to call more than once. */
    public void process(Player player) {
        if (processed) return;
        processed = true;
        int amount = 0;
        double total = 0;
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            if (item == null || item.getType().isAir()) continue;
            inventory.setItem(i, null);
            double worth = plugin.sellService().worth(item);
            if (worth >= 0) {
                amount += item.getAmount();
                total += worth;
            } else {
                for (ItemStack left : player.getInventory().addItem(item).values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), left);
                }
            }
        }
        if (amount > 0) {
            plugin.economy().deposit(player.getUniqueId(), total);
            new SellService.Result(amount, total).report(player);
        }
    }
}
