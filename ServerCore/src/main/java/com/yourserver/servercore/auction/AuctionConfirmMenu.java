package com.yourserver.servercore.auction;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.gui.Menu;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.List;

public class AuctionConfirmMenu extends Menu {

    private static final int CONFIRM = 11, ITEM = 13, CANCEL = 15;

    private final ServerCore plugin;
    private final AuctionListing listing;
    private final int returnPage;

    public AuctionConfirmMenu(ServerCore plugin, AuctionListing listing, int returnPage) {
        this.plugin = plugin;
        this.listing = listing;
        this.returnPage = returnPage;
        inventory = Bukkit.createInventory(this, 27, Text.parse(plugin.getConfig().getString("auction.confirm-title", "Confirm")));
        inventory.setItem(ITEM, listing.item().clone());
        inventory.setItem(CONFIRM, icon(Material.LIME_STAINED_GLASS_PANE, "<green><bold>Buy",
                List.of("<gray>Price: <green>$" + Text.money(listing.price()), "<gray>Seller: <white>" + listing.sellerName())));
        inventory.setItem(CANCEL, icon(Material.RED_STAINED_GLASS_PANE, "<red><bold>Cancel", null));
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    @Override
    public void onClick(Player player, int slot, ClickType click) {
        if (slot == CONFIRM) {
            plugin.auctions().buy(player, listing.id());
            openLater(plugin, player, new AuctionBrowseMenu(plugin, player.getUniqueId(), false, returnPage));
        } else if (slot == CANCEL) {
            openLater(plugin, player, new AuctionBrowseMenu(plugin, player.getUniqueId(), false, returnPage));
        }
    }
}
