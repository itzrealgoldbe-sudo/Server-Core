package com.yourserver.servercore.auction;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

public record AuctionListing(UUID id, UUID seller, String sellerName, ItemStack item, double price,
                             long createdAt, long expiresAt) {

    public boolean expired() {
        return System.currentTimeMillis() >= expiresAt;
    }

    public long remaining() {
        return Math.max(0, expiresAt - System.currentTimeMillis());
    }
}
