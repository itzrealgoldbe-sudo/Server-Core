package com.yourserver.servercore.auction;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public class AuctionCommand implements TabExecutor {

    private final ServerCore plugin;

    public AuctionCommand(ServerCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Text.send(sender, "players-only");
            return true;
        }
        if (args.length == 0) {
            new AuctionBrowseMenu(plugin, player.getUniqueId(), false, 0).open(player);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "sell", "list" -> {
                if (args.length < 2) {
                    Text.send(player, "auction-usage");
                    return true;
                }
                Double price = Text.parseAmount(args[1]);
                if (price == null) {
                    Text.send(player, "invalid-amount");
                    return true;
                }
                plugin.auctions().list(player, price);
            }
            case "mine", "listings" -> new AuctionBrowseMenu(plugin, player.getUniqueId(), true, 0).open(player);
            case "claim", "collect" -> plugin.auctions().claim(player);
            default -> Text.send(player, "auction-usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        String a = args[0].toLowerCase(Locale.ROOT);
        return List.of("sell", "mine", "claim").stream().filter(s -> s.startsWith(a)).toList();
    }
}
