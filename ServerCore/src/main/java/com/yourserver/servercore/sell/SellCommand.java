package com.yourserver.servercore.sell;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public class SellCommand implements TabExecutor {

    private final ServerCore plugin;

    public SellCommand(ServerCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Text.send(sender, "players-only");
            return true;
        }
        if (args.length == 0) {
            new SellMenu(plugin).open(player);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "hand" -> plugin.sellService().sellHand(player).report(player);
            case "all" -> plugin.sellService().sellAll(player).report(player);
            default -> Text.send(player, "sell-usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        String a = args[0].toLowerCase(Locale.ROOT);
        return List.of("hand", "all").stream().filter(s -> s.startsWith(a)).toList();
    }
}
