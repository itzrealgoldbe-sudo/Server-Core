package com.yourserver.servercore.teleport;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** /tpa, /tpahere, /tpaccept, /tpdeny */
public class TpaManager implements TabExecutor, Listener {

    private record Request(UUID from, boolean here, long expires) {}

    private final ServerCore plugin;
    /** target -> (requester -> request), oldest first */
    private final Map<UUID, LinkedHashMap<UUID, Request>> incoming = new HashMap<>();

    public TpaManager(ServerCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            Text.send(sender, "players-only");
            return true;
        }
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "tpa", "tpahere" -> request(p, args.length > 0 ? args[0] : null, cmd.equals("tpahere"));
            case "tpaccept" -> accept(p, args.length > 0 ? args[0] : null);
            case "tpdeny" -> deny(p, args.length > 0 ? args[0] : null);
            default -> { return false; }
        }
        return true;
    }

    private Player visible(Player viewer, String name) {
        if (name == null) return null;
        Player t = Bukkit.getPlayerExact(name);
        if (t == null || !viewer.canSee(t)) return null;
        return t;
    }

    private void request(Player p, String targetName, boolean here) {
        if (targetName == null) {
            Text.send(p, "tpa-usage");
            return;
        }
        Player target = visible(p, targetName);
        if (target == null) {
            Text.send(p, "team-player-offline", Text.ph("player", targetName));
            return;
        }
        if (target.equals(p)) {
            Text.send(p, "tpa-self");
            return;
        }
        long expireMs = plugin.getConfig().getLong("tpa.expire-seconds", 60) * 1000L;
        incoming.computeIfAbsent(target.getUniqueId(), k -> new LinkedHashMap<>())
                .put(p.getUniqueId(), new Request(p.getUniqueId(), here, System.currentTimeMillis() + expireMs));

        Component accept = Text.parse(plugin.getConfig().getString("tpa.accept-button", "<green>[ACCEPT]"))
                .clickEvent(ClickEvent.runCommand("/tpaccept " + p.getName()));
        Component deny = Text.parse(plugin.getConfig().getString("tpa.deny-button", "<red>[DENY]"))
                .clickEvent(ClickEvent.runCommand("/tpdeny " + p.getName()));
        Text.send(p, "tpa-sent", Text.ph("player", target.getName()));
        Text.send(target, here ? "tpahere-received" : "tpa-received", Text.ph("player", p.getName()),
                Text.comp("accept", accept), Text.comp("deny", deny),
                Text.ph("seconds", expireMs / 1000));
    }

    /** Finds (and removes) a live request to this player, from a named player or the newest one. */
    private Request take(Player target, String fromName) {
        LinkedHashMap<UUID, Request> map = incoming.get(target.getUniqueId());
        if (map == null) return null;
        map.values().removeIf(r -> r.expires() < System.currentTimeMillis());
        Request found = null;
        if (fromName != null) {
            Player from = Bukkit.getPlayerExact(fromName);
            if (from != null) found = map.remove(from.getUniqueId());
        } else if (!map.isEmpty()) {
            List<UUID> keys = new ArrayList<>(map.keySet());
            found = map.remove(keys.get(keys.size() - 1));
        }
        if (map.isEmpty()) incoming.remove(target.getUniqueId());
        return found;
    }

    private void accept(Player target, String fromName) {
        Request r = take(target, fromName);
        Player from = r == null ? null : Bukkit.getPlayer(r.from());
        if (r == null || from == null) {
            Text.send(target, "tpa-none");
            return;
        }
        Text.send(target, "tpa-accepted", Text.ph("player", from.getName()));
        Text.send(from, "tpa-accepted-other", Text.ph("player", target.getName()));
        if (r.here()) {
            plugin.teleporter().teleport(target, from.getLocation(), "tpa-teleported", Text.ph("player", from.getName()));
        } else {
            plugin.teleporter().teleport(from, target.getLocation(), "tpa-teleported", Text.ph("player", target.getName()));
        }
    }

    private void deny(Player target, String fromName) {
        Request r = take(target, fromName);
        if (r == null) {
            Text.send(target, "tpa-none");
            return;
        }
        Player from = Bukkit.getPlayer(r.from());
        Text.send(target, "tpa-denied", Text.ph("player", from == null ? "?" : from.getName()));
        if (from != null) Text.send(from, "tpa-denied-other", Text.ph("player", target.getName()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        incoming.remove(id);
        for (Map<UUID, Request> map : incoming.values()) map.remove(id);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length != 1 || !(sender instanceof Player p)) return out;
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("tpa") || cmd.equals("tpahere")) {
            for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p) && p.canSee(o)) out.add(o.getName());
        } else {
            Map<UUID, Request> map = incoming.get(p.getUniqueId());
            if (map != null) for (UUID id : map.keySet()) {
                Player o = Bukkit.getPlayer(id);
                if (o != null) out.add(o.getName());
            }
        }
        String a = args[0].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(a));
        return out;
    }
}
