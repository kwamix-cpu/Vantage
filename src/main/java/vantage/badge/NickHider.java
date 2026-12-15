package vantage.badge;

import net.minecraft.client.Minecraft;
import vantage.config.Prefs;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
    private record Swap(String name, String server, String nick, Pattern pattern, String replacement,
                        Map<String, String> done) {}
    private static volatile Swap swap;

    /** Most strings are drawn again every frame: remember what each one turned into instead of running the pattern again. */
    private static final int MAX_DONE = 2048;

    /** The text with your name (and server nick, if set) swapped for your nick, or the same string if nothing matched. */
    public static String apply(String text) {
        if (text == null || text.isEmpty() || !Prefs.Tweaks.NICK_HIDER.on()) return text;
        String nick = Prefs.Tweaks.NICK.get();
        if (nick == null || nick.isBlank()) return text;
        Swap sw = swap();
        if (sw == null) return text;
        String out = sw.done.get(text);
        if (out != null) return out;
        Matcher m = sw.pattern.matcher(text);
        out = m.find() ? m.replaceAll(sw.replacement) : text;
        if (sw.done.size() >= MAX_DONE) sw.done.clear();
        sw.done.put(text, out);
        return out;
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
        Swap sw = swap;
        // the same String objects every call until something changes, so this is usually three reference checks
        if (sw != null && same(sw.name, name) && same(sw.server, server) && same(sw.nick, nick)) return sw;
        String alt = Pattern.quote(name);
        if (server != null && !server.isBlank()) alt += "|" + Pattern.quote(server.trim());
        // whole names only, so "Steve" doesn't match inside "Steven"
        Pattern p = Pattern.compile("(?i)(?<![A-Za-z0-9_])(?:" + alt + ")(?![A-Za-z0-9_])");
        swap = sw = new Swap(name, server, nick, p, Matcher.quoteReplacement(nick.trim()), new ConcurrentHashMap<>());
        return sw;
    }

    private static boolean same(String a, String b) {
        return a == b || (a != null && a.equals(b));
    }
}
