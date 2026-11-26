package com.yourserver.servercore.staff;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** /vanish, /freeze, /invsee */
public class StaffManager implements TabExecutor, Listener {

    private static final String SEE_VANISHED = "servercore.vanish.see";

    private final ServerCore plugin;
    private final Set<UUID> vanished = new HashSet<>();
    private final Set<UUID> frozen = new HashSet<>();
    private final Set<UUID> viewOnly = new HashSet<>();

    public StaffManager(ServerCore plugin) {
        this.plugin = plugin;
    }

    public boolean isVanished(UUID id) {
        return vanished.contains(id);
    }

    /** Online players that regular players can see (for the scoreboard). */
    public int visibleOnline() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) if (!vanished.contains(p.getUniqueId())) n++;
        return n;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "vanish" -> vanish(sender, args);
            case "freeze" -> freeze(sender, args);
            case "invsee" -> invsee(sender, args);
            default -> { return false; }
        }
        return true;
    }

    // ---------------------------------------------------------------- vanish

    private void vanish(CommandSender sender, String[] args) {
        Player target;
        if (args.length > 0 && sender.hasPermission("servercore.vanish.others")) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                Text.send(sender, "team-player-offline", Text.ph("player", args[0]));
                return;
            }
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            Text.send(sender, "players-only");
            return;
        }
        boolean nowVanished = !vanished.remove(target.getUniqueId());
        if (nowVanished) vanished.add(target.getUniqueId());
        applyVisibility(target);

        if (plugin.getConfig().getBoolean("vanish.fake-join-leave", true)) {
            Component fake = Text.parse(plugin.getConfig().getString(nowVanished ? "vanish.fake-leave" : "vanish.fake-join", ""),
                    Text.ph("player", target.getName()));
            for (Player o : Bukkit.getOnlinePlayers()) if (!o.hasPermission(SEE_VANISHED)) o.sendMessage(fake);
        }
        Text.send(target, nowVanished ? "vanish-on" : "vanish-off");
        if (sender != target) Text.send(sender, nowVanished ? "vanish-on-other" : "vanish-off-other", Text.ph("player", target.getName()));
    }

    private void applyVisibility(Player target) {
        boolean hide = vanished.contains(target.getUniqueId());
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(target)) continue;
            if (hide && !o.hasPermission(SEE_VANISHED)) o.hidePlayer(plugin, target);
            else o.showPlayer(plugin, target);
        }
        target.setSilent(hide);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        Player joiner = event.getPlayer();
        if (!joiner.hasPermission(SEE_VANISHED)) {
            for (UUID id : vanished) {
                Player v = Bukkit.getPlayer(id);
                if (v != null) joiner.hidePlayer(plugin, v);
            }
        }
        if (vanished.contains(joiner.getUniqueId())) {
            event.joinMessage(null);
            applyVisibility(joiner);
            Text.send(joiner, "vanish-still");
        }
        if (frozen.contains(joiner.getUniqueId())) showFrozen(joiner);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        viewOnly.remove(p.getUniqueId());
        if (vanished.contains(p.getUniqueId())) event.quitMessage(null);
        if (frozen.contains(p.getUniqueId())) {
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o.hasPermission("servercore.freeze")) Text.send(o, "freeze-logout", Text.ph("player", p.getName()));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player p && vanished.contains(p.getUniqueId())) event.setCancelled(true);
    }

    // ---------------------------------------------------------------- freeze

    private void freeze(CommandSender sender, String[] args) {
        if (args.length == 0) {
            Text.send(sender, "freeze-usage");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            Text.send(sender, "team-player-offline", Text.ph("player", args[0]));
            return;
        }
        if (frozen.remove(target.getUniqueId())) {
            target.clearTitle();
            Text.send(target, "freeze-you-unfrozen");
            Text.send(sender, "freeze-unfrozen", Text.ph("player", target.getName()));
            return;
        }
        if (target.hasPermission("servercore.freeze.bypass")) {
            Text.send(sender, "freeze-cannot", Text.ph("player", target.getName()));
            return;
        }
        frozen.add(target.getUniqueId());
        showFrozen(target);
        Text.send(sender, "freeze-frozen", Text.ph("player", target.getName()));
    }

    private void showFrozen(Player p) {
        p.showTitle(Title.title(
                Text.parse(plugin.getConfig().getString("freeze.title", "<red><bold>FROZEN")),
                Text.parse(plugin.getConfig().getString("freeze.subtitle", "<gray>Don't log out")),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(60), Duration.ofMillis(500))));
        Text.send(p, "freeze-you-frozen");
    }

    private boolean isFrozen(Player p) {
        return frozen.contains(p.getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!isFrozen(event.getPlayer())) return;
        Location from = event.getFrom(), to = event.getTo();
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) return;
        Location back = from.clone();
        back.setYaw(to.getYaw());
        back.setPitch(to.getPitch());
        event.setTo(back);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && isFrozen(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        Player attacker = event.getDamager() instanceof Player p ? p
                : event.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player p2 ? p2 : null;
        if (attacker != null && isFrozen(attacker)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!isFrozen(event.getPlayer())) return;
        String cmd = event.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (plugin.getConfig().getStringList("freeze.allowed-commands").contains(cmd)) return;
        event.setCancelled(true);
        Text.send(event.getPlayer(), "freeze-no-commands");
    }

    // ---------------------------------------------------------------- invsee

    private void invsee(CommandSender sender, String[] args) {
        if (!(sender instanceof Player viewer)) {
            Text.send(sender, "players-only");
            return;
        }
        if (args.length == 0) {
            Text.send(viewer, "invsee-usage");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            Text.send(viewer, "team-player-offline", Text.ph("player", args[0]));
            return;
        }
        boolean ender = args.length > 1 && (args[1].equalsIgnoreCase("ender") || args[1].equalsIgnoreCase("ec"));
        if (viewer.hasPermission("servercore.invsee.modify")) viewOnly.remove(viewer.getUniqueId());
        else viewOnly.add(viewer.getUniqueId());
        viewer.openInventory(ender ? target.getEnderChest() : target.getInventory());
        Text.send(viewer, ender ? "invsee-ender" : "invsee-open", Text.ph("player", target.getName()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvClick(InventoryClickEvent event) {
        if (viewOnly.contains(event.getWhoClicked().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvDrag(InventoryDragEvent event) {
        if (viewOnly.contains(event.getWhoClicked().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onInvClose(InventoryCloseEvent event) {
        viewOnly.remove(event.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- tab

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) Bukkit.getOnlinePlayers().forEach(o -> out.add(o.getName()));
        else if (args.length == 2 && command.getName().equalsIgnoreCase("invsee")) out.add("ender");
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
