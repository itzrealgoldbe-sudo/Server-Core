package com.yourserver.servercore.staff;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Stops regular players running (or tab-completing) commands that leak server info. */
public class CommandBlocker implements Listener {

    private static final String BYPASS = "servercore.commandblock.bypass";

    private final ServerCore plugin;

    public CommandBlocker(ServerCore plugin) {
        this.plugin = plugin;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("command-blocker.enabled", true);
    }

    private Set<String> blocked() {
        Set<String> set = new HashSet<>();
        for (String s : plugin.getConfig().getStringList("command-blocker.blocked")) set.add(s.toLowerCase(Locale.ROOT));
        return set;
    }

    private boolean blockNamespaced() {
        return plugin.getConfig().getBoolean("command-blocker.block-namespaced", true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (!enabled() || p.hasPermission(BYPASS)) return;

        String label = event.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);

        // Custom /help instead of the default one that lists every plugin's commands.
        if (label.equals("help") || label.equals("?")) {
            List<String> help = plugin.getConfig().getStringList("command-blocker.help");
            if (!help.isEmpty()) {
                event.setCancelled(true);
                for (String line : help) p.sendMessage(Text.parse(line));
                return;
            }
        }

        boolean namespaced = label.contains(":");
        String base = namespaced ? label.substring(label.indexOf(':') + 1) : label;
        if ((namespaced && blockNamespaced()) || blocked().contains(base)) {
            event.setCancelled(true);
            p.sendMessage(Text.parse(plugin.getConfig().getString("command-blocker.message", "<red>Unknown command.")));
        }
    }

    /** Removes blocked commands from the list the client uses for tab-complete. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (!enabled() || event.getPlayer().hasPermission(BYPASS)) return;
        Set<String> blocked = blocked();
        boolean ns = blockNamespaced();
        event.getCommands().removeIf(cmd -> {
            String c = cmd.toLowerCase(Locale.ROOT);
            return (ns && c.contains(":")) || blocked.contains(c);
        });
    }
}
