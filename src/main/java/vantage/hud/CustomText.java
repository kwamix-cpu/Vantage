package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import vantage.compat.Gfx;
import vantage.ui.MenuEdits;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;

/**
 * A HUD element the owner writes (1.3.7-beta.4): one line of text with values in braces, like
 * "Ping {ping} ms on {server}", sent to every Vantage player in client.json. Four slots; an empty slot isn't in
 * the menu or the HUD. Only shows what other elements already show (no information a player couldn't see).
 */
public final class CustomText extends HudModule {
    /** The values a custom line can show. */
    public static final String[] VALUES = {"fps", "ping", "cps", "x", "y", "z", "facing", "time", "date", "server", "name"};

    private final int slot;

    CustomText(int slot) {
        super("custom" + (slot + 1), "Custom text " + (slot + 1), "A line of text from the Vantage team", true, 2, -6, 6, true, 0);
        this.slot = slot;
    }

    @Override public Theme.Icon icon() { return Theme.Icon.PAGE; }

    private String source() { return MenuEdits.custom(slot); }

    @Override public boolean listed() { return !source().isBlank(); }

    @Override public boolean active() { return listed(); }

    @Override public int height(Font f) { return 14; }

    @Override public int width(Font f) {
        int w = 0;
        for (String[] p : parts(source(), true)) w += Theme.width(f, p[1]);
        return Math.max(20, w + 12);
    }

    @Override public void draw(Gfx g, Font f, boolean preview) {
        List<String[]> ps = parts(source(), preview);
        if (ps.isEmpty()) return;
        panel(g, width(f), 14, false);
        int x = 7;
        for (String[] p : ps) {
            text(g, f, p[1], x, 3, p[0] == null ? 0xFFFFFFFF : highlight());
            x += Theme.width(f, p[1]);
        }
    }

    /** The line as {kind, text} pieces: kind null for written text, else the value's name. */
    private static List<String[]> parts(String s, boolean preview) {
        List<String[]> out = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            int a = s.indexOf('{', i), b = a < 0 ? -1 : s.indexOf('}', a);
            if (a < 0 || b < 0) { out.add(new String[]{null, s.substring(i)}); break; }
            if (a > i) out.add(new String[]{null, s.substring(i, a)});
            String key = s.substring(a + 1, b).trim().toLowerCase(java.util.Locale.ROOT);
            String v = value(key, preview);
            if (v == null) out.add(new String[]{null, s.substring(a, b + 1)});
            else out.add(new String[]{key, v});
            i = b + 1;
        }
        return out;
    }

    private static String value(String key, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        try {
            return switch (key) {
                case "fps" -> String.valueOf(mc.getFps());
                case "ping" -> {
                    if (preview || p == null || mc.getConnection() == null || mc.hasSingleplayerServer()) yield preview ? "42" : "-";
                    var info = mc.getConnection().getPlayerInfo(p.getUUID());
                    yield info == null ? "-" : String.valueOf(info.getLatency());
                }
                case "cps" -> String.valueOf(preview ? 9 : HudEvents.cps());
                case "x" -> p == null ? "0" : String.valueOf(p.blockPosition().getX());
                case "y" -> p == null ? "64" : String.valueOf(p.blockPosition().getY());
                case "z" -> p == null ? "0" : String.valueOf(p.blockPosition().getZ());
                case "facing" -> p == null ? "north" : p.getDirection().getName();
                case "time" -> java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
                case "date" -> java.time.LocalDate.now().toString();
                case "server" -> {
                    if (preview && mc.getCurrentServer() == null && !mc.hasSingleplayerServer()) yield "play.example.net";
                    if (mc.hasSingleplayerServer()) yield "Singleplayer";
                    var sd = mc.getCurrentServer();
                    yield sd == null ? "-" : sd.ip;
                }
                case "name" -> mc.getUser().getName();
                default -> null;
            };
        } catch (Throwable t) {
            return "-";
        }
    }
}
