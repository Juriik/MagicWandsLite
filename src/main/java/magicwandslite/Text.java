package magicwandslite;

import java.awt.Color;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

/** Colored texts using only what plain Spigot has. */
final class Text {
    private static final Pattern HEX = Pattern.compile("&(#[0-9a-fA-F]{6})");

    private Text() {}

    static String color(String text) {
        Matcher m = HEX.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(ChatColor.of(m.group(1)).toString()));
        return ChatColor.translateAlternateColorCodes('&', m.appendTail(out).toString());
    }

    static ChatColor rgb(int color) {
        return ChatColor.of(new Color(color));
    }

    /** Half way from the color to white. */
    static int lighter(int color) {
        return mix(color, 0xFFFFFF, 0.5);
    }

    static int darker(int color) {
        return mix(color, 0x000000, 0.45);
    }

    private static int mix(int a, int b, double t) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int x = a >> shift & 255;
            int y = b >> shift & 255;
            out |= (int) Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }

    /** Bold text that is light at both ends and has the color in the middle. */
    static String shine(String text, int color) {
        StringBuilder out = new StringBuilder();
        int last = Math.max(1, text.length() - 1);
        for (int i = 0; i < text.length(); i++) {
            double edge = Math.abs(i * 2.0 / last - 1);
            out.append(rgb(mix(color, 0xFFFFFF, edge * 0.55))).append(ChatColor.BOLD).append(text.charAt(i));
        }
        return out.toString();
    }

    static String bar(double part, int length, int color) {
        int full = (int) Math.round(Math.max(0, Math.min(1, part)) * length);
        return rgb(color) + "▰".repeat(full) + rgb(darker(color)) + "▱".repeat(length - full);
    }

    static void actionBar(Player p, String text) {
        p.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(text));
    }
}
