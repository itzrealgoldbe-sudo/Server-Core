package com.yourserver.servercore.stats;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.gui.Menu;
import com.yourserver.servercore.stats.StatsManager.Stat;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** /leaderboard — one icon per stat; the tooltip shows the top 10 and your rank. */
public class LeaderboardMenu extends Menu {

    private record Board(Stat stat, Material icon, String name) {}

    private static final List<Board> BOARDS = List.of(
            new Board(Stat.MONEY, Material.GOLD_BLOCK, "<gold><bold>Money"),
            new Board(Stat.KILLS, Material.WITHER_SKELETON_SKULL, "<red><bold>Kills"),
            new Board(Stat.DEATHS, Material.SKELETON_SKULL, "<gray><bold>Deaths"),
            new Board(Stat.PLAYTIME, Material.CLOCK, "<aqua><bold>Playtime"),
            new Board(Stat.BLOCKS_MINED, Material.DIAMOND_ORE, "<blue><bold>Blocks Mined"),
            new Board(Stat.BLOCKS_PLACED, Material.BRICKS, "<yellow><bold>Blocks Placed"),
            new Board(Stat.MOBS_KILLED, Material.ZOMBIE_HEAD, "<dark_green><bold>Mobs Killed"),
            new Board(Stat.MONEY_EARNED, Material.EMERALD, "<green><bold>Money Made Selling"),
            new Board(Stat.MONEY_SPENT, Material.GOLD_INGOT, "<gold><bold>Money Spent in Shop"));

    public LeaderboardMenu(ServerCore plugin, Player viewer) {
        inventory = Bukkit.createInventory(this, 27, Text.parse(plugin.getConfig().getString("leaderboard.title", "Leaderboards")));
        StatsManager stats = plugin.stats();
        String[] medals = {"<gold>", "<white>", "<#cd7f32>"};
        for (int i = 0; i < BOARDS.size(); i++) {
            Board b = BOARDS.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("");
            List<StatsManager.Entry> top = stats.top(b.stat(), 10);
            if (top.isEmpty()) lore.add("<gray>No one yet!");
            for (int r = 0; r < top.size(); r++) {
                StatsManager.Entry e = top.get(r);
                String color = r < 3 ? medals[r] : "<gray>";
                lore.add(color + "#" + (r + 1) + " <white>" + e.name() + " <dark_gray>- <yellow>" + StatsManager.format(b.stat(), e.value()));
            }
            lore.add("");
            int rank = stats.rank(b.stat(), viewer.getUniqueId());
            lore.add("<gray>You: <white>" + (rank < 0 ? "unranked" : "#" + rank) + " <dark_gray>- <yellow>"
                    + StatsManager.format(b.stat(), stats.get(viewer.getUniqueId(), b.stat())));
            inventory.setItem(9 + i, icon(b.icon(), b.name(), lore));
        }
        fill(Material.GRAY_STAINED_GLASS_PANE);
    }

    static Map<String, Stat> aliases() {
        return Map.of("money", Stat.MONEY, "kills", Stat.KILLS, "deaths", Stat.DEATHS, "playtime", Stat.PLAYTIME,
                "mined", Stat.BLOCKS_MINED, "placed", Stat.BLOCKS_PLACED, "mobs", Stat.MOBS_KILLED,
                "earned", Stat.MONEY_EARNED, "spent", Stat.MONEY_SPENT);
    }
}
