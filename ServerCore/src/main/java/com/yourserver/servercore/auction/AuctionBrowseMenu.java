package com.yourserver.servercore.auction;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.gui.Menu;
import com.yourserver.servercore.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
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

/** Paged auction house. "mine" mode shows the viewer's own listings and lets them cancel. */
public class AuctionBrowseMenu extends Menu {

    private static final int PER_PAGE = 45;
    private static final int PREV = 45, CLAIM = 47, TOGGLE = 49, REFRESH = 51, NEXT = 53;

    private final ServerCore plugin;
    private final UUID viewer;
    private final boolean mine;
    private final int page;
    private final int pages;
    private final Map<Integer, UUID> slotToListing = new HashMap<>();

    public AuctionBrowseMenu(ServerCore plugin, UUID viewer, boolean mine, int page) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.mine = mine;
        AuctionManager am = plugin.auctions();
        List<AuctionListing> list = mine ? am.bySeller(viewer) : am.active();
        this.pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        this.page = Math.max(0, Math.min(page, pages - 1));

        String titleKey = mine ? "auction.mine-title" : "auction.title";
        inventory = Bukkit.createInventory(this, 54, Text.parse(plugin.getConfig().getString(titleKey, "Auction House"),
                Text.ph("page", this.page + 1), Text.ph("pages", pages)));

        int start = this.page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < list.size(); i++) {
            AuctionListing l = list.get(start + i);
            inventory.setItem(i, display(l));
            slotToListing.put(i, l.id());
        }

        if (this.page > 0) inventory.setItem(PREV, icon(Material.ARROW, "<yellow>Previous page", null));
        if (this.page < pages - 1) inventory.setItem(NEXT, icon(Material.ARROW, "<yellow>Next page", null));
        int pending = am.pendingReturns(viewer);
        inventory.setItem(CLAIM, icon(Material.CHEST, "<gold>Claim items",
                List.of("<gray>Expired/returned items: <white>" + pending, "<yellow>Click to collect")));
        inventory.setItem(TOGGLE, mine
                ? icon(Material.BOOK, "<yellow>All listings", List.of("<gray>Back to the auction house"))
                : icon(Material.WRITABLE_BOOK, "<yellow>Your listings",
                        List.of("<gray>Active: <white>" + am.countBySeller(viewer), "<gray>List with <yellow>/ah sell <price>")));
        inventory.setItem(REFRESH, icon(Material.SUNFLOWER, "<green>Refresh", null));
        fill(Material.BLACK_STAINED_GLASS_PANE);
    }

    private ItemStack display(AuctionListing l) {
        ItemStack stack = l.item().clone();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        TagResolver r = TagResolver.resolver(
                Text.ph("seller", l.sellerName()),
                Text.ph("price", Text.money(l.price())),
                Text.ph("expires", l.expired() ? "Expired" : Text.duration(l.remaining())));
        lore.addAll(Text.itemLines(plugin.getConfig().getStringList("auction.listing-lore"), r));
        String hint = plugin.getConfig().getString(mine ? "auction.cancel-hint" : "auction.buy-hint", "");
        if (hint != null && !hint.isEmpty()) lore.add(Text.item(hint));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    @Override
    public void onClick(Player player, int slot, ClickType click) {
        switch (slot) {
            case PREV -> openLater(plugin, player, new AuctionBrowseMenu(plugin, viewer, mine, page - 1));
            case NEXT -> openLater(plugin, player, new AuctionBrowseMenu(plugin, viewer, mine, page + 1));
            case REFRESH -> openLater(plugin, player, new AuctionBrowseMenu(plugin, viewer, mine, page));
            case TOGGLE -> openLater(plugin, player, new AuctionBrowseMenu(plugin, viewer, !mine, 0));
            case CLAIM -> {
                plugin.auctions().claim(player);
                openLater(plugin, player, new AuctionBrowseMenu(plugin, viewer, mine, page));
            }
            default -> {
                UUID id = slotToListing.get(slot);
                if (id == null) return;
                if (mine) {
                    plugin.auctions().cancel(player, id);
                    openLater(plugin, player, new AuctionBrowseMenu(plugin, viewer, true, page));
                    return;
                }
                AuctionListing l = plugin.auctions().get(id);
                if (l == null || l.expired()) {
                    Text.send(player, "auction-gone");
                    openLater(plugin, player, new AuctionBrowseMenu(plugin, viewer, false, page));
                } else if (l.seller().equals(player.getUniqueId())) {
                    Text.send(player, "auction-own");
                } else {
                    openLater(plugin, player, new AuctionConfirmMenu(plugin, l, page));
                }
            }
        }
    }
}
