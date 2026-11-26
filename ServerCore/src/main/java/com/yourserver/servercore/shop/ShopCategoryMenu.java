package com.yourserver.servercore.shop;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.gui.Menu;
import com.yourserver.servercore.sell.SellService;
import com.yourserver.servercore.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ShopCategoryMenu extends Menu {

    private static final int PER_PAGE = 45;
    private static final int BACK = 45, PREV = 48, BALANCE = 49, NEXT = 50;

    private final ServerCore plugin;
    private final ShopManager.Category category;
    private final int page;
    private final int pages;
    private final Map<Integer, ShopManager.ShopItem> slots = new HashMap<>();

    public ShopCategoryMenu(ServerCore plugin, ShopManager.Category category, int page) {
        this.plugin = plugin;
        this.category = category;
        List<ShopManager.ShopItem> items = category.items();
        this.pages = Math.max(1, (items.size() + PER_PAGE - 1) / PER_PAGE);
        this.page = Math.max(0, Math.min(page, pages - 1));

        inventory = Bukkit.createInventory(this, 54, Text.parse(category.title()));
        int start = this.page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < items.size(); i++) {
            ShopManager.ShopItem item = items.get(start + i);
            inventory.setItem(i, display(item));
            slots.put(i, item);
        }

        inventory.setItem(BACK, icon(Material.ARROW, "<yellow>Back", null));
        if (this.page > 0) inventory.setItem(PREV, icon(Material.PAPER, "<yellow>Previous page", null));
        if (this.page < pages - 1) inventory.setItem(NEXT, icon(Material.PAPER, "<yellow>Next page", null));
        inventory.setItem(BALANCE, balanceIcon(null));
        fill(material(plugin.getConfig().getString("shop.filler"), Material.AIR));
    }

    private ItemStack balanceIcon(UUID viewer) {
        String bal = viewer == null ? "" : "<green>$" + Text.money(plugin.economy().balance(viewer));
        return icon(Material.GOLD_INGOT, "<gold>Your balance", viewer == null ? null : List.of(bal));
    }

    /** The real item a purchase gives (spawners carry their mob type). */
    private ItemStack product(ShopManager.ShopItem item, int amount) {
        if (item.spawner() != null) return plugin.spawners().createItem(item.spawner(), amount);
        return new ItemStack(item.material(), amount);
    }

    private ItemStack display(ShopManager.ShopItem item) {
        ItemStack stack = product(item, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        int stackSize = item.material().getMaxStackSize();
        if (item.canBuy()) {
            lore.addAll(Text.itemLines(plugin.getConfig().getStringList("shop.lore-buy"),
                    Text.ph("price", Text.money(item.buy())), Text.ph("stack", stackSize)));
        }
        if (item.canSell()) {
            lore.addAll(Text.itemLines(plugin.getConfig().getStringList("shop.lore-sell"),
                    Text.ph("price", Text.money(item.sell())), Text.ph("stack", stackSize)));
        }
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    @Override
    public void open(Player player) {
        inventory.setItem(BALANCE, balanceIcon(player.getUniqueId()));
        super.open(player);
    }

    @Override
    public void onClick(Player player, int slot, ClickType click) {
        switch (slot) {
            case BACK -> { openLater(plugin, player, new ShopMainMenu(plugin)); return; }
            case PREV -> { if (page > 0) openLater(plugin, player, new ShopCategoryMenu(plugin, category, page - 1)); return; }
            case NEXT -> { if (page < pages - 1) openLater(plugin, player, new ShopCategoryMenu(plugin, category, page + 1)); return; }
            default -> {}
        }
        ShopManager.ShopItem item = slots.get(slot);
        if (item == null) return;

        switch (click) {
            case LEFT -> buy(player, item, 1);
            case SHIFT_LEFT -> buy(player, item, item.material().getMaxStackSize());
            case RIGHT -> sell(player, item, 1);
            case SHIFT_RIGHT -> sell(player, item, Integer.MAX_VALUE);
            default -> { return; }
        }
        inventory.setItem(BALANCE, balanceIcon(player.getUniqueId()));
    }

    private void buy(Player player, ShopManager.ShopItem item, int amount) {
        if (!item.canBuy()) {
            Text.send(player, "shop-not-buyable");
            return;
        }
        UUID id = player.getUniqueId();
        double cost = item.buy() * amount;
        if (!plugin.economy().withdraw(id, cost)) {
            Text.send(player, "not-enough-money", Text.ph("amount", Text.money(cost)));
            return;
        }
        ItemStack give = product(item, amount);
        int leftover = player.getInventory().addItem(give).values().stream().mapToInt(ItemStack::getAmount).sum();
        if (leftover > 0) plugin.economy().deposit(id, item.buy() * leftover);
        int bought = amount - leftover;
        if (bought <= 0) {
            Text.send(player, "inventory-full");
            return;
        }
        plugin.stats().add(id, com.yourserver.servercore.stats.StatsManager.Stat.MONEY_SPENT, item.buy() * bought);
        Text.send(player, "shop-bought", Text.ph("amount", bought), Text.itemName(product(item, 1)),
                Text.ph("price", Text.money(item.buy() * bought)));
    }

    private void sell(Player player, ShopManager.ShopItem item, int max) {
        if (!item.canSell()) {
            Text.send(player, "shop-not-sellable");
            return;
        }
        SellService.Result result = plugin.sellService().sellMaterial(player, item.material(), max);
        result.report(player);
    }
}
