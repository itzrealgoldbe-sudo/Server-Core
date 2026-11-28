package com.yourserver.servercore.spawners;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.gui.Menu;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Right-click a stacked spawner: see its loot, take items, or sell everything. */
public class SpawnerMenu extends Menu {

    private static final int INFO = 45, SELL = 49, TAKE_ALL = 51;

    private final ServerCore plugin;
    private final Block block;
    private final Map<Integer, Material> slots = new HashMap<>();

    public SpawnerMenu(ServerCore plugin, Block block, SpawnerStorage.Stacked sp) {
        this.plugin = plugin;
        this.block = block;
        inventory = Bukkit.createInventory(this, 54, Text.parse(plugin.getConfig().getString("spawner-stacking.menu-title", "<mob> Spawner"),
                Text.ph("mob", SpawnerStorage.mobName(sp.type())), Text.ph("stack", sp.stack())));
        render(sp);
    }

    private SpawnerStorage.Stacked current() {
        return plugin.spawnerStorage().get(block);
    }

    private void render(SpawnerStorage.Stacked sp) {
        inventory.clear();
        slots.clear();
        List<Map.Entry<Material, Long>> entries = new ArrayList<>(sp.items().entrySet());
        entries.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        double totalWorth = 0;
        int slot = 0;
        for (Map.Entry<Material, Long> e : entries) {
            double price = plugin.shop().sellPrice(e.getKey());
            if (price > 0) totalWorth += price * e.getValue();
            if (slot >= 45) continue;
            ItemStack icon = icon(e.getKey(), "<white>" + SpawnerStorage.materialName(e.getKey()), List.of(
                    "<gray>Stored: <yellow>" + String.format("%,d", e.getValue()),
                    price > 0 ? "<gray>Worth: <green>$" + Text.money(price * e.getValue()) : "<red>Can't be sold",
                    "",
                    "<yellow>Click <gray>to take a stack",
                    "<yellow>Shift-click <gray>to take as much as fits"));
            icon.setAmount((int) Math.max(1, Math.min(64, e.getValue())));
            inventory.setItem(slot, icon);
            slots.put(slot, e.getKey());
            slot++;
        }

        long used = sp.totalItems();
        long cap = plugin.spawnerStorage().capacity(sp);
        String owner = sp.owner() == null ? "?" : plugin.stats().name(sp.owner());
        inventory.setItem(INFO, icon(Material.SPAWNER, "<yellow>" + SpawnerStorage.mobName(sp.type()) + " Spawner", List.of(
                "<gray>Stacked: <white>" + sp.stack() + "x",
                "<gray>Owner: <white>" + owner,
                "<gray>Storage: <white>" + String.format("%,d", used) + "<gray>/<white>" + String.format("%,d", cap),
                "",
                "<dark_gray>Right-click the spawner with more",
                "<dark_gray>of the same spawner to stack it.")));
        inventory.setItem(SELL, icon(Material.GOLD_INGOT, "<green><bold>SELL ALL", List.of(
                "<gray>Sell everything inside for",
                "<green>$" + Text.money(totalWorth))));
        inventory.setItem(TAKE_ALL, icon(Material.CHEST, "<yellow>Take everything", List.of("<gray>Moves as much as fits", "<gray>into your inventory")));
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    @Override
    public void onClick(Player player, int slot, ClickType click) {
        SpawnerStorage.Stacked sp = current();
        if (sp == null) {
            closeLater(plugin, player);
            return;
        }
        SpawnerStorage storage = plugin.spawnerStorage();
        if (slot == SELL) {
            double[] r = storage.sellAll(player, sp);
            if (r[0] <= 0) Text.send(player, "sell-nothing");
            else Text.send(player, "sold", Text.ph("amount", String.format("%,d", (long) r[0])), Text.ph("price", Text.money(r[1])));
        } else if (slot == TAKE_ALL) {
            long moved = 0;
            for (Material m : new ArrayList<>(sp.items().keySet())) moved += storage.withdraw(player, sp, m, Long.MAX_VALUE);
            if (moved == 0) Text.send(player, "inventory-full");
        } else {
            Material m = slots.get(slot);
            if (m == null) return;
            long max = click.isShiftClick() ? Long.MAX_VALUE : m.getMaxStackSize();
            if (storage.withdraw(player, sp, m, max) == 0) Text.send(player, "inventory-full");
        }
        render(sp);
    }
}
