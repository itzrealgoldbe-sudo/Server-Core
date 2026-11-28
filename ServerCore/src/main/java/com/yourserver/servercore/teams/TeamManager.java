package com.yourserver.servercore.teams;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.SavedLocation;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Holds every team, who's in which team, pending invites and team-chat toggles. */
public class TeamManager {

    private final ServerCore plugin;
    private final File file;
    private final Map<String, Team> teams = new ConcurrentHashMap<>();
    private final Map<UUID, Team> byMember = new ConcurrentHashMap<>();
    /** invitee -> (team id -> expiry millis) */
    private final Map<UUID, Map<String, Long>> invites = new HashMap<>();
    private final Set<UUID> teamChat = ConcurrentHashMap.newKeySet();
    private boolean dirty;

    public TeamManager(ServerCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
    }

    // ---------------------------------------------------------------- storage

    public void load() {
        teams.clear();
        byMember.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("teams");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            try {
                NamedTextColor color = NamedTextColor.NAMES.value(s.getString("color", "white"));
                Team team = new Team(s.getString("name", key), UUID.fromString(s.getString("owner", "")),
                        color == null ? NamedTextColor.WHITE : color, s.getBoolean("friendly-fire"), s.getLong("created"));
                for (String m : s.getStringList("members")) team.members().add(UUID.fromString(m));
                for (String o : s.getStringList("officers")) team.officers().add(UUID.fromString(o));
                team.home(SavedLocation.read(s.getConfigurationSection("home")));
                register(team);
            } catch (Exception e) {
                plugin.getLogger().warning("Skipping broken team " + key + ": " + e.getMessage());
            }
        }
        // Older teams may share a color: give each duplicate its own.
        for (Team t : teams.values()) {
            if (colorTaken(t.color(), t)) {
                t.color(freeColor(t));
                dirty = true;
            }
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration yaml = new YamlConfiguration();
        for (Team t : teams.values()) {
            String p = "teams." + t.id() + ".";
            yaml.set(p + "name", t.name());
            yaml.set(p + "color", NamedTextColor.NAMES.key(t.color()));
            yaml.set(p + "owner", t.owner().toString());
            yaml.set(p + "members", t.members().stream().map(UUID::toString).toList());
            yaml.set(p + "officers", t.officers().stream().map(UUID::toString).toList());
            yaml.set(p + "friendly-fire", t.friendlyFire());
            yaml.set(p + "created", t.createdAt());
            if (t.home() != null) t.home().write(yaml.createSection(p + "home"));
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save teams.yml: " + e.getMessage());
        }
    }

    public void markDirty() {
        dirty = true;
    }

    private void register(Team team) {
        teams.put(team.id(), team);
        for (UUID m : team.members()) byMember.put(m, team);
    }

    // ---------------------------------------------------------------- queries

    public Team teamOf(UUID player) {
        return byMember.get(player);
    }

    public Team byName(String name) {
        return name == null ? null : teams.get(name.toLowerCase(Locale.ROOT));
    }

    public Collection<Team> all() {
        return teams.values();
    }

    public boolean sameTeam(UUID a, UUID b) {
        Team t = byMember.get(a);
        return t != null && t == byMember.get(b);
    }

    // ---------------------------------------------------------------- changes

    /** Colors handed out to new teams, in order, so every team looks different in tab and chat. */
    private static final List<NamedTextColor> TEAM_COLORS = List.of(
            NamedTextColor.RED, NamedTextColor.AQUA, NamedTextColor.GREEN, NamedTextColor.LIGHT_PURPLE,
            NamedTextColor.GOLD, NamedTextColor.BLUE, NamedTextColor.YELLOW, NamedTextColor.DARK_AQUA,
            NamedTextColor.DARK_GREEN, NamedTextColor.DARK_PURPLE, NamedTextColor.DARK_RED, NamedTextColor.WHITE,
            NamedTextColor.GRAY, NamedTextColor.DARK_BLUE);

    public boolean colorTaken(NamedTextColor color, Team except) {
        for (Team t : teams.values()) if (t != except && t.color() == color) return true;
        return false;
    }

    private NamedTextColor freeColor(Team except) {
        for (NamedTextColor c : TEAM_COLORS) if (!colorTaken(c, except)) return c;
        return TEAM_COLORS.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(TEAM_COLORS.size()));
    }

    public Team create(String name, UUID owner) {
        NamedTextColor color = freeColor(null);
        Team team = new Team(name, owner, color,
                plugin.getConfig().getBoolean("teams.friendly-fire-default", false), System.currentTimeMillis());
        register(team);
        invites.remove(owner);
        dirty = true;
        return team;
    }

    public void disband(Team team) {
        teams.remove(team.id());
        for (UUID m : team.members()) {
            byMember.remove(m);
            teamChat.remove(m);
        }
        for (Map<String, Long> map : invites.values()) map.remove(team.id());
        dirty = true;
    }

    public void addMember(Team team, UUID player) {
        team.members().add(player);
        byMember.put(player, team);
        invites.remove(player);
        dirty = true;
    }

    public void removeMember(Team team, UUID player) {
        team.members().remove(player);
        team.officers().remove(player);
        byMember.remove(player);
        teamChat.remove(player);
        dirty = true;
    }

    public void rename(Team team, String newName) {
        teams.remove(team.id());
        team.name(newName);
        teams.put(team.id(), team);
        dirty = true;
    }

    // ---------------------------------------------------------------- invites

    public void invite(Team team, UUID player) {
        long expiry = System.currentTimeMillis() + plugin.getConfig().getLong("teams.invite-expire-seconds", 120) * 1000L;
        invites.computeIfAbsent(player, k -> new HashMap<>()).put(team.id(), expiry);
    }

    public boolean hasInvite(UUID player, Team team) {
        Map<String, Long> map = invites.get(player);
        if (map == null) return false;
        Long expiry = map.get(team.id());
        return expiry != null && expiry > System.currentTimeMillis();
    }

    public List<String> invitesFor(UUID player) {
        List<String> out = new ArrayList<>();
        Map<String, Long> map = invites.get(player);
        if (map == null) return out;
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Long> e : map.entrySet()) {
            Team t = teams.get(e.getKey());
            if (t != null && e.getValue() > now) out.add(t.name());
        }
        return out;
    }

    // ---------------------------------------------------------------- team chat

    public boolean toggleTeamChat(UUID player) {
        if (teamChat.remove(player)) return false;
        teamChat.add(player);
        return true;
    }

    public boolean inTeamChat(UUID player) {
        return teamChat.contains(player);
    }
}
