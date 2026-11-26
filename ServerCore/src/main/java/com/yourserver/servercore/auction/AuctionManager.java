package com.yourserver.servercore.auction;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Stores listings, expired/returned items and offline earnings in auctions.yml. */
public class AuctionManager {

    private static final String LIMIT_PERM = "servercore.auction.limit.";

    private final ServerCore plugin;
    private final File file;
    private final Map<UUID, AuctionListing> listings = new LinkedHashMap<>();
    private final Map<UUID, List<ItemStack>> returns = new HashMap<>();
    private final Map<UUID, Double> offlineEarnings = new HashMap<>();
    private boolean dirty;

    public AuctionManager(ServerCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "auctions.yml");
    }

    // ---------------------------------------------------------------- storage

    public void load() {
        listings.clear();
        returns.clear();
        offlineEarnings.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);

        ConfigurationSection ls = yaml.getConfigurationSection("listings");
        if (ls != null) {
            for (String key : ls.getKeys(false)) {
                ConfigurationSection s = ls.getConfigurationSection(key);
                if (s == null) continue;
                try {
                    ItemStack item = decode(s.getString("item"));
                    if (item == null) continue;
                    UUID id = UUID.fromString(key);
                    listings.put(id, new AuctionListing(id, UUID.fromString(s.getString("seller", "")),
                            s.getString("seller-name", "?"), item, s.getDouble("price"),
                            s.getLong("created"), s.getLong("expires")));
                } catch (Exception e) {
                    plugin.getLogger().warning("Skipping broken auction " + key + ": " + e.getMessage());
                }
            }
        }

        ConfigurationSection rs = yaml.getConfigurationSection("returns");
        if (rs != null) {
            for (String key : rs.getKeys(false)) {
                try {
                    List<ItemStack> items = new ArrayList<>();
                    for (String b64 : rs.getStringList(key)) {
                        ItemStack item = decode(b64);
                        if (item != null) items.add(item);
                    }
                    if (!items.isEmpty()) returns.put(UUID.fromString(key), items);
                } catch (Exception e) {
                    plugin.getLogger().warning("Skipping broken return entry " + key);
                }
            }
        }

        ConfigurationSection es = yaml.getConfigurationSection("earnings");
        if (es != null) {
            for (String key : es.getKeys(false)) {
                try {
                    offlineEarnings.put(UUID.fromString(key), es.getDouble(key));
                } catch (IllegalArgumentException ignored) {}
            }
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration yaml = new YamlConfiguration();
        for (AuctionListing l : listings.values()) {
            String p = "listings." + l.id() + ".";
            yaml.set(p + "seller", l.seller().toString());
            yaml.set(p + "seller-name", l.sellerName());
            yaml.set(p + "price", l.price());
            yaml.set(p + "created", l.createdAt());
            yaml.set(p + "expires", l.expiresAt());
            yaml.set(p + "item", encode(l.item()));
        }
        for (Map.Entry<UUID, List<ItemStack>> e : returns.entrySet()) {
            yaml.set("returns." + e.getKey(), e.getValue().stream().map(AuctionManager::encode).toList());
        }
        for (Map.Entry<UUID, Double> e : offlineEarnings.entrySet()) {
            yaml.set("earnings." + e.getKey(), e.getValue());
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save auctions.yml: " + e.getMessage());
        }
    }

    private static String encode(ItemStack item) {
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    private static ItemStack decode(String b64) {
        if (b64 == null || b64.isEmpty()) return null;
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(b64));
    }

    // ---------------------------------------------------------------- queries

    public AuctionListing get(UUID id) {
        return listings.get(id);
    }

    /** Active listings, newest first. */
    public List<AuctionListing> active() {
        List<AuctionListing> list = new ArrayList<>();
        for (AuctionListing l : listings.values()) if (!l.expired()) list.add(l);
        Collections.reverse(list);
        return list;
    }

    public List<AuctionListing> bySeller(UUID seller) {
        List<AuctionListing> list = new ArrayList<>();
        for (AuctionListing l : listings.values()) if (l.seller().equals(seller)) list.add(l);
        Collections.reverse(list);
        return list;
    }

    public int countBySeller(UUID seller) {
        int n = 0;
        for (AuctionListing l : listings.values()) if (l.seller().equals(seller)) n++;
        return n;
    }

    public int pendingReturns(UUID owner) {
        List<ItemStack> list = returns.get(owner);
        return list == null ? 0 : list.stream().mapToInt(ItemStack::getAmount).sum();
    }

    public int listingLimit(Player player) {
        int limit = plugin.getConfig().getInt("auction.default-max-listings", 5);
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            String perm = info.getPermission();
            if (!info.getValue() || !perm.startsWith(LIMIT_PERM)) continue;
            try {
                limit = Math.max(limit, Integer.parseInt(perm.substring(LIMIT_PERM.length())));
            } catch (NumberFormatException ignored) {}
        }
        return limit;
    }

    // ---------------------------------------------------------------- actions

    public void list(Player seller, double price) {
        ItemStack hand = seller.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            Text.send(seller, "auction-hold-item");
            return;
        }
        if (plugin.getConfig().getStringList("auction.blacklist").stream()
                .anyMatch(s -> s.equalsIgnoreCase(hand.getType().name()))) {
            Text.send(seller, "auction-blacklisted");
            return;
        }
        double min = plugin.getConfig().getDouble("auction.min-price", 1);
        double max = plugin.getConfig().getDouble("auction.max-price", 1_000_000_000);
        if (price < min || price > max) {
            Text.send(seller, "auction-price-range", Text.ph("min", Text.money(min)), Text.ph("max", Text.money(max)));
            return;
        }
        int limit = listingLimit(seller);
        if (countBySeller(seller.getUniqueId()) >= limit) {
            Text.send(seller, "auction-limit", Text.ph("limit", limit));
            return;
        }
        double fee = Math.round(price * plugin.getConfig().getDouble("auction.listing-fee-percent", 0)) / 100.0;
        if (fee > 0) {
            if (!plugin.economy().withdraw(seller.getUniqueId(), fee)) {
                Text.send(seller, "not-enough-money", Text.ph("amount", Text.money(fee)));
                return;
            }
            Text.send(seller, "auction-fee", Text.ph("amount", Text.money(fee)));
        }

        ItemStack item = hand.clone();
        seller.getInventory().setItemInMainHand(null);
        long now = System.currentTimeMillis();
        long duration = (long) (plugin.getConfig().getDouble("auction.duration-hours", 48) * 3_600_000L);
        UUID id = UUID.randomUUID();
        listings.put(id, new AuctionListing(id, seller.getUniqueId(), seller.getName(), item, price, now, now + duration));
        dirty = true;
        Text.send(seller, "auction-listed", Text.itemName(item), Text.ph("price", Text.money(price)));
    }

    public void buy(Player buyer, UUID listingId) {
        AuctionListing l = listings.get(listingId);
        if (l == null || l.expired()) {
            Text.send(buyer, "auction-gone");
            return;
        }
        if (l.seller().equals(buyer.getUniqueId())) {
            Text.send(buyer, "auction-own");
            return;
        }
        if (!plugin.economy().withdraw(buyer.getUniqueId(), l.price())) {
            Text.send(buyer, "not-enough-money", Text.ph("amount", Text.money(l.price())));
            return;
        }
        listings.remove(listingId);
        dirty = true;

        double tax = l.price() * plugin.getConfig().getDouble("auction.sales-tax-percent", 0) / 100.0;
        double payout = Math.max(0, l.price() - tax);
        plugin.economy().ensureAccount(l.seller());
        plugin.economy().deposit(l.seller(), payout);

        give(buyer, l.item().clone());
        Text.send(buyer, "auction-bought", Text.itemName(l.item()), Text.ph("price", Text.money(l.price())));

        Player seller = Bukkit.getPlayer(l.seller());
        if (seller != null) {
            Text.send(seller, "auction-sold-seller", Text.ph("player", buyer.getName()),
                    Text.itemName(l.item()), Text.ph("amount", Text.money(payout)));
        } else {
            offlineEarnings.merge(l.seller(), payout, Double::sum);
        }
    }

    public void cancel(Player player, UUID listingId) {
        AuctionListing l = listings.get(listingId);
        if (l == null || !l.seller().equals(player.getUniqueId())) {
            Text.send(player, "auction-gone");
            return;
        }
        listings.remove(listingId);
        dirty = true;
        for (ItemStack left : player.getInventory().addItem(l.item().clone()).values()) {
            returns.computeIfAbsent(player.getUniqueId(), k -> new ArrayList<>()).add(left);
        }
        Text.send(player, "auction-cancelled");
    }

    public void claim(Player player) {
        List<ItemStack> list = returns.get(player.getUniqueId());
        if (list == null || list.isEmpty()) {
            Text.send(player, "auction-claim-none");
            return;
        }
        List<ItemStack> stillWaiting = new ArrayList<>();
        int claimed = 0;
        for (ItemStack item : list) {
            int before = item.getAmount();
            Map<Integer, ItemStack> left = player.getInventory().addItem(item.clone());
            int notGiven = left.values().stream().mapToInt(ItemStack::getAmount).sum();
            claimed += before - notGiven;
            stillWaiting.addAll(left.values());
        }
        if (stillWaiting.isEmpty()) returns.remove(player.getUniqueId());
        else returns.put(player.getUniqueId(), stillWaiting);
        dirty = true;
        if (claimed == 0) Text.send(player, "inventory-full");
        else Text.send(player, "auction-claimed", Text.ph("amount", claimed));
    }

    /** Moves expired listings into the seller's claim storage. Runs every minute. */
    public void tickExpiry() {
        Iterator<AuctionListing> it = listings.values().iterator();
        while (it.hasNext()) {
            AuctionListing l = it.next();
            if (!l.expired()) continue;
            it.remove();
            returns.computeIfAbsent(l.seller(), k -> new ArrayList<>()).add(l.item());
            dirty = true;
            Player seller = Bukkit.getPlayer(l.seller());
            if (seller != null) Text.send(seller, "auction-expired", Text.itemName(l.item()));
        }
    }

    /** Tells a joining player about money earned while offline and items to claim. */
    public void notifyJoin(Player player) {
        Double earned = offlineEarnings.remove(player.getUniqueId());
        if (earned != null && earned > 0) {
            dirty = true;
            Text.send(player, "auction-sold-offline", Text.ph("amount", Text.money(earned)));
        }
        int pending = pendingReturns(player.getUniqueId());
        if (pending > 0) Text.send(player, "auction-claim-pending", Text.ph("amount", pending));
    }

    private void give(Player player, ItemStack item) {
        for (ItemStack left : player.getInventory().addItem(item).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
    }
}
