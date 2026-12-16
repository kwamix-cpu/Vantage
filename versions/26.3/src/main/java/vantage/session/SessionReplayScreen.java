package vantage.session;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;
import vantage.config.Prefs;
import vantage.replay.ReplayRecorder;
import vantage.ui.Theme;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The controls for watching a recording, laid out and keyed like the 3D replay's: a header, the
 * timeline with every moment marked, play and speed, and the cameras, over the live replay world.
 *
 * P or K: play/pause - Left/Right: 5 s (Shift: 30 s) - Up/Down: speed - PgUp/PgDn: previous/next moment
 * 1 to 4: camera (Follow, Their view, Orbit, Free cam) - N: follow the next player - drag: look / move
 * around the player - scroll: distance (Follow), orbit size or fly speed - WASD, Space, Shift: fly (free
 * camera) - Ctrl: faster - H: hide controls - V: record MP4 - R: restart - J: moments - Esc: leave
 */
public final class SessionReplayScreen extends VScreen {
    private static final int FIXED_SCALE = 2;
    private static final int MIN_W = 400, MIN_H = 240;

    private final SessionPlayer p;
    private float k = 1;
    private int vw, vh;
    private int barX, barY, barW, barH, tlX, tlY, tlW, row1, row2;
    private boolean hideUi, scrubbing, looking;
    private double lastMx, lastMy;
    private long scrubTo = -1;
    private int hintY = 10;
    private ReplayRecorder recorder;
    private String notice;
    private long noticeAt;

    public SessionReplayScreen(SessionPlayer p) {
        super(Component.literal("Replay"));
        this.p = p;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void drawBackground(Gfx g, int mx, int my, float delta) {}

    /**
     * The game's HUD (chat, hotbar, crosshair) is hidden while the replay controls are up, except through a
     * player's eyes, where it is theirs and the view looks like playing.
     */
    private static Boolean savedHideGui;
    private boolean laidPov;

    @Override
    protected void init() {
        super.init();
        if (savedHideGui == null) savedHideGui = Mc.hudHidden();
        Mc.setHudHidden(true);
        k = fixedScale();
        vw = Math.round(width / k);
        vh = Math.round(height / k);
        barW = Math.min(560, vw - 16);
        barH = 68;
        barX = (vw - barW) / 2;
        laidPov = SessionCamera.mode == SessionCamera.Mode.POV;
        // through a player's eyes the game's hotbar, hearts and XP are at the bottom: the controls sit above them
        barY = vh - barH - 8 - (laidPov ? (int) Math.ceil(52 / k) : 0);
        tlX = barX + 10;
        tlW = barW - 20;
        tlY = barY + 10;
        row1 = barY + 26;
        row2 = barY + 46;
    }

    private static float fixedScale() {
        Minecraft mc = Minecraft.getInstance();
        double game = mc.getWindow().getGuiScale();
        int fbW = mc.getWindow().getWidth(), fbH = mc.getWindow().getHeight();
        int scale = FIXED_SCALE;
        while (scale > 1 && (fbW / scale < MIN_W || fbH / scale < MIN_H)) scale--;
        return game <= 0 ? 1 : (float) (scale / game);
    }

    /** Esc (or x): leave the replay. Other screens opening over this one (moments, loading) don't. */
    @Override
    public void onClose() {
        stopRecording();
        p.exit();
    }

    @Override
    public void removed() {
        if (savedHideGui != null) {
            Mc.setHudHidden(savedHideGui);
            savedHideGui = null;
        }
        SessionCamera.inForward = SessionCamera.inStrafe = SessionCamera.inUp = 0;
        super.removed();
    }

    private void say(String s) {
        notice = s;
        noticeAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void draw(Gfx g, int mx, int my, float delta) {
        if (SessionPlayer.active() != p) { Mc.setScreen(null); return; }
        boolean pov = SessionCamera.mode == SessionCamera.Mode.POV;
        if (Math.abs(fixedScale() - k) > 0.001f || pov != laidPov) init();
        Mc.setHudHidden(!pov);
        input();
        if (recorder != null && ReplayRecorder.active != recorder) recorder = null;
        drawVanilla(g, mx, my, delta);
        g.push();
        g.scale(k, k);
        try {
            drawScaled(g, Math.round(mx / k), Math.round(my / k));
        } finally {
            g.pop();
        }
    }

    private void input() {
        boolean free = SessionCamera.mode == SessionCamera.Mode.FREE;
        // 1.3.6-beta.16: read through your movement keybinds as they are now, not from a list of press events
        // (a missed release left the camera flying on its own)
        var o = net.minecraft.client.Minecraft.getInstance().options;
        SessionCamera.inForward = !free ? 0 : (down(o.keyUp) ? 1 : 0) - (down(o.keyDown) ? 1 : 0);
        SessionCamera.inStrafe = !free ? 0 : (down(o.keyRight) ? 1 : 0) - (down(o.keyLeft) ? 1 : 0);
        SessionCamera.inUp = !free ? 0 : (down(o.keyJump) ? 1 : 0) - (down(o.keyShift) ? 1 : 0);
        SessionCamera.inFast = down(o.keySprint);
    }

    private void drawScaled(Gfx g, int mx, int my) {
        drawRecord(g, mx, my);
        if (!hideUi) drawHeader(g, mx, my);
        String st = p.status();
        String n = st != null ? st : notice != null && System.currentTimeMillis() - noticeAt < 6000 ? notice : null;
        if (n != null) {
            int nw = Math.min(vw - 16, Theme.width(font, n) + 12);
            int ny = hideUi ? 10 : hintY + 20;
            Theme.box(g, vw / 2 - nw / 2, ny, nw, 14, Theme.floating(0xE0101318));
            g.text(font, n, vw / 2 - Theme.width(font, n) / 2, ny + 3, Theme.accentSoft(), true);
        }
        if (p.skipping()) {
            String b = p.target() >= 0 ? "Skipping to " + SessionHud.time(p.target()) + "..." : "Loading...";
            int bw = Theme.width(font, b) + 16;
            Theme.box(g, vw / 2 - bw / 2, vh / 2 - 8, bw, 16, Theme.floating(0xE0101318));
            g.text(font, b, vw / 2 - Theme.width(font, b) / 2, vh / 2 - 4, Theme.WARN, true);
        }
        if (hideUi) {
            String h = "H shows the controls";
            g.text(font, h, vw - 8 - Theme.width(font, h), vh - 14, 0x80FFFFFF, true);
            return;
        }
        drawBar(g, mx, my);
    }

    private void drawHeader(Gfx g, int mx, int my) {
        String where = p.info.title();
        String when = new java.text.SimpleDateFormat("d MMM, HH:mm").format(new java.util.Date(p.info.started));
        String tag = "RECORDING";
        int w = Theme.width(font, where + "  " + when) + Theme.width(font, "   " + tag) + 22;
        Theme.glass(g, 8, 8, w, 20, Theme.BG);
        Theme.topEdge(g, 8, 8, w, 20, 1, Theme.accent());
        g.text(font, where, 16, 14, Theme.TEXT, true);
        g.text(font, when, 16 + Theme.width(font, where + "  "), 14, Theme.LABEL, true);
        g.text(font, tag, 8 + w - 8 - Theme.width(font, tag), 14, Theme.accentSoft(), true);

        boolean xHov = Theme.inside(mx, my, vw - 24, 8, 16, 16);
        Theme.box(g, vw - 24, 8, 16, 16, xHov ? Theme.BAD : Theme.BUTTON);
        g.text(font, "x", vw - 19, 12, Theme.TEXT, true);

        String who = SessionCamera.targetName();
        String w2 = who == null ? "the player" : who;
        String hint = switch (SessionCamera.mode) {
            case FOLLOW -> "Following " + w2 + " · drag to look around them · scroll: distance · N: next player";
            case POV -> "Through " + w2 + "'s eyes · N: next player";
            case ORBIT -> "Circling " + w2 + " · scroll: distance " + Prefs.Replay.ORBIT.i() + " · N: next player";
            case FREE -> "WASD fly · Space/Shift up/down · Ctrl faster · drag to look · scroll: speed " + Prefs.Replay.FLY_SPEED.i();
        };
        hint = Theme.fit(font, hint, vw - 28);
        int hw = Theme.width(font, hint) + 12;
        // beside the title when there's room, under it otherwise
        hintY = vw / 2 - hw / 2 > 8 + w + 4 && vw / 2 + hw / 2 < recX() - 4 ? 10 : 32;
        Theme.box(g, vw / 2 - hw / 2, hintY, hw, 14, Theme.floating(0xC0101318));
        g.text(font, hint, vw / 2 - Theme.width(font, hint) / 2, hintY + 3, Theme.LABEL, true);
    }

    private int recX() { return vw - 24 - 6 - 96; }

    private void drawRecord(Gfx g, int mx, int my) {
        int x = recX(), y = 8, w = 96;
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        if (recorder != null) {
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            Theme.box(g, x, y, w, 16, hov ? Theme.lighten(Theme.BAD) : Theme.BAD);
            String t = (blink ? "● " : "  ") + "Stop " + Theme.clock(recorder.elapsedMs());
            g.text(font, t, x + w / 2 - Theme.width(font, t) / 2, y + 4, Theme.TEXT, true);
        } else if (!hideUi) {
            Theme.box(g, x, y, w, 16, hov ? Theme.BUTTON_HOVER : Theme.BUTTON);
            g.text(font, "●", x + 8, y + 4, Theme.BAD, true);
            g.text(font, "Record MP4", x + 8 + Theme.width(font, "● "), y + 4, Theme.TEXT, true);
        }
    }

    private void toggleRecording() {
        if (recorder != null) { stopRecording(); return; }
        String why = ReplayRecorder.start("recording-" + p.info.title());
        if (why != null) { say(why); return; }
        recorder = ReplayRecorder.active;
        if (p.paused) p.togglePause();
        say("Recording an MP4 from here. Press V or Stop when you're done; switch cameras any time.");
    }

    private void stopRecording() {
        if (recorder == null) return;
        recorder.stop();
        recorder = null;
        say("Saving video... it will open in vantage-videos when ready.");
    }

    private void drawBar(Gfx g, int mx, int my) {
        Theme.glass(g, barX, barY, barW, barH, Theme.BG);
        long dur = Math.max(1, p.duration());
        long at = scrubTo >= 0 ? scrubTo : p.clock();

        Theme.box(g, tlX, tlY, tlW, 6, Theme.OFF);
        int prog = tx(at, dur) - tlX;
        if (prog > 0) Theme.box(g, tlX, tlY, Math.max(2, prog), 6, Theme.accent());
        SessionInfo.Marker hov = null;
        for (SessionInfo.Marker m : SessionHud.markers(p)) {
            int x = tx(m.t, dur);
            g.fill(x, tlY - 2, x + 1, tlY + 8, SessionHud.markerColor(m.kind));
            if (Math.abs(mx - x) <= 2 && my >= tlY - 4 && my <= tlY + 10) hov = m;
        }
        if (p.target() >= 0) {
            int gx = tx(p.target(), dur);
            g.fill(gx, tlY - 3, gx + 1, tlY + 9, Theme.WARN);
        }
        g.fill(tlX + prog - 1, tlY - 3, tlX + prog + 1, tlY + 9, Theme.TEXT);
        if (hov != null) {
            String t = SessionHud.time(hov.t) + "  " + hov.text;
            int w = Theme.width(font, t) + 10, x = Math.max(barX, Math.min(barX + barW - w, tx(hov.t, dur) - w / 2));
            Theme.box(g, x, tlY - 18, w, 13, Theme.floating(0xE0101318));
            g.text(font, t, x + 5, tlY - 15, SessionHud.markerColor(hov.kind), true);
        } else if (Theme.inside(mx, my, tlX, tlY - 4, tlW, 14)) {
            long t = (long) ((mx - tlX) / (double) tlW * dur);
            String s = SessionHud.time(t);
            g.text(font, s, mx - Theme.width(font, s) / 2, tlY - 14, Theme.TEXT, true);
        }

        // row 1: play, speeds, time
        String play = p.paused ? "Play" : "Pause";
        button(g, barX + 10, row1, 44, play, true, mx, my);
        int x = barX + 60;
        for (int i = 0; i < SessionPlayer.SPEEDS.length; i++) {
            button(g, x, row1, 32, SessionHud.speedLabel(SessionPlayer.SPEEDS[i]), i == p.speedIdx, mx, my);
            x += 34;
        }
        String time = SessionHud.time(at) + " / " + SessionHud.time(dur);
        g.text(font, time, barX + barW - 10 - Theme.width(font, time), row1 + 5, Theme.LABEL, true);

        // row 2: cameras, next player, moments
        x = barX + 10;
        for (SessionCamera.Mode m : SessionCamera.Mode.values()) {
            int w = Theme.width(font, m.label) + 8;
            button(g, x, row2, w, m.label, m == SessionCamera.mode, mx, my);
            x += w + 2;
        }
        x += 6;
        String who = SessionCamera.targetName();
        String nextL = "Next player";
        int nw = Theme.width(font, nextL) + 8;
        button(g, x, row2, nw, nextL, false, mx, my);
        x += nw + 6;
        if (who != null) g.text(font, Theme.fit(font, who, barX + barW - 80 - x), x, row2 + 4, Theme.LABEL, true);
        button(g, barX + barW - 10 - 64, row2, 64, "Moments", false, mx, my);
    }

    private int tx(long t, long dur) { return tlX + (int) Math.round(Math.max(0, Math.min(1, t / (double) dur)) * tlW); }

    private void button(Gfx g, int x, int y, int w, String text, boolean on, int mx, int my) {
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        Theme.box(g, x, y, w, 16, on ? (hov ? Theme.lighten(Theme.accent()) : Theme.accent()) : (hov ? Theme.ROW_HOVER : Theme.CONTROL));
        g.text(font, text, x + w / 2 - Theme.width(font, text) / 2, y + 4, Theme.TEXT, true);
    }

    // ------------------------------------------------------------------ input

    private boolean shift() { return vantage.replay.Replay3DScreen.phys(340) || vantage.replay.Replay3DScreen.phys(344); }

    private static boolean down(net.minecraft.client.KeyMapping k) { return vantage.replay.Replay3DScreen.down(k); }

    private void seekBy(long ms) {
        long from = Math.max(p.clock(), p.target());
        p.seek(from + ms);
    }

    private void restart() {
        p.seek(0);
        if (p.paused) p.togglePause();
    }

    @Override
    protected boolean onClick(double evX, double evY, int evB, boolean doubled) {
        double mx = evX / k, my = evY / k;
        if (evB == 0 && (recorder != null || !hideUi) && Theme.inside(mx, my, recX(), 8, 96, 16)) { toggleRecording(); return true; }
        if (evB == 0 && !hideUi) {
            if (Theme.inside(mx, my, vw - 24, 8, 16, 16)) { onClose(); return true; }
            long dur = Math.max(1, p.duration());
            if (Theme.inside(mx, my, tlX, tlY - 5, tlW, 16)) {
                scrubbing = true;
                scrubTo = (long) (Math.max(0, Math.min(1, (mx - tlX) / tlW)) * dur);
                return true;
            }
            if (Theme.inside(mx, my, barX + 10, row1, 44, 16)) { p.togglePause(); return true; }
            int x = barX + 60;
            for (int i = 0; i < SessionPlayer.SPEEDS.length; i++) {
                if (Theme.inside(mx, my, x, row1, 32, 16)) { p.speedIdx = i; return true; }
                x += 34;
            }
            x = barX + 10;
            for (SessionCamera.Mode m : SessionCamera.Mode.values()) {
                int w = Theme.width(font, m.label) + 8;
                if (Theme.inside(mx, my, x, row2, w, 16)) { SessionCamera.setMode(m); return true; }
                x += w + 2;
            }
            x += 6;
            int nw = Theme.width(font, "Next player") + 8;
            if (Theme.inside(mx, my, x, row2, nw, 16)) { SessionCamera.nextTarget(); return true; }
            if (Theme.inside(mx, my, barX + barW - 10 - 64, row2, 64, 16)) { Mc.setScreen(new SessionScreen(p)); return true; }
            if (Theme.inside(mx, my, barX, barY, barW, barH)) return true;
        }
        looking = true;
        lastMx = evX;
        lastMy = evY;
        return true;
    }

    @Override
    protected boolean onDrag(double evX, double evY, int evB, double dx, double dy) {
        if (scrubbing) {
            long dur = Math.max(1, p.duration());
            scrubTo = (long) (Math.max(0, Math.min(1, (evX / k - tlX) / tlW)) * dur);
            return true;
        }
        if (looking) {
            SessionCamera.look((evX - lastMx) * 0.35, (evY - lastMy) * 0.35);
            lastMx = evX;
            lastMy = evY;
            return true;
        }
        return false;
    }

    @Override
    protected boolean onRelease(double evX, double evY, int evB) {
        if (scrubbing && scrubTo >= 0) p.seek(scrubTo);
        scrubbing = false;
        scrubTo = -1;
        looking = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int step = scrollY > 0 ? 1 : scrollY < 0 ? -1 : 0;
        switch (SessionCamera.mode) {
            case FOLLOW -> SessionCamera.zoom(step);
            case ORBIT -> Prefs.Replay.ORBIT.set(Prefs.Replay.ORBIT.i() - step);
            case FREE -> Prefs.Replay.FLY_SPEED.set(Prefs.Replay.FLY_SPEED.i() + step * 2);
            default -> {}
        }
        return true;
    }

    @Override
    protected boolean onKey(int key) {
        switch (key) {
            case 80, 75 -> p.togglePause();                               // P, K
            case 263 -> seekBy(shift() ? -30_000 : -5_000);               // Left
            case 262 -> seekBy(shift() ? 30_000 : 5_000);                 // Right
            case 265 -> SessionHud.speed(p, 1);                           // Up
            case 264 -> SessionHud.speed(p, -1);                          // Down
            case 266 -> SessionHud.jump(p, true);                         // Page Up
            case 267 -> SessionHud.jump(p, false);                        // Page Down
            case 78 -> SessionCamera.nextTarget();                        // N
            case 82 -> restart();                                         // R
            case 72 -> hideUi = !hideUi;                                  // H
            case 86 -> toggleRecording();                                 // V
            case 74 -> Mc.setScreen(new SessionScreen(p));                // J
            case 49, 50, 51, 52 -> SessionCamera.setMode(SessionCamera.Mode.values()[key - 49]); // 1-4
            case 77 -> SessionCamera.setMode(SessionCamera.Mode.FREE);    // M (as before)
            default -> { return false; }                                  // Esc leaves
        }
        return true;
    }

    @Override
    protected boolean onKeyUp(int key) {
        return false;
    }
}
