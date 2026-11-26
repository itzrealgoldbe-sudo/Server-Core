package com.yourserver.servercore.scoreboard;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.teams.Team;
import com.yourserver.servercore.util.Text;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-player sidebar. Each line is a team prefix so it updates without flicker. */
public class ScoreboardManager {

    private static final int MAX_LINES = 15;
    private static final String OBJECTIVE = "sc_sidebar";

    private final ServerCore plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final Set<UUID> hidden = new HashSet<>();
    private BukkitTask task;

    public ScoreboardManager(ServerCore plugin) {
        this.plugin = plugin;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("scoreboard.enabled", true);
    }

    public void start() {
        stop();
        for (Player p : Bukkit.getOnlinePlayers()) {
            boards.remove(p.getUniqueId());
            if (enabled()) setup(p);
            else p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        if (!enabled()) return;
        long ticks = Math.max(1, plugin.getConfig().getInt("scoreboard.update-ticks", 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, ticks, ticks);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    public void setup(Player player) {
        if (!enabled() || hidden.contains(player.getUniqueId())) return;
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, Component.empty());
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());
        boards.put(player.getUniqueId(), board);
        player.setScoreboard(board);
        update(player);
    }

    public void remove(Player player) {
        boards.remove(player.getUniqueId());
    }

    /** @return true if the scoreboard is now shown. */
    public boolean toggle(Player player) {
        UUID id = player.getUniqueId();
        if (hidden.remove(id)) {
            setup(player);
            return true;
        }
        hidden.add(id);
        boards.remove(id);
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        return false;
    }

    public void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) update(p);
    }

    private void update(Player player) {
        Scoreboard board = boards.get(player.getUniqueId());
        if (board == null) return;
        Objective objective = board.getObjective(OBJECTIVE);
        if (objective == null) return;

        TagResolver placeholders = placeholders(player);
        objective.displayName(Text.parse(plugin.getConfig().getString("scoreboard.title", ""), placeholders));

        List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
        int size = Math.min(lines.size(), MAX_LINES);
        for (int i = 0; i < MAX_LINES; i++) {
            String entry = "§" + Integer.toHexString(i) + "§r";
            org.bukkit.scoreboard.Team team = board.getTeam("sc_line_" + i);
            if (i < size) {
                if (team == null) {
                    team = board.registerNewTeam("sc_line_" + i);
                    team.addEntry(entry);
                }
                team.prefix(Text.parse(lines.get(i), placeholders));
                objective.getScore(entry).setScore(size - i);
            } else if (team != null) {
                board.resetScores(entry);
                team.unregister();
            }
        }
    }

    private TagResolver placeholders(Player p) {
        Location loc = p.getLocation();
        Team team = plugin.teams().teamOf(p.getUniqueId());
        String dateFormat = plugin.getConfig().getString("scoreboard.date-format", "MM/dd/yy");
        String date;
        try {
            date = new SimpleDateFormat(dateFormat).format(new Date());
        } catch (IllegalArgumentException e) {
            date = "bad date-format";
        }
        return TagResolver.resolver(
                Text.ph("player", p.getName()),
                Text.ph("balance", Text.money(plugin.economy().balance(p.getUniqueId()))),
                Text.ph("online", plugin.staff().visibleOnline()),
                Text.ph("bounty", Text.money(plugin.bounties().bountyOn(p.getUniqueId()))),
                Text.ph("max", Bukkit.getMaxPlayers()),
                Text.ph("world", p.getWorld().getName()),
                Text.ph("ping", p.getPing()),
                Text.ph("kills", (long) plugin.stats().get(p.getUniqueId(), com.yourserver.servercore.stats.StatsManager.Stat.KILLS)),
                Text.ph("deaths", (long) plugin.stats().get(p.getUniqueId(), com.yourserver.servercore.stats.StatsManager.Stat.DEATHS)),
                Text.ph("listings", plugin.auctions().countBySeller(p.getUniqueId())),
                Text.ph("homes", plugin.homes().homes(p.getUniqueId()).size()),
                Text.comp("team", team == null
                        ? Text.parse(plugin.getConfig().getString("teams.no-team-placeholder", "<gray>None"))
                        : team.displayTag()),
                Text.ph("date", date),
                Text.ph("x", loc.getBlockX()),
                Text.ph("y", loc.getBlockY()),
                Text.ph("z", loc.getBlockZ()));
    }
}
