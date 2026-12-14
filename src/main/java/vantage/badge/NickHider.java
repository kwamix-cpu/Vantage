package vantage.badge;

import net.minecraft.client.Minecraft;
import vantage.config.Prefs;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shows a nick of your choice in place of your own name, everywhere the game draws text (nametag, chat,
 * tab list, scoreboard). Only your screen changes: the server and other players still see your real name.
 * Written for Vantage after the idea of Simple Nick Hider; none of its code is used.
 */
public final class NickHider {
    private NickHider() {}

    /** Built once per name / nick change; swapped whole because text is drawn from more than one thread. */
    private record Swap(String key, Pattern pattern, String replacement) {}
    private static volatile Swap swap;

    /** The text with your name (and server nick, if set) swapped for your nick, or the same string if nothing matched. */
    public static String apply(String text) {
        if (text == null || text.isEmpty() || !Prefs.Tweaks.NICK_HIDER.on()) return text;
        String nick = Prefs.Tweaks.NICK.get();
        if (nick == null || nick.isBlank()) return text;
        Swap sw = swap();
        if (sw == null) return text;
        Matcher m = sw.pattern.matcher(text);
        if (!m.find()) return text;
        return m.replaceAll(sw.replacement);
    }

    /** Hide your skin too: you get the default skin on your own screen. */
    public static boolean hideSkin(java.util.UUID profileId) {
        if (!Prefs.Tweaks.NICK_HIDER.on() || !Prefs.Tweaks.HIDE_SKIN.on() || profileId == null) return false;
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getUser() != null && profileId.equals(mc.getUser().getProfileId());
    }

    private static Swap swap() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getUser() == null) return null;
        String name = mc.getUser().getName();
        String server = Prefs.Tweaks.SERVER_NICK.get();
        String nick = Prefs.Tweaks.NICK.get();
        String key = name + '\n' + server + '\n' + nick;
        Swap sw = swap;
        if (sw == null || !sw.key.equals(key)) {
            String alt = Pattern.quote(name);
            if (server != null && !server.isBlank()) alt += "|" + Pattern.quote(server.trim());
            // whole names only, so "Steve" doesn't match inside "Steven"
            Pattern p = Pattern.compile("(?i)(?<![A-Za-z0-9_])(?:" + alt + ")(?![A-Za-z0-9_])");
            swap = sw = new Swap(key, p, Matcher.quoteReplacement(nick.trim()));
        }
        return sw;
    }
}
