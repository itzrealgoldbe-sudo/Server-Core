package com.yourserver.servercore.games;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Every few minutes a question pops up in chat. First correct answer wins a prize.
 * Harder questions (hard tier) give better prizes.
 */
public class ChatGameManager implements Listener, TabExecutor {

    public enum Tier { EASY, MEDIUM, HARD }

    private record Reward(String display, double money, Material material, int amount) {}

    private record Game(Tier tier, String question, Set<String> answers, String shownAnswer, Reward reward, long startedAt) {}

    private final ServerCore plugin;
    private final AtomicReference<Game> active = new AtomicReference<>();
    private BukkitTask timer;
    private BukkitTask timeout;

    public ChatGameManager(ServerCore plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection cfg() {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("chat-games");
        return s == null ? plugin.getConfig().createSection("chat-games") : s;
    }

    public void start() {
        if (timer != null) timer.cancel();
        timer = null;
        if (!cfg().getBoolean("enabled", true)) return;
        long ticks = Math.max(1, cfg().getLong("interval-minutes", 15)) * 60L * 20L;
        timer = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (Bukkit.getOnlinePlayers().size() >= cfg().getInt("min-players", 2)) begin(null);
        }, ticks, ticks);
    }

    // ---------------------------------------------------------------- running a game

    private Tier rollTier() {
        int easy = cfg().getInt("tiers.easy.chance", 50);
        int medium = cfg().getInt("tiers.medium.chance", 35);
        int hard = cfg().getInt("tiers.hard.chance", 15);
        int roll = ThreadLocalRandom.current().nextInt(Math.max(1, easy + medium + hard));
        if (roll < easy) return Tier.EASY;
        if (roll < easy + medium) return Tier.MEDIUM;
        return Tier.HARD;
    }

    /** Starts a game now. Returns false if one is already running. */
    public boolean begin(Tier forced) {
        if (active.get() != null) return false;
        Tier tier = forced != null ? forced : rollTier();
        Game game = makeGame(tier);
        if (game == null) return false;
        active.set(game);

        String tierName = cfg().getString("tiers." + tier.name().toLowerCase(Locale.ROOT) + ".name", tier.name());
        for (String line : cfg().getStringList("announce")) {
            Bukkit.broadcast(Text.parse(line, Text.comp("tier", Text.parse(tierName)), Text.ph("question", game.question()),
                    Text.ph("reward", game.reward().display()), Text.ph("seconds", cfg().getInt("answer-seconds", 60))));
        }
        if (timeout != null) timeout.cancel();
        timeout = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Game g = active.get();
            if (g == game && active.compareAndSet(game, null)) {
                Bukkit.broadcast(Text.parse(cfg().getString("no-winner", "<red>Nobody got it! The answer was <white><answer>"),
                        Text.ph("answer", g.shownAnswer())));
            }
        }, Math.max(10, cfg().getInt("answer-seconds", 60)) * 20L);
        return true;
    }

    public boolean stop() {
        Game g = active.getAndSet(null);
        if (timeout != null) timeout.cancel();
        return g != null;
    }

    private Game makeGame(Tier tier) {
        Reward reward = rollReward(tier);
        if (reward == null) return null;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        String key = tier.name().toLowerCase(Locale.ROOT);
        List<String> trivia = cfg().getStringList("trivia." + key);
        List<String> words = cfg().getStringList("words." + key);

        // 0 = math, 1 = unscramble, 2 = trivia
        List<Integer> kinds = new ArrayList<>(List.of(0));
        if (!words.isEmpty()) kinds.add(1);
        if (!trivia.isEmpty()) { kinds.add(2); kinds.add(2); }
        int kind = kinds.get(rnd.nextInt(kinds.size()));

        if (kind == 1) {
            String word = words.get(rnd.nextInt(words.size())).trim().toLowerCase(Locale.ROOT);
            String scrambled = scramble(word);
            return new Game(tier, "Unscramble: " + scrambled.toUpperCase(Locale.ROOT), Set.of(word), word, reward, System.currentTimeMillis());
        }
        if (kind == 2) {
            String line = trivia.get(rnd.nextInt(trivia.size()));
            int bar = line.lastIndexOf('|');
            if (bar > 0) {
                Set<String> answers = new HashSet<>();
                String[] parts = line.substring(bar + 1).split("/");
                for (String a : parts) answers.add(normalize(a));
                return new Game(tier, line.substring(0, bar).trim(), answers, parts[0].trim(), reward, System.currentTimeMillis());
            }
        }
        // Math
        int a, b, c, result;
        String q;
        switch (tier) {
            case EASY -> {
                a = rnd.nextInt(5, 61); b = rnd.nextInt(5, 61);
                q = a + " + " + b; result = a + b;
            }
            case MEDIUM -> {
                a = rnd.nextInt(6, 16); b = rnd.nextInt(6, 16); c = rnd.nextInt(5, 50);
                q = a + " x " + b + " + " + c; result = a * b + c;
            }
            default -> {
                a = rnd.nextInt(12, 31); b = rnd.nextInt(12, 31); c = rnd.nextInt(20, 200);
                q = a + " x " + b + " - " + c; result = a * b - c;
            }
        }
        return new Game(tier, "What is " + q + "?", Set.of(String.valueOf(result)), String.valueOf(result), reward, System.currentTimeMillis());
    }

    private static String scramble(String word) {
        List<Character> chars = new ArrayList<>();
        for (char ch : word.toCharArray()) chars.add(ch);
        String out = word;
        for (int tries = 0; tries < 10 && out.equals(word); tries++) {
            java.util.Collections.shuffle(chars);
            StringBuilder sb = new StringBuilder();
            for (char ch : chars) sb.append(ch);
            out = sb.toString();
        }
        return out;
    }

    private Reward rollReward(Tier tier) {
        List<String> list = cfg().getStringList("tiers." + tier.name().toLowerCase(Locale.ROOT) + ".rewards");
        if (list.isEmpty()) return null;
        String line = list.get(ThreadLocalRandom.current().nextInt(list.size())).trim();
        String[] p = line.split("\\s+");
        try {
            if (p[0].equalsIgnoreCase("money") && p.length >= 2) {
                double amount = Double.parseDouble(p[1]);
                return new Reward("$" + Text.money(amount), amount, null, 0);
            }
            if (p[0].equalsIgnoreCase("item") && p.length >= 2) {
                Material m = Material.matchMaterial(p[1]);
                int amount = p.length >= 3 ? Integer.parseInt(p[2]) : 1;
                if (m != null && m.isItem()) {
                    return new Reward(amount + "x " + com.yourserver.servercore.spawners.SpawnerStorage.materialName(m), 0, m, Math.max(1, amount));
                }
            }
        } catch (NumberFormatException ignored) {}
        plugin.getLogger().warning("chat-games: bad reward line '" + line + "'");
        return null;
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).trim().replaceAll("[.!?,]+$", "").replaceAll("\\s+", " ");
    }

    // ---------------------------------------------------------------- answers

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Game game = active.get();
        if (game == null) return;
        String said = normalize(PlainTextComponentSerializer.plainText().serialize(event.message()));
        if (!game.answers().contains(said)) return;
        if (!active.compareAndSet(game, null)) return; // someone else was faster
        Player winner = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> award(winner, game));
    }

    private void award(Player winner, Game game) {
        if (timeout != null) timeout.cancel();
        Reward r = game.reward();
        if (r.material() != null) {
            int left = r.amount();
            while (left > 0) {
                int batch = Math.min(left, r.material().getMaxStackSize());
                left -= batch;
                for (ItemStack over : winner.getInventory().addItem(new ItemStack(r.material(), batch)).values()) {
                    winner.getWorld().dropItemNaturally(winner.getLocation(), over);
                }
            }
        }
        if (r.money() > 0) plugin.economy().deposit(winner.getUniqueId(), r.money());
        double secs = (System.currentTimeMillis() - game.startedAt()) / 1000.0;
        Bukkit.broadcast(Text.parse(cfg().getString("winner", "<green><player> won <reward>!"),
                Text.ph("player", winner.getName()), Text.ph("reward", r.display()),
                Text.ph("answer", game.shownAnswer()), Text.ph("seconds", String.format("%.1f", secs))));
    }

    // ---------------------------------------------------------------- /chatgame

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "start" -> {
                Tier tier = null;
                if (args.length > 1) {
                    try {
                        tier = Tier.valueOf(args[1].toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException ignored) {}
                }
                if (!begin(tier)) Text.send(sender, "chatgame-running");
            }
            case "stop" -> Text.send(sender, stop() ? "chatgame-stopped" : "chatgame-none");
            default -> Text.send(sender, "chatgame-usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("start", "stop");
        if (args.length == 2 && args[0].equalsIgnoreCase("start")) return List.of("easy", "medium", "hard");
        return List.of();
    }
}
