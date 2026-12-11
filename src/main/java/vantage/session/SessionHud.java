package vantage.session;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import vantage.compat.Gfx;
import vantage.config.Prefs;
import vantage.ui.Theme;

import java.util.List;

/** The REC badge while you record, and helpers the replay screens share (times, markers, speed, moments). */
public final class SessionHud {
    private SessionHud() {}

    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<String> TIMES = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

    /** "m:ss" or "h:mm:ss". Remembered per second, as the timeline draws its times every frame. */
    public static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        String t = TIMES.get(s);
        if (t == null) {
            if (TIMES.size() > 512) TIMES.clear();
            long h = s / 3600, m = s / 60 % 60, sec = s % 60;
            t = h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
            TIMES.put(s, t);
        }
        return t;
    }

    public static int markerColor(int kind) {
        return switch (kind) {
            case SessionInfo.M_WIN -> Theme.GOOD;
            case SessionInfo.M_LOSS, SessionInfo.M_DEATH -> Theme.BAD;
            case SessionInfo.M_DIMENSION -> 0xFFB197FC;
            case SessionInfo.M_FIGHT_END -> Theme.DIM;
            default -> 0xFFFFD43B;
        };
    }

    // ------------------------------------------------------------------ drawing

    public static void draw(Gfx g) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        SessionPlayer p = SessionPlayer.active();
        if (p != null) return; // the replay's own screen has the controls
        if (SessionRecorder.recording() && Prefs.Replay.SESSION_BADGE.on() && mc.level != null) {
            boolean blink = (System.currentTimeMillis() / 600) % 2 == 0;
            String t = "REC " + time(SessionRecorder.elapsedMs());
            int w = Theme.width(font, t) + 16, x = sw - w - 4, y = 4;
            Theme.box(g, x, y, w, 13, Theme.floating(0xC0101318));
            if (blink) Theme.dot(g, x + 6, y + 6, 2, Theme.BAD);
            g.text(font, t, x + 12, y + 3, Theme.TEXT, true);
        }
    }

    static String speedLabel(float s) {
        return (s == (int) s ? String.valueOf((int) s) : String.valueOf(s)) + "x";
    }

    static List<SessionInfo.Marker> markers(SessionPlayer p) {
        synchronized (p.info) {
            return List.copyOf(p.info.markers);
        }
    }

    // ------------------------------------------------------------------ keys

    static void speed(SessionPlayer p, int d) {
        p.speedIdx = Math.max(0, Math.min(SessionPlayer.SPEEDS.length - 1, p.speedIdx + d));
        p.say("Speed " + speedLabel(p.speed()));
    }

    static void jump(SessionPlayer p, boolean back) {
        List<SessionInfo.Marker> ms = markers(p);
        long now = Math.max(p.clock(), p.target());
        SessionInfo.Marker best = null;
        for (SessionInfo.Marker m : ms) {
            if (back ? m.t < now - 1500 && (best == null || m.t > best.t) : m.t > now + 500 && (best == null || m.t < best.t)) best = m;
        }
        if (best == null) { p.say(back ? "No earlier moment" : "No later moment"); return; }
        p.seek(Math.max(0, best.t - 2000));
        p.say(best.text);
    }
}
