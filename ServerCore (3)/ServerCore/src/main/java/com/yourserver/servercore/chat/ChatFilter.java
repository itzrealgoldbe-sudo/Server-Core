package com.yourserver.servercore.chat;

import com.yourserver.servercore.ServerCore;
import com.yourserver.servercore.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Censors swears, blocks slurs, stops spam and caps. Runs before team chat and chat tags. */
public class ChatFilter implements Listener {

    private static final String BYPASS = "servercore.chatfilter.bypass";

    private final ServerCore plugin;
    private final Map<UUID, Long> lastTime = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastMessage = new ConcurrentHashMap<>();
    private volatile List<Pattern> censorPatterns = List.of();
    private volatile List<String> blockWords = List.of();

    public ChatFilter(ServerCore plugin) {
        this.plugin = plugin;
    }

    /** Re-reads the word lists from config. */
    public void load() {
        List<Pattern> censor = new ArrayList<>();
        for (String w : plugin.getConfig().getStringList("chat-filter.censor-words")) {
            if (w.isBlank()) continue;
            // Matches the word at the start of a word, plus any ending ("word", "words", "wording").
            censor.add(Pattern.compile("(?i)\\b" + Pattern.quote(w.trim()) + "\\w*"));
        }
        List<String> block = new ArrayList<>();
        for (String w : plugin.getConfig().getStringList("chat-filter.block-words")) {
            if (!w.isBlank()) block.add(normalize(w));
        }
        censorPatterns = censor;
        blockWords = block;
    }

    /** Lowercase, undo common letter swaps (3 -> e, @ -> a ...), keep letters and spaces only. */
    private static String normalize(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
            char m = switch (c) {
                case '0' -> 'o';
                case '1', '!', '|' -> 'i';
                case '3' -> 'e';
                case '4', '@' -> 'a';
                case '5', '$' -> 's';
                case '7' -> 't';
                case '8' -> 'b';
                default -> c;
            };
            if (Character.isLetter(m) || m == ' ') sb.append(m);
        }
        return sb.toString();
    }

    private boolean containsBlocked(String raw) {
        String norm = normalize(raw);
        String squashed = norm.replace(" ", "");
        for (String w : blockWords) {
            String word = w.replace(" ", "");
            if (word.length() >= 5 ? squashed.contains(word) : Pattern.compile("\\b" + Pattern.quote(word)).matcher(norm).find()) {
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!plugin.getConfig().getBoolean("chat-filter.enabled", true)) return;
        Player p = event.getPlayer();
        if (p.hasPermission(BYPASS)) return;
        String raw = PlainTextComponentSerializer.plainText().serialize(event.message());
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();

        // Anti-spam
        long cooldown = (long) (plugin.getConfig().getDouble("chat-filter.cooldown-seconds", 1.5) * 1000);
        Long last = lastTime.get(id);
        if (last != null && now - last < cooldown) {
            event.setCancelled(true);
            Text.send(p, "chat-slow-down");
            return;
        }
        if (plugin.getConfig().getBoolean("chat-filter.block-duplicates", true) && raw.equalsIgnoreCase(lastMessage.get(id))) {
            event.setCancelled(true);
            Text.send(p, "chat-duplicate");
            return;
        }

        // Slurs / blocked words: drop the whole message and tell staff.
        if (containsBlocked(raw)) {
            event.setCancelled(true);
            Text.send(p, "chat-blocked");
            for (Player staff : Bukkit.getOnlinePlayers()) {
                if (staff.hasPermission("servercore.chatfilter.notify")) {
                    Text.send(staff, "chat-blocked-staff", Text.ph("player", p.getName()), Text.ph("message", raw));
                }
            }
            return;
        }

        // Swears: replace with stars.
        String out = raw;
        for (Pattern pat : censorPatterns) {
            Matcher m = pat.matcher(out);
            StringBuilder sb = new StringBuilder();
            while (m.find()) m.appendReplacement(sb, "*".repeat(m.group().length()));
            m.appendTail(sb);
            out = sb.toString();
        }

        // Caps
        int letters = 0, upper = 0;
        for (char c : out.toCharArray()) {
            if (Character.isLetter(c)) {
                letters++;
                if (Character.isUpperCase(c)) upper++;
            }
        }
        double maxCaps = plugin.getConfig().getDouble("chat-filter.max-caps-percent", 70) / 100.0;
        if (letters >= 6 && (double) upper / letters > maxCaps) out = out.toLowerCase(Locale.ROOT);

        if (!out.equals(raw)) event.message(Component.text(out));
        lastTime.put(id, now);
        lastMessage.put(id, raw);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastTime.remove(event.getPlayer().getUniqueId());
        lastMessage.remove(event.getPlayer().getUniqueId());
    }
}
