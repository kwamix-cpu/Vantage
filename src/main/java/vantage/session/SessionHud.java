package vantage.session;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.config.Prefs;
import vantage.ui.Theme;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * On screen while a whole session is being recorded (a small REC badge) or watched (the replay bar),
 * and the replay's keys:
 * K play/pause - Left/Right back/forward 5 s (Shift: 30 s) - Up/Down speed - PageUp/PageDown previous/next
 * moment (fights, dimensions) - N watch the next player - M free camera - J the timeline.
 * Fly with the usual movement keys; the camera is an invisible spectator.
 */
public final class SessionHud {
    private SessionHud() {}

    private static final Set<Integer> down = new HashSet<>();

    public static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600, m = s / 60 % 60, sec = s % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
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
        if (p != null) {
            if (!(Mc.screen() instanceof SessionScreen)) bar(g, font, p, sw, sh);
            return;
        }
        if (SessionRecorder.recording() && Prefs.Replay.SESSION_BADGE.on() && mc.level != null) {
            boolean blink = (System.currentTimeMillis() / 600) % 2 == 0;
            String t = "REC " + time(SessionRecorder.elapsedMs());
            int w = font.width(t) + 16, x = sw - w - 4, y = 4;
            Theme.box(g, x, y, w, 13, Theme.floating(0xC0101318));
            if (blink) Theme.dot(g, x + 6, y + 6, 2, Theme.BAD);
            g.text(font, t, x + 12, y + 3, Theme.TEXT, true);
        }
    }

    private static void bar(Gfx g, Font font, SessionPlayer p, int sw, int sh) {
        int w = Math.min(420, sw - 16), x = (sw - w) / 2, h = 30, y = sh - h - 4;
        Theme.box(g, x, y, w, h, Theme.floating(0xD0101318));
        int tx = x + 8, tw = w - 16, ty = y + 6;
        long dur = Math.max(1, p.duration());
        Theme.box(g, tx, ty, tw, 4, Theme.OFF);
        int prog = (int) (Math.min(1, p.clock() / (double) dur) * tw);
        if (prog > 0) Theme.box(g, tx, ty, Math.max(2, prog), 4, Theme.accent());
        for (SessionInfo.Marker m : markers(p)) {
            int mx = tx + (int) (m.t / (double) dur * tw);
            g.fill(mx, ty - 2, mx + 1, ty + 6, markerColor(m.kind));
        }
        if (p.target() >= 0) {
            int gx = tx + (int) (p.target() / (double) dur * tw);
            g.fill(gx, ty - 3, gx + 1, ty + 7, Theme.WARN);
        }
        g.fill(tx + prog - 1, ty - 2, tx + prog + 1, ty + 6, Theme.TEXT);

        String left = (p.skipping() ? "Skipping to " + time(Math.max(p.target(), 0)) : p.paused ? "Paused" : "Playing")
                + "  " + time(p.clock()) + " / " + time(dur) + "  " + speedLabel(p.speed());
        g.text(font, left, tx, y + 16, p.skipping() ? Theme.WARN : Theme.TEXT, true);
        String who = p.watching();
        String right = (who != null ? "Watching " + who + " · " : "") + "J timeline";
        g.text(font, right, tx + tw - font.width(right), y + 16, Theme.LABEL, true);

        String st = p.status();
        if (st != null) {
            int sw2 = font.width(st) + 12;
            Theme.box(g, sw / 2 - sw2 / 2, y - 18, sw2, 14, Theme.floating(0xE0101318));
            g.text(font, st, sw / 2 - font.width(st) / 2, y - 15, Theme.accentSoft(), true);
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

    /** Every client tick while a replay is open and no menu is: the replay's own keys. */
    public static void keys(Minecraft mc) {
        SessionPlayer p = SessionPlayer.active();
        if (p == null || Mc.screen() != null) { down.clear(); return; }
        boolean shift = held(mc, 340) || held(mc, 344);
        if (pressed(mc, 75)) p.togglePause();                                            // K
        if (pressed(mc, 263)) p.seek(p.clock() - (shift ? 30_000 : 5_000));             // Left
        if (pressed(mc, 262)) p.seek(Math.max(p.clock(), p.target()) + (shift ? 30_000 : 5_000)); // Right
        if (pressed(mc, 265)) speed(p, 1);                                               // Up
        if (pressed(mc, 264)) speed(p, -1);                                              // Down
        if (pressed(mc, 266)) jump(p, true);                                             // Page Up
        if (pressed(mc, 267)) jump(p, false);                                            // Page Down
        if (pressed(mc, 78)) p.nextPlayer();                                             // N
        if (pressed(mc, 77)) p.freeCamera();                                             // M
        if (pressed(mc, 74)) Mc.setScreen(new SessionScreen(p));                         // J
    }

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

    private static boolean held(Minecraft mc, int key) {
        try {
            return InputConstants.isKeyDown(mc.getWindow(), key);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean pressed(Minecraft mc, int key) {
        boolean now = held(mc, key);
        boolean was = down.contains(key);
        if (now) down.add(key); else down.remove(key);
        return now && !was;
    }
}
