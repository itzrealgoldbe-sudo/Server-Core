package com.yourserver.servercore.combat;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Combat tag: PvP tags both players; logging out while tagged kills you. */
public class CombatManager implements Listener {

    private final ServerCore plugin;
    private final Map<UUID, Long> tagged = new HashMap<>();

    public CombatManager(ServerCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("combat.enabled", true);
    }

    public boolean isTagged(Player p) {
        Long until = tagged.get(p.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    private void tag(Player p) {
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        if (plugin.staff().isVanished(p.getUniqueId()) || p.hasPermission("servercore.combat.bypass")) return;
        boolean wasTagged = isTagged(p);
        tagged.put(p.getUniqueId(), System.currentTimeMillis() + plugin.getConfig().getLong("combat.tag-seconds", 15) * 1000L);
        if (!wasTagged) {
            Text.send(p, "combat-tagged");
            plugin.teleporter().cancelPending(p);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!enabled() || !(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) attacker = p;
        else if (event.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player p) attacker = p;
        if (attacker == null || attacker.equals(victim)) return;
        tag(victim);
        tag(attacker);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = tagged.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            long left = e.getValue() - now;
            if (left <= 0) {
                it.remove();
                Text.send(p, "combat-untagged");
                p.sendActionBar(net.kyori.adventure.text.Component.empty());
            } else {
                p.sendActionBar(Text.parse(plugin.getConfig().getString("combat.actionbar", "<red>Combat: <white><seconds>s"),
                        Text.ph("seconds", (left + 999) / 1000)));
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (!isTagged(p)) return;
        String msg = event.getMessage().substring(1).toLowerCase(Locale.ROOT).trim();
        for (String blocked : plugin.getConfig().getStringList("combat.blocked-commands")) {
            String b = blocked.toLowerCase(Locale.ROOT).trim();
            if (msg.equals(b) || msg.startsWith(b + " ")) {
                event.setCancelled(true);
                Text.send(p, "combat-command-blocked");
                return;
            }
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        tagged.remove(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        if (!isTagged(p)) {
            tagged.remove(p.getUniqueId());
            return;
        }
        tagged.remove(p.getUniqueId());
        // Only punish people who chose to leave, not server kicks/restarts.
        if (event.getReason() != PlayerQuitEvent.QuitReason.DISCONNECTED) return;
        if (!plugin.getConfig().getBoolean("combat.kill-on-logout", true)) return;
        p.setHealth(0);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!o.equals(p)) Text.send(o, "combat-logged", Text.ph("player", p.getName()));
        }
    }
}
