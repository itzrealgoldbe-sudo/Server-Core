package com.yourserver.servercore.homes;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.SavedLocation;
import com.yourserver.servercore.util.Text;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** /sethome, /home, /delhome, /homes */
public class HomeCommands implements TabExecutor {

    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_-]{1,16}");

    private final ServerCore plugin;

    public HomeCommands(ServerCore plugin) {
        this.plugin = plugin;
    }

    private HomeManager homes() {
        return plugin.homes();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Text.send(sender, "players-only");
            return true;
        }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "sethome" -> setHome(player, args.length > 0 ? args[0] : "home");
            case "home" -> home(player, args.length > 0 ? args[0] : null);
            case "delhome" -> {
                if (args.length == 0) Text.send(player, "delhome-usage");
                else if (homes().delete(player.getUniqueId(), args[0])) Text.send(player, "home-deleted", Text.ph("home", args[0].toLowerCase(Locale.ROOT)));
                else Text.send(player, "home-not-found", Text.ph("home", args[0]));
            }
            case "homes" -> list(player);
            default -> { return false; }
        }
        return true;
    }

    private void setHome(Player player, String name) {
        if (!VALID_NAME.matcher(name).matches()) {
            Text.send(player, "home-invalid-name");
            return;
        }
        Map<String, SavedLocation> current = homes().homes(player.getUniqueId());
        int max = homes().maxHomes(player);
        boolean replacing = current.containsKey(name.toLowerCase(Locale.ROOT));
        if (!replacing && current.size() >= max) {
            Text.send(player, "home-limit", Text.ph("max", max));
            return;
        }
        homes().set(player.getUniqueId(), name, SavedLocation.of(player.getLocation()));
        Text.send(player, "home-set", Text.ph("home", name.toLowerCase(Locale.ROOT)),
                Text.ph("count", homes().homes(player.getUniqueId()).size()), Text.ph("max", max));
    }

    private void home(Player player, String name) {
        Map<String, SavedLocation> all = homes().homes(player.getUniqueId());
        if (all.isEmpty()) {
            Text.send(player, "home-none");
            return;
        }
        if (name == null) {
            if (all.size() == 1) name = all.keySet().iterator().next();
            else if (all.containsKey("home")) name = "home";
            else {
                list(player);
                return;
            }
        }
        SavedLocation saved = homes().get(player.getUniqueId(), name);
        if (saved == null) {
            Text.send(player, "home-not-found", Text.ph("home", name));
            return;
        }
        Location loc = saved.toLocation();
        if (loc == null) {
            Text.send(player, "home-world-missing");
            return;
        }
        plugin.teleporter().teleport(player, loc, "home-teleported", Text.ph("home", name.toLowerCase(Locale.ROOT)));
    }

    private void list(Player player) {
        Map<String, SavedLocation> all = homes().homes(player.getUniqueId());
        if (all.isEmpty()) {
            Text.send(player, "home-none");
            return;
        }
        // Each name is clickable and runs /home <name>
        StringBuilder sb = new StringBuilder();
        for (String name : all.keySet()) {
            if (!sb.isEmpty()) sb.append("<gray>, ");
            sb.append("<click:run_command:'/home ").append(name).append("'><hover:show_text:'<gray>Teleport to ")
                    .append(name).append("'><yellow>").append(name).append("</yellow></hover></click>");
        }
        Text.send(player, "home-list", Text.ph("count", all.size()), Text.ph("max", homes().maxHomes(player)),
                Text.comp("homes", Text.parse(sb.toString())));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) return List.of();
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (!cmd.equals("home") && !cmd.equals("delhome")) return List.of();
        String a = args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String name : homes().homes(player.getUniqueId()).keySet()) if (name.startsWith(a)) out.add(name);
        return out;
    }
}
