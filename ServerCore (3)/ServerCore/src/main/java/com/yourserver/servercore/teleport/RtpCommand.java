package com.yourserver.servercore.teleport;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** /rtp — random safe spot in the overworld, with cooldown. */
public class RtpCommand implements CommandExecutor {

    private static final int MAX_TRIES = 12;
    private static final Set<Material> UNSAFE = Set.of(Material.LAVA, Material.WATER, Material.MAGMA_BLOCK,
            Material.CACTUS, Material.FIRE, Material.SOUL_FIRE, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
            Material.POWDER_SNOW, Material.SWEET_BERRY_BUSH, Material.POINTED_DRIPSTONE, Material.BEDROCK);

    private final ServerCore plugin;
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Boolean> searching = new HashMap<>();

    public RtpCommand(ServerCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            Text.send(sender, "players-only");
            return true;
        }
        if (searching.containsKey(p.getUniqueId())) return true;

        long now = System.currentTimeMillis();
        Long until = cooldowns.get(p.getUniqueId());
        if (until != null && until > now && !p.hasPermission("servercore.rtp.bypasscooldown")) {
            Text.send(p, "rtp-cooldown", Text.ph("time", Text.duration(until - now)));
            return true;
        }
        double cost = plugin.getConfig().getDouble("rtp.cost", 0);
        if (cost > 0 && !plugin.economy().has(p.getUniqueId(), cost)) {
            Text.send(p, "not-enough-money", Text.ph("amount", Text.money(cost)));
            return true;
        }

        World world = pickWorld(p);
        if (world == null) {
            Text.send(p, "rtp-failed");
            return true;
        }
        searching.put(p.getUniqueId(), true);
        Text.send(p, "rtp-searching");
        attempt(p, world, 0, cost);
        return true;
    }

    /** Configured world, else the player's world if it's an overworld, else the main world. */
    private World pickWorld(Player p) {
        String name = plugin.getConfig().getString("rtp.world", "");
        if (name != null && !name.isEmpty()) return Bukkit.getWorld(name);
        if (p.getWorld().getEnvironment() == World.Environment.NORMAL) return p.getWorld();
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
    }

    private void attempt(Player p, World world, int tries, double cost) {
        if (!p.isOnline()) {
            searching.remove(p.getUniqueId());
            return;
        }
        if (tries >= MAX_TRIES) {
            searching.remove(p.getUniqueId());
            Text.send(p, "rtp-failed");
            return;
        }
        int min = plugin.getConfig().getInt("rtp.min-radius", 500);
        int max = Math.max(min + 1, plugin.getConfig().getInt("rtp.max-radius", 5000));
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double angle = rnd.nextDouble(Math.PI * 2);
        int dist = rnd.nextInt(min, max);
        Location center = world.getWorldBorder().getCenter();
        int x = center.getBlockX() + (int) (Math.cos(angle) * dist);
        int z = center.getBlockZ() + (int) (Math.sin(angle) * dist);

        // Load the chunk off the main thread, then check it on the main thread.
        world.getChunkAtAsync(x >> 4, z >> 4).thenAccept(chunk -> Bukkit.getScheduler().runTask(plugin, () -> {
            Block top = world.getHighestBlockAt(x, z);
            Location loc = top.getLocation().add(0.5, 1, 0.5);
            if (!safe(top) || !world.getWorldBorder().isInside(loc)) {
                attempt(p, world, tries + 1, cost);
                return;
            }
            searching.remove(p.getUniqueId());
            if (!p.isOnline()) return;
            if (cost > 0 && !plugin.economy().withdraw(p.getUniqueId(), cost)) {
                Text.send(p, "not-enough-money", Text.ph("amount", Text.money(cost)));
                return;
            }
            long cd = plugin.getConfig().getLong("rtp.cooldown-seconds", 300) * 1000L;
            if (cd > 0) cooldowns.put(p.getUniqueId(), System.currentTimeMillis() + cd);
            plugin.teleporter().teleport(p, loc, "rtp-teleported", Text.ph("x", x), Text.ph("z", z));
        }));
    }

    private boolean safe(Block top) {
        if (top.getY() <= top.getWorld().getMinHeight() + 1) return false;
        if (top.isLiquid() || UNSAFE.contains(top.getType()) || !top.getType().isSolid()) return false;
        Block feet = top.getRelative(BlockFace.UP);
        Block head = feet.getRelative(BlockFace.UP);
        return feet.getType().isAir() && head.getType().isAir();
    }
}
