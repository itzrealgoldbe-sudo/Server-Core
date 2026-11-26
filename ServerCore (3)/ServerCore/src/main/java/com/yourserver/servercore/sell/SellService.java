package com.yourserver.servercore.sell;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

/** Shared selling logic used by /sell, the sell GUI and the shop menu. */
public class SellService {

    public record Result(int amount, double money) {
        public void report(Player player) {
            if (amount <= 0) Text.send(player, "sell-nothing");
            else Text.send(player, "sold", Text.ph("amount", amount), Text.ph("price", Text.money(money)));
        }
    }

    private final ServerCore plugin;

    public SellService(ServerCore plugin) {
        this.plugin = plugin;
    }

    /** Pays the player for selling and counts it for the "money made selling" leaderboard. */
    public void payout(Player player, double amount) {
        if (amount <= 0) return;
        plugin.economy().deposit(player.getUniqueId(), amount);
        plugin.stats().add(player.getUniqueId(), com.yourserver.servercore.stats.StatsManager.Stat.MONEY_EARNED, amount);
    }

    /** Price for the whole stack, or -1 if not sellable. */
    public double worth(ItemStack item) {
        if (item == null || item.getType().isAir()) return -1;
        if (plugin.getConfig().getBoolean("sell.ignore-named-items", true)) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null && meta.hasDisplayName()) return -1;
        }
        double each = plugin.shop().sellPrice(item.getType());
        return each < 0 ? -1 : each * item.getAmount();
    }

    public Result sellHand(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        double worth = worth(hand);
        if (worth < 0) return new Result(0, 0);
        int amount = hand.getAmount();
        player.getInventory().setItemInMainHand(null);
        payout(player, worth);
        return new Result(amount, worth);
    }

    public Result sellAll(Player player) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] storage = inv.getStorageContents();
        int amount = 0;
        double total = 0;
        for (int i = 0; i < storage.length; i++) {
            double worth = worth(storage[i]);
            if (worth < 0) continue;
            amount += storage[i].getAmount();
            total += worth;
            inv.setItem(i, null);
        }
        payout(player, total);
        return new Result(amount, total);
    }

    public Result sellMaterial(Player player, Material material, int max) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] storage = inv.getStorageContents();
        int remaining = max;
        int amount = 0;
        double total = 0;
        for (int i = 0; i < storage.length && remaining > 0; i++) {
            ItemStack item = storage[i];
            if (item == null || item.getType() != material || worth(item) < 0) continue;
            int take = Math.min(remaining, item.getAmount());
            double each = plugin.shop().sellPrice(material);
            total += each * take;
            amount += take;
            remaining -= take;
            if (take >= item.getAmount()) inv.setItem(i, null);
            else {
                item.setAmount(item.getAmount() - take);
                inv.setItem(i, item);
            }
        }
        payout(player, total);
        return new Result(amount, total);
    }
}
