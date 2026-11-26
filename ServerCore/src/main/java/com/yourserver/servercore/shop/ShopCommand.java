package com.yourserver.servercore.shop;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class ShopCommand implements CommandExecutor {

    private final ServerCore plugin;

    public ShopCommand(ServerCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Text.send(sender, "players-only");
            return true;
        }
        if (plugin.shop().categories().isEmpty()) {
            Text.send(player, "shop-empty");
            return true;
        }
        new ShopMainMenu(plugin).open(player);
        return true;
    }
}
