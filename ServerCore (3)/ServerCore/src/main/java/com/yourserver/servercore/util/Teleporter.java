package com.yourserver.servercore.util;

import com.yourserver.servercore.ServerCore;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Teleports with a warmup that cancels if the player moves. Used by homes and team homes. */
public class Teleporter implements Listener {

    private final ServerCore plugin;
    private final Map<UUID, BukkitTask> pending = new HashMap<>();

    public Teleporter(ServerCore plugin) {
        this.plugin = plugin;
    }

    public void teleport(Player player, Location to, String doneMessage, TagResolver... resolvers) {
        cancel(player.getUniqueId());
        int delay = plugin.getConfig().getInt("teleport.delay-seconds", 3);
        if (delay <= 0 || player.hasPermission("servercore.teleport.bypassdelay")) {
            player.teleportAsync(to);
            Text.send(player, doneMessage, resolvers);
            return;
        }
        Text.send(player, "teleport-warmup", Text.ph("seconds", delay));
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pending.remove(player.getUniqueId());
            if (!player.isOnline()) return;
            player.teleportAsync(to);
            Text.send(player, doneMessage, resolvers);
        }, delay * 20L);
        pending.put(player.getUniqueId(), task);
    }

    /** Cancels a pending warmup (e.g. when the player gets combat tagged). */
    public void cancelPending(Player player) {
        if (cancel(player.getUniqueId())) Text.send(player, "teleport-cancelled-combat");
    }

    private boolean cancel(UUID id) {
        BukkitTask task = pending.remove(id);
        if (task == null) return false;
        task.cancel();
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!pending.containsKey(event.getPlayer().getUniqueId())) return;
        Location from = event.getFrom(), to = event.getTo();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()) return;
        if (cancel(event.getPlayer().getUniqueId())) Text.send(event.getPlayer(), "teleport-cancelled");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer().getUniqueId());
    }
}
