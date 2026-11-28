package com.yourserver.servercore.teams;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.SavedLocation;
import com.yourserver.servercore.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** /team <create|disband|invite|join|leave|kick|promote|demote|transfer|info|list|chat|sethome|home|pvp|color|rename> */
public class TeamCommand implements TabExecutor {

    private static final List<String> SUBS = List.of("create", "disband", "invite", "join", "leave", "kick",
            "promote", "demote", "transfer", "info", "list", "chat", "sethome", "home", "pvp", "color", "rename");

    private final ServerCore plugin;

    public TeamCommand(ServerCore plugin) {
        this.plugin = plugin;
    }

    private TeamManager tm() {
        return plugin.teams();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            Text.send(sender, "players-only");
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String arg = args.length > 1 ? args[1] : null;
        switch (sub) {
            case "create" -> create(p, arg);
            case "disband" -> disband(p);
            case "invite" -> invite(p, arg);
            case "join", "accept" -> join(p, arg);
            case "leave" -> leave(p);
            case "kick" -> kick(p, arg);
            case "promote" -> promote(p, arg, true);
            case "demote" -> promote(p, arg, false);
            case "transfer" -> transfer(p, arg);
            case "info" -> info(p, arg);
            case "list" -> list(p);
            case "chat", "c" -> chat(p, Arrays.copyOfRange(args, 1, args.length));
            case "sethome" -> setHome(p);
            case "home" -> home(p);
            case "pvp", "ff" -> pvp(p);
            case "color", "colour" -> color(p, arg);
            case "rename" -> rename(p, arg);
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        for (String line : plugin.getConfig().getStringList("teams.help")) p.sendMessage(Text.parse(line));
    }

    // ---------------------------------------------------------------- helpers

    private Team requireTeam(Player p) {
        Team t = tm().teamOf(p.getUniqueId());
        if (t == null) Text.send(p, "team-not-in-team");
        return t;
    }

    private Team requireOfficer(Player p) {
        Team t = requireTeam(p);
        if (t != null && !t.isOfficer(p.getUniqueId())) {
            Text.send(p, "team-not-officer");
            return null;
        }
        return t;
    }

    private Team requireOwner(Player p) {
        Team t = requireTeam(p);
        if (t != null && !t.isOwner(p.getUniqueId())) {
            Text.send(p, "team-not-owner");
            return null;
        }
        return t;
    }

    private String validName(Player p, String name) {
        int min = plugin.getConfig().getInt("teams.name-min-length", 3);
        int max = plugin.getConfig().getInt("teams.name-max-length", 12);
        if (name == null || !Pattern.matches("[A-Za-z0-9_]{" + min + "," + max + "}", name)) {
            Text.send(p, "team-invalid-name", Text.ph("min", min), Text.ph("max", max));
            return null;
        }
        if (tm().byName(name) != null) {
            Text.send(p, "team-name-taken", Text.ph("team", name));
            return null;
        }
        return name;
    }

    private OfflinePlayer findMember(Player p, Team team, String name) {
        if (name == null) {
            Text.send(p, "team-usage-player");
            return null;
        }
        for (UUID id : team.members()) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            if (name.equalsIgnoreCase(op.getName())) return op;
        }
        Text.send(p, "team-not-member", Text.ph("player", name));
        return null;
    }

    /** Message every online member of the team. */
    public static void broadcast(Team team, String key, net.kyori.adventure.text.minimessage.tag.resolver.TagResolver... r) {
        for (UUID id : team.members()) {
            Player m = Bukkit.getPlayer(id);
            if (m != null) Text.send(m, key, r);
        }
    }

    private static String name(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    // ---------------------------------------------------------------- subcommands

    private void create(Player p, String name) {
        if (tm().teamOf(p.getUniqueId()) != null) {
            Text.send(p, "team-already-in-team");
            return;
        }
        if (validName(p, name) == null) return;
        double cost = plugin.getConfig().getDouble("teams.create-cost", 0);
        if (cost > 0 && !plugin.economy().withdraw(p.getUniqueId(), cost)) {
            Text.send(p, "not-enough-money", Text.ph("amount", Text.money(cost)));
            return;
        }
        Team t = tm().create(name, p.getUniqueId());
        Text.send(p, "team-created", Text.comp("team", t.displayTag()));
    }

    private void disband(Player p) {
        Team t = requireOwner(p);
        if (t == null) return;
        broadcast(t, "team-disbanded", Text.comp("team", t.displayTag()));
        tm().disband(t);
    }

    private void invite(Player p, String targetName) {
        Team t = requireOfficer(p);
        if (t == null) return;
        Player target = targetName == null ? null : Bukkit.getPlayerExact(targetName);
        if (target == null) {
            Text.send(p, "team-player-offline", Text.ph("player", targetName == null ? "?" : targetName));
            return;
        }
        if (tm().teamOf(target.getUniqueId()) != null) {
            Text.send(p, "team-target-in-team", Text.ph("player", target.getName()));
            return;
        }
        int max = plugin.getConfig().getInt("teams.max-members", 8);
        if (t.members().size() >= max) {
            Text.send(p, "team-full", Text.ph("max", max));
            return;
        }
        tm().invite(t, target.getUniqueId());
        Text.send(p, "team-invite-sent", Text.ph("player", target.getName()));
        Component accept = Text.parse(plugin.getConfig().getString("messages.team-accept-button", "<green>[ACCEPT]"))
                .clickEvent(ClickEvent.runCommand("/team join " + t.name()))
                .hoverEvent(HoverEvent.showText(Component.text("Join " + t.name())));
        Text.send(target, "team-invite-received", Text.ph("player", p.getName()),
                Text.comp("team", t.displayTag()), Text.comp("accept", accept));
    }

    private void join(Player p, String teamName) {
        if (tm().teamOf(p.getUniqueId()) != null) {
            Text.send(p, "team-already-in-team");
            return;
        }
        if (teamName == null) {
            List<String> inv = tm().invitesFor(p.getUniqueId());
            if (inv.size() != 1) {
                Text.send(p, inv.isEmpty() ? "team-no-invite" : "team-usage-join");
                return;
            }
            teamName = inv.get(0);
        }
        Team t = tm().byName(teamName);
        if (t == null || !tm().hasInvite(p.getUniqueId(), t)) {
            Text.send(p, "team-no-invite");
            return;
        }
        int max = plugin.getConfig().getInt("teams.max-members", 8);
        if (t.members().size() >= max) {
            Text.send(p, "team-full", Text.ph("max", max));
            return;
        }
        tm().addMember(t, p.getUniqueId());
        broadcast(t, "team-joined", Text.ph("player", p.getName()), Text.comp("team", t.displayTag()));
    }

    private void leave(Player p) {
        Team t = requireTeam(p);
        if (t == null) return;
        if (t.isOwner(p.getUniqueId())) {
            Text.send(p, "team-owner-cannot-leave");
            return;
        }
        tm().removeMember(t, p.getUniqueId());
        Text.send(p, "team-left", Text.comp("team", t.displayTag()));
        broadcast(t, "team-member-left", Text.ph("player", p.getName()));
    }

    private void kick(Player p, String targetName) {
        Team t = requireOfficer(p);
        if (t == null) return;
        OfflinePlayer target = findMember(p, t, targetName);
        if (target == null) return;
        UUID id = target.getUniqueId();
        if (id.equals(p.getUniqueId()) || t.isOwner(id) || (t.officers().contains(id) && !t.isOwner(p.getUniqueId()))) {
            Text.send(p, "team-cannot-kick");
            return;
        }
        tm().removeMember(t, id);
        broadcast(t, "team-kicked", Text.ph("player", name(id)));
        Player online = target.getPlayer();
        if (online != null) Text.send(online, "team-you-were-kicked", Text.comp("team", t.displayTag()));
    }

    private void promote(Player p, String targetName, boolean promote) {
        Team t = requireOwner(p);
        if (t == null) return;
        OfflinePlayer target = findMember(p, t, targetName);
        if (target == null || t.isOwner(target.getUniqueId())) return;
        if (promote) t.officers().add(target.getUniqueId());
        else t.officers().remove(target.getUniqueId());
        tm().markDirty();
        broadcast(t, promote ? "team-promoted" : "team-demoted", Text.ph("player", name(target.getUniqueId())));
    }

    private void transfer(Player p, String targetName) {
        Team t = requireOwner(p);
        if (t == null) return;
        OfflinePlayer target = findMember(p, t, targetName);
        if (target == null || t.isOwner(target.getUniqueId())) return;
        t.officers().add(p.getUniqueId());
        t.owner(target.getUniqueId());
        tm().markDirty();
        broadcast(t, "team-transferred", Text.ph("player", name(target.getUniqueId())));
    }

    private void info(Player p, String teamName) {
        Team t;
        if (teamName == null) {
            t = requireTeam(p);
            if (t == null) return;
        } else {
            t = tm().byName(teamName);
            if (t == null) {
                Player byPlayer = Bukkit.getPlayerExact(teamName);
                if (byPlayer != null) t = tm().teamOf(byPlayer.getUniqueId());
            }
            if (t == null) {
                Text.send(p, "team-not-found", Text.ph("team", teamName));
                return;
            }
        }
        List<String> officers = new ArrayList<>(), members = new ArrayList<>();
        for (UUID id : t.members()) {
            if (t.isOwner(id)) continue;
            String n = (Bukkit.getPlayer(id) != null ? "<green>" : "<gray>") + name(id);
            if (t.officers().contains(id)) officers.add(n);
            else members.add(n);
        }
        String none = "<dark_gray>none";
        for (String line : plugin.getConfig().getStringList("teams.info")) {
            p.sendMessage(Text.parse(line,
                    Text.comp("team", t.displayTag()),
                    Text.ph("owner", name(t.owner())),
                    Text.comp("officers", Text.parse(officers.isEmpty() ? none : String.join("<gray>, ", officers))),
                    Text.comp("members", Text.parse(members.isEmpty() ? none : String.join("<gray>, ", members))),
                    Text.ph("size", t.members().size()),
                    Text.ph("max", plugin.getConfig().getInt("teams.max-members", 8)),
                    Text.ph("pvp", t.friendlyFire() ? "on" : "off"),
                    Text.ph("home", t.home() == null ? "not set" : "set")));
        }
    }

    private void list(Player p) {
        List<Team> all = new ArrayList<>(tm().all());
        if (all.isEmpty()) {
            Text.send(p, "team-list-empty");
            return;
        }
        all.sort(Comparator.comparingInt((Team t) -> t.members().size()).reversed());
        Text.send(p, "team-list-header", Text.ph("count", all.size()));
        for (Team t : all) {
            long online = t.members().stream().filter(id -> Bukkit.getPlayer(id) != null).count();
            Text.send(p, "team-list-entry", Text.comp("team", t.displayTag()), Text.ph("size", t.members().size()),
                    Text.ph("online", online), Text.ph("owner", name(t.owner())));
        }
    }

    private void chat(Player p, String[] words) {
        Team t = requireTeam(p);
        if (t == null) return;
        if (words.length == 0) {
            boolean on = tm().toggleTeamChat(p.getUniqueId());
            Text.send(p, on ? "team-chat-on" : "team-chat-off");
            return;
        }
        sendTeamChat(plugin, t, p, Component.text(String.join(" ", words)));
    }

    public static void sendTeamChat(ServerCore plugin, Team team, Player from, Component message) {
        Component line = Text.parse(plugin.getConfig().getString("teams.chat-format", "<yellow>[Team] <player>: <message>"),
                Text.ph("player", from.getName()), Text.comp("team", team.displayTag()), Text.comp("message", message));
        for (UUID id : team.members()) {
            Player m = Bukkit.getPlayer(id);
            if (m != null) m.sendMessage(line);
        }
        Bukkit.getConsoleSender().sendMessage(line);
    }

    private void setHome(Player p) {
        Team t = requireOfficer(p);
        if (t == null) return;
        t.home(SavedLocation.of(p.getLocation()));
        tm().markDirty();
        broadcast(t, "team-home-set", Text.ph("player", p.getName()));
    }

    private void home(Player p) {
        Team t = requireTeam(p);
        if (t == null) return;
        Location loc = t.home() == null ? null : t.home().toLocation();
        if (loc == null) {
            Text.send(p, "team-home-none");
            return;
        }
        plugin.teleporter().teleport(p, loc, "team-home-teleported");
    }

    private void pvp(Player p) {
        Team t = requireOfficer(p);
        if (t == null) return;
        t.friendlyFire(!t.friendlyFire());
        tm().markDirty();
        broadcast(t, t.friendlyFire() ? "team-pvp-on" : "team-pvp-off", Text.ph("player", p.getName()));
    }

    private void color(Player p, String colorName) {
        Team t = requireOwner(p);
        if (t == null) return;
        NamedTextColor color = colorName == null ? null : NamedTextColor.NAMES.value(colorName.toLowerCase(Locale.ROOT));
        if (color == null) {
            Text.send(p, "team-bad-color", Text.ph("colors", String.join(", ", NamedTextColor.NAMES.keys())));
            return;
        }
        if (tm().colorTaken(color, t)) {
            Text.send(p, "team-color-taken");
            return;
        }
        t.color(color);
        tm().markDirty();
        broadcast(t, "team-color-changed", Text.comp("team", t.displayTag()));
    }

    private void rename(Player p, String newName) {
        Team t = requireOwner(p);
        if (t == null) return;
        if (newName != null && newName.equalsIgnoreCase(t.name())) {
            tm().rename(t, newName); // only changing capitalisation
        } else {
            if (validName(p, newName) == null) return;
            tm().rename(t, newName);
        }
        broadcast(t, "team-renamed", Text.comp("team", t.displayTag()));
    }

    // ---------------------------------------------------------------- tab complete

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(SUBS);
        } else if (args.length == 2 && sender instanceof Player p) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            Team t = tm().teamOf(p.getUniqueId());
            switch (sub) {
                case "invite" -> Bukkit.getOnlinePlayers().forEach(o -> out.add(o.getName()));
                case "kick", "promote", "demote", "transfer" -> {
                    if (t != null) for (UUID id : t.members()) out.add(name(id));
                }
                case "join", "accept" -> out.addAll(tm().invitesFor(p.getUniqueId()));
                case "info" -> tm().all().forEach(team -> out.add(team.name()));
                case "color", "colour" -> out.addAll(NamedTextColor.NAMES.keys());
                default -> {}
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
