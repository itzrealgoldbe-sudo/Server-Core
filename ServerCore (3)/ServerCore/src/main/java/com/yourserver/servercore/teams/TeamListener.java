package com.yourserver.servercore.teams;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/** Team chat, chat tags and friendly-fire protection. */
public class TeamListener implements Listener {

    private final ServerCore plugin;

    public TeamListener(ServerCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Team team = plugin.teams().teamOf(player.getUniqueId());
        if (team == null) return;

        // Team chat mode: send only to the team. Hop to the main thread to be safe.
        if (plugin.teams().inTeamChat(player.getUniqueId())) {
            event.setCancelled(true);
            Component message = event.message();
            Bukkit.getScheduler().runTask(plugin, () -> TeamCommand.sendTeamChat(plugin, team, player, message));
            return;
        }

        // Normal chat: put the team tag in front of the player's name.
        if (!plugin.getConfig().getBoolean("teams.chat-tag", true)) return;
        Component tag = Text.parse(plugin.getConfig().getString("teams.chat-tag-format", "<gray>[<team><gray>] "),
                Text.comp("team", team.displayTag()));
        ChatRenderer original = event.renderer();
        event.renderer((source, displayName, message, viewer) ->
                original.render(source, tag.append(displayName), message, viewer));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = attacker(event.getDamager());
        if (attacker == null || attacker.equals(victim)) return;
        Team team = plugin.teams().teamOf(attacker.getUniqueId());
        if (team == null || team.friendlyFire()) return;
        if (plugin.teams().sameTeam(attacker.getUniqueId(), victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }
}
