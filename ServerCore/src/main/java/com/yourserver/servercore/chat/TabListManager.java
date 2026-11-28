package com.yourserver.servercore.chat;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.teams.Team;
import com.yourserver.servercore.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

/** Tab list header/footer and team tags next to names. */
public class TabListManager {

    private final ServerCore plugin;
    private BukkitTask task;

    public TabListManager(ServerCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (task != null) task.cancel();
        task = null;
        if (!plugin.getConfig().getBoolean("tablist.enabled", true)) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
                p.playerListName(null);
            }
            return;
        }
        long ticks = Math.max(10, plugin.getConfig().getInt("tablist.update-ticks", 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 5L, ticks);
    }

    public void updateAll() {
        double tps = Math.min(20.0, Bukkit.getTPS()[0]);
        String tpsColor = tps >= 18 ? "<green>" : tps >= 15 ? "<yellow>" : "<red>";
        String tpsText = String.format("%.1f", tps);
        for (Player p : Bukkit.getOnlinePlayers()) update(p, tpsColor + tpsText);
    }

    private void update(Player p, String tps) {
        int ping = p.getPing();
        String pingColor = ping < 80 ? "<green>" : ping < 150 ? "<yellow>" : "<red>";
        TagResolver r = TagResolver.resolver(
                Text.ph("player", p.getName()),
                Text.ph("online", plugin.staff().visibleOnline()),
                Text.ph("max", Bukkit.getMaxPlayers()),
                Text.comp("ping", Text.parse(pingColor + ping + "ms")),
                Text.comp("tps", Text.parse(tps)),
                Text.ph("balance", Text.money(plugin.economy().balance(p.getUniqueId()))),
                Text.ph("world", p.getWorld().getName()));
        p.sendPlayerListHeaderAndFooter(lines("tablist.header", r), lines("tablist.footer", r));

        Team team = plugin.teams().teamOf(p.getUniqueId());
        if (team != null && plugin.getConfig().getBoolean("tablist.show-team", true)) {
            p.playerListName(Text.parse(plugin.getConfig().getString("tablist.team-format", "<gray>[<team><gray>] <white><player>"),
                    Text.comp("team", team.displayTag()), Text.ph("player", p.getName()),
                    Text.comp("team_name", Component.text(p.getName(), team.color()))));
        } else {
            p.playerListName(null);
        }
    }

    private Component lines(String path, TagResolver r) {
        List<String> list = plugin.getConfig().getStringList(path);
        return Text.parse(String.join("<newline>", list), r);
    }
}
