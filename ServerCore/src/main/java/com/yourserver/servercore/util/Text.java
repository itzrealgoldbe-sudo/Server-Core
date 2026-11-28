package com.yourserver.servercore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** MiniMessage helpers, message sending and number formatting. Main-thread only. */
public final class Text {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");
    private static FileConfiguration config;
    private static String prefix = "";

    private Text() {}

    public static void init(FileConfiguration cfg) {
        config = cfg;
        String p = cfg.getString("prefix");
        prefix = p == null ? "" : p;
    }

    public static Component parse(String raw, TagResolver... resolvers) {
        return MM.deserialize(raw == null ? "" : raw, TagResolver.resolver(resolvers));
    }

    /** Parse for item names/lore: removes Minecraft's default italics. */
    public static Component item(String raw, TagResolver... resolvers) {
        return parse(raw, resolvers).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> itemLines(List<String> raw, TagResolver... resolvers) {
        List<Component> out = new ArrayList<>();
        for (String line : raw) out.add(item(line, resolvers));
        return out;
    }

    public static void send(CommandSender to, String key, TagResolver... resolvers) {
        // No explicit default here on purpose: getString(path) falls back to the copy of config.yml
        // inside the jar, so a broken or old config.yml on the server still shows proper messages.
        String raw = config.getString("messages." + key);
        if (raw == null) raw = "<red>Missing message: " + key;
        if (raw.isEmpty()) return;
        to.sendMessage(parse(prefix + raw, resolvers));
    }

    public static TagResolver ph(String key, Object value) {
        return Placeholder.unparsed(key, String.valueOf(value));
    }

    public static TagResolver comp(String key, Component value) {
        return Placeholder.component(key, value);
    }

    public static TagResolver itemName(ItemStack item) {
        return Placeholder.component("item", item.displayName());
    }

    public static String money(double value) {
        return MONEY.format(value);
    }

    /** Parses "100", "2.5k", "1m", "3b". Returns null when invalid. */
    public static Double parseAmount(String input) {
        if (input == null || input.isEmpty()) return null;
        String s = input.toLowerCase(Locale.ROOT).replace(",", "").replace("$", "");
        double mult = 1;
        char last = s.charAt(s.length() - 1);
        if (last == 'k') mult = 1_000;
        else if (last == 'm') mult = 1_000_000;
        else if (last == 'b') mult = 1_000_000_000;
        if (mult != 1) s = s.substring(0, s.length() - 1);
        try {
            double v = Double.parseDouble(s) * mult;
            if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0) return null;
            return Math.round(v * 100.0) / 100.0;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String duration(long millis) {
        if (millis <= 0) return "0m";
        long totalMinutes = millis / 60_000;
        long days = totalMinutes / 1440;
        long hours = (totalMinutes % 1440) / 60;
        long minutes = totalMinutes % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hours > 0) sb.append(hours).append("h ");
        if (days == 0) sb.append(hours == 0 ? Math.max(1, minutes) : minutes).append("m");
        return sb.toString().trim();
    }
}
