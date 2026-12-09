package vantage.replay;

import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Theme;
import vantage.config.Prefs;
import vantage.combat.HitQuality;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;

/**
 * Controls for the 3D replay, drawn over the live world. The screen takes the keyboard and mouse so
 * your real player stays still while you fly the camera.
 *
 * P or K: play/pause - Left/Right: seek 2 s - 1 to 5: camera - WASD, Space, Shift: fly (free camera)
 * Ctrl: fly faster - drag: look around - scroll: fly speed / orbit distance - F: flip broadcast side
 * H: hide controls - V: record MP4 - R: restart - B: hitboxes - N: reach lines - Esc: exit
 */
public class Replay3DScreen extends VScreen {
    /** Ghost hits (hits the server never registered) are violet everywhere in the replay. */
    static final int GHOST = 0xFFB197FC;
    private static final String[] SPEED_LABELS = {"0.25x", "0.5x", "1x", "2x", "4x"};

    /** Movement keys held this frame, for the free camera. */
    public static final class Input {
        double forward, strafe, up;
        boolean fast;
    }

    private final Replay3D r;
    private final Screen back;
    private final Set<Integer> held = new HashSet<>();
    private long lastNanos = System.nanoTime();
    private boolean hideUi;
    private boolean scrubbing;
    private boolean looking;
    private double lastMx, lastMy;

    /**
     * The replay's controls and labels always draw as if Minecraft's GUI scale were 2, whatever the
     * player's own GUI scale is (only this screen; the rest of the game keeps its scale). k is how much
     * bigger than the game's GUI that is, and vw x vh is the screen's size in those scale-2 units.
     */
    private static final int FIXED_SCALE = 2;
    private static final int MIN_W = 400, MIN_H = 240;
    private float k = 1;
    private int vw, vh;

    // layout
    private int barX, barY, barW, barH, tlX, tlY, tlW;

    // MP4 recording
    private ReplayRecorder recorder;
    private long endReachedAt;
    private String notice;
    private long noticeAt;

    private int recX() { return vw - 24 - 6 - 96; }

    public Replay3DScreen(Replay3D r, Screen back) {
        super(Component.literal("3D replay"));
        this.r = r;
        this.back = back;
        int others = r.rec.extras == null ? 0 : r.rec.extras.length;
        String who = others > 0 ? " and " + others + (others == 1 ? " other player" : " other players") : "";
        if (r.stage != null && r.original) {
            notice = "On the real spot: blocks reset to the start of the fight" + who + ". Every block goes back when you leave.";
        } else if (r.stage != null) {
            notice = "Rebuilt the arena above you (" + r.arenaBlocks / 1000 + "k blocks, " + r.stage.changes()
                    + " placed/broken" + who + "). Only you see these blocks; they're removed when you leave.";
        } else {
            notice = "No blocks were recorded for this fight (from before 1.8.0), so it plays on the ground here.";
        }
        noticeAt = System.currentTimeMillis();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // The world is the picture: no blur or dim behind this screen
    @Override
    protected void drawBackground(Gfx g, int mx, int my, float delta) {
    }

    @Override
    protected void init() {
        super.init();
        k = fixedScale();
        vw = Math.round(width / k);
        vh = Math.round(height / k);
        barW = Math.min(520, vw - 16);
        barH = 50;
        barX = (vw - barW) / 2;
        barY = vh - barH - 8;
        tlX = barX + 10;
        tlW = barW - 20;
        tlY = barY + 8;
    }

    /** GUI scale 2 over the game's own, or 1 (its own) for windows too small to fit scale 2. */
    private static float fixedScale() {
        Minecraft mc = Minecraft.getInstance();
        double game = mc.getWindow().getGuiScale();
        int fbW = mc.getWindow().getWidth(), fbH = mc.getWindow().getHeight();
        int scale = FIXED_SCALE;
        while (scale > 1 && (fbW / scale < MIN_W || fbH / scale < MIN_H)) scale--;
        return game <= 0 ? 1 : (float) (scale / game);
    }

    @Override
    public void onClose() {
        r.stop();
        Mc.setScreen(back);
    }

    @Override
    public void removed() {
        // Covers every way out (Esc, disconnect, another screen opening): always put the game back
        stopRecording();
        r.stop();
        vantage.config.Settings.saveIfDirty();
        super.removed();
    }

    private Input input() {
        Input in = new Input();
        if (r.mode != Replay3D.Mode.FREE) return in;
        if (held.contains(87)) in.forward += 1;   // W
        if (held.contains(83)) in.forward -= 1;   // S
        if (held.contains(68)) in.strafe += 1;    // D
        if (held.contains(65)) in.strafe -= 1;    // A
        if (held.contains(32)) in.up += 1;        // Space
        if (held.contains(340) || held.contains(344)) in.up -= 1; // Shift
        in.fast = held.contains(341) || held.contains(345);       // Ctrl
        return in;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void draw(Gfx g, int mx, int my, float delta) {
        if (Math.abs(fixedScale() - k) > 0.001f) init();
        drawVanilla(g, mx, my, delta);
        g.push();
        g.scale(k, k);
        try {
            drawScaled(g, Math.round(mx / k), Math.round(my / k), delta);
        } finally {
            g.pop();
        }
    }

    private void drawScaled(Gfx g, int mx, int my, float delta) {
        long now = System.nanoTime();
        double dt = Math.min(100, (now - lastNanos) / 1_000_000.0);
        lastNanos = now;
        r.frame(Minecraft.getInstance(), dt, input());

        ReplayOverlay.draw(g, font, r, vw, vh, delta);

        // a recording ends one second after the fight does
        if (recorder != null) {
            if (ReplayRecorder.active != recorder) {
                recorder = null; // ffmpeg stopped on its own (error is reported in chat)
            } else if (!r.playing && r.playhead >= r.dur) {
                if (endReachedAt == 0) endReachedAt = System.currentTimeMillis();
                else if (System.currentTimeMillis() - endReachedAt > 1000) stopRecording();
            } else {
                endReachedAt = 0;
            }
        }
        if (r.buildProgress() < 1) {
            String b = "Building the arena... " + Math.round(r.buildProgress() * 100) + "%";
            int bw = font.width(b) + 16;
            Theme.box(g, vw / 2 - bw / 2, vh / 2 - 8, bw, 16, Theme.floating(0xE0101318));
            g.text(font, b, vw / 2 - font.width(b) / 2, vh / 2 - 4, Theme.accentSoft(), true);
        }
        drawRecord(g, mx, my);
        if (notice != null && System.currentTimeMillis() - noticeAt < 8000) {
            int nw = Math.min(vw - 16, font.width(notice) + 12);
            Theme.box(g, vw / 2 - nw / 2, 30, nw, 14, Theme.floating(0xE0101318));
            g.text(font, notice, vw / 2 - nw / 2 + 6, 33, Theme.WARN, true);
        }

        drawWinner(g);

        if (hideUi) {
            String h = "H shows the controls";
            g.text(font, h, vw - 8 - font.width(h), vh - 14, 0x80FFFFFF, true);
            return;
        }

        drawHeader(g, mx, my);
        drawChips(g);
        drawHitPill(g);
        drawTakenPill(g);
        drawBar(g, mx, my);
    }

    private void drawHeader(Gfx g, int mx, int my) {
        FightRecord rec = r.rec;
        String res = rec.resultText();
        String title = res + "  vs " + rec.opponent;
        int w = font.width(title) + font.width("   3D REPLAY") + 22;
        Theme.glass(g, 8, 8, w, 20, Theme.BG);
        Theme.topEdge(g, 8, 8, w, 20, 1, rec.resultColor());
        g.text(font, res, 16, 14, rec.resultColor(), true);
        g.text(font, "vs " + rec.opponent, 16 + font.width(res + "  "), 14, Theme.TEXT, true);
        g.text(font, "3D REPLAY", 8 + w - 8 - font.width("3D REPLAY"), 14, Theme.accentSoft(), true);

        boolean xHov = Theme.inside(mx, my, vw - 24, 8, 16, 16);
        Theme.box(g, vw - 24, 8, 16, 16, xHov ? Theme.BAD : Theme.BUTTON);
        g.text(font, "x", vw - 19, 12, Theme.TEXT, true);

        String hint = switch (r.mode) {
            case FREE -> "WASD fly · Space/Shift up/down · Ctrl faster · drag to look · scroll: speed " + Prefs.Replay.FLY_SPEED.i()
                    + (Minecraft.getInstance().hasSingleplayerServer() ? "" : " · stays within 12 blocks of the fight on servers");
            case ORBIT -> "Circling the fight · scroll: distance " + Prefs.Replay.ORBIT.i();
            case BROADCAST -> "Side-on TV angle · F flips side";
            case YOU -> "Through your eyes";
            case THEM -> "Through " + r.rec.opponent + "'s eyes";
        };
        int hw = font.width(hint) + 12;
        Theme.box(g, vw / 2 - hw / 2, 10, hw, 14, Theme.floating(0xC0101318));
        g.text(font, hint, vw / 2 - font.width(hint) / 2, 13, Theme.LABEL, true);
    }

    private void drawRecord(Gfx g, int mx, int my) {
        int x = recX(), y = 8, w = 96;
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        if (recorder != null) {
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            Theme.box(g, x, y, w, 16, hov ? Theme.lighten(Theme.BAD) : Theme.BAD);
            String t = (blink ? "\u25cf " : "  ") + "Stop " + Theme.clock(recorder.elapsedMs());
            g.text(font, t, x + w / 2 - font.width(t) / 2, y + 4, Theme.TEXT, true);
        } else if (!hideUi) {
            Theme.box(g, x, y, w, 16, hov ? Theme.BUTTON_HOVER : Theme.BUTTON);
            g.text(font, "\u25cf", x + 8, y + 4, Theme.BAD, true);
            g.text(font, "Record MP4", x + 8 + font.width("\u25cf "), y + 4, Theme.TEXT, true);
        }
    }

    private void toggleRecording() {
        if (recorder != null) { stopRecording(); return; }
        r.seekTo(0);
        r.playing = true;
        String why = ReplayRecorder.start(r.rec.resultText() + "-vs-" + r.rec.opponent);
        if (why != null) {
            notice = why;
            noticeAt = System.currentTimeMillis();
            return;
        }
        recorder = ReplayRecorder.active;
        endReachedAt = 0;
        notice = "Recording from the start. It stops by itself at the end; switch cameras any time.";
        noticeAt = System.currentTimeMillis();
    }

    private void stopRecording() {
        if (recorder == null) return;
        recorder.stop();
        recorder = null;
        notice = "Saving video... it will open in vantage-videos when ready.";
        noticeAt = System.currentTimeMillis();
    }

    private void drawChips(Gfx g) {
        chip(g, 8, 34, "Hits " + r.hits, Theme.HITS);
        chip(g, 8, 48, "Combo " + r.combo, Theme.accentSoft());
        chip(g, 8, 62, "Taken " + r.taken, Theme.BAD);
        FightRecord rec = r.rec;
        if (rec.oppReachN > 0) {
            String t = String.format("Their reach avg %.2f  max %.2f", rec.oppReachAvg, rec.oppReachMax)
                    + (rec.oppLongHits > 0 ? "  · " + rec.oppLongHits + " long" : "");
            chip(g, 8, 76, t, rec.oppLongHits > 0 ? Theme.BAD : Theme.LABEL);
        }
        int[] gc = r.ghostCount();
        int chipY = rec.oppReachN > 0 ? 90 : 76;
        if (gc[1] > 0) {
            chip(g, 8, chipY, "Ghost hits " + gc[0] + " of " + gc[1], gc[0] > 0 ? GHOST : Theme.LABEL);
            chipY += 14;
        }
        String keys = "B hitboxes " + (Prefs.Replay.HITBOXES.on() ? "on" : "off") + " · N reach lines " + (Prefs.Replay.REACH_LINES.on() ? "on" : "off");
        chip(g, 8, chipY, keys, Theme.DIM);
    }

    /** Who won, once the replay reaches the moment the fight ended. */
    private void drawWinner(Gfx g) {
        FightRecord rec = r.rec;
        double since = r.playhead - rec.durationMs;
        if (since < 0) return;
        float a = (float) Math.min(1, since / 300.0);
        String you = r.actor(false).getName().getString();
        String title = rec.result == FightRecord.WIN ? you + " WINS"
                : rec.result == FightRecord.LOSS ? rec.opponent + " WINS" : "FIGHT OVER";
        int color = rec.result == FightRecord.WIN ? Theme.GOOD : rec.result == FightRecord.LOSS ? Theme.BAD : Theme.LABEL;
        String sub = r.hits + " hits · " + r.taken + " taken · " + Theme.clock(rec.durationMs);
        int tw = font.width(title) * 2, sw = font.width(sub);
        int w = Math.max(tw, sw) + 28, h = 44, x = vw / 2 - w / 2, y = vh / 2 - 70;
        Theme.box(g, x, y, w, h, Theme.fade(Theme.floating(0xE0101318), a));
        Theme.topEdge(g, x, y, w, h, 2, Theme.fade(color, a));
        g.push();
        g.translate(vw / 2f - tw / 2f, y + 8);
        g.scale(2f, 2f);
        g.text(font, title, 0, 0, Theme.fade(color, a), true);
        g.pop();
        g.text(font, sub, vw / 2 - sw / 2, y + 30, Theme.fade(Theme.LABEL, a), true);
    }

    /** Their hit on you: the reach it was measured at (red when long), under your own hit pill. */
    private void drawTakenPill(Gfx g) {
        if (r.lastTakenShownAt == 0) return;
        long age = System.currentTimeMillis() - r.lastTakenShownAt;
        if (age < 0 || age > 900) return;
        float a = age < 600 ? 1f : 1f - (age - 600) / 300f;
        boolean measured = r.lastTakenReach >= 0;
        boolean isLong = (r.lastTakenBits & Track.T_LONG) != 0;
        String how = (r.lastTakenBits & Track.T_CRIT) != 0 ? "CRIT" : (r.lastTakenBits & Track.T_SPRINT) != 0 ? "SPRINT" : "HIT";
        String text = (measured ? String.format("%.2f", r.lastTakenReach) : ReplayOverlay.whyNot(r.lastTakenBits)) + "  " + r.rec.opponent + " " + how
                + (isLong ? "  LONG REACH" : "");
        int color = isLong ? Theme.BAD : measured ? 0xFFFF922B : Theme.DIM;
        int w = font.width(text) + 12, x = vw / 2 - w / 2, y = vh / 2 + 40;
        Theme.box(g, x, y, w, 13, Theme.fade(Theme.floating(0xE0101318), a));
        Theme.leftEdge(g, x, y, w, 13, 2, Theme.fade(color, a));
        g.text(font, text, x + 7, y + 3, Theme.fade(color, a), true);
    }

    private void chip(Gfx g, int x, int y, String text, int color) {
        int w = font.width(text) + 10;
        Theme.box(g, x, y, w, 12, Theme.floating(0xC0101318));
        g.text(font, text, x + 5, y + 2, color, true);
    }

    private void drawHitPill(Gfx g) {
        if (r.lastTier == null) return;
        long age = System.currentTimeMillis() - r.lastHitShownAt;
        if (age < 0 || age > 900) return;
        float a = age < 600 ? 1f : 1f - (age - 600) / 300f;
        String text = String.format("%.2f  %s", r.lastReach, r.lastTier.label) + (r.lastGhost ? "  · GHOST HIT" : "");
        int w = font.width(text) + 12, x = vw / 2 - w / 2, y = vh / 2 + 24;
        Theme.box(g, x, y, w, 13, Theme.fade(Theme.floating(0xE0101318), a));
        Theme.leftEdge(g, x, y, w, 13, 2, Theme.fade(r.lastTier.color(), a));
        g.text(font, text, x + 7, y + 3, Theme.fade(r.lastTier.color(), a), true);
    }

    private void drawBar(Gfx g, int mx, int my) {
        Theme.glass(g, barX, barY, barW, barH, Theme.BG);

        // timeline with hit ticks
        Theme.box(g, tlX, tlY, tlW, 6, Theme.OFF);
        int prog = (int) Math.round(r.playhead / r.dur * tlW);
        if (prog > 0) Theme.box(g, tlX, tlY, Math.max(2, prog), 6, Theme.accent());
        if (r.rec.et != null) {
            for (int i = 0; i < r.rec.et.length; i++) {
                int x = tlX + (int) Math.round(r.rec.et[i] / (double) r.dur * (tlW - 1));
                int k = r.rec.ek[i];
                int col = k == 0 ? (r.rec.eq != null ? HitQuality.byCode(r.rec.eq[i]).color() : Theme.GOOD)
                        : k == 1 ? Theme.BAD : k == 3 ? Theme.INFO : Theme.DIM;
                boolean longHit = k == 1 && r.rec.eq != null && (r.rec.eq[i] & Track.T_LONG) != 0;
                boolean ghost = k == 0 && r.reg(i) == vantage.combat.HitReg.REG_GHOST;
                if (longHit) g.fill(x - 1, tlY - 5, x + 2, tlY + 11, Theme.BAD); // long reach on you: taller mark
                else if (ghost) { // ghost hit: a violet mark with a dot above it
                    g.fill(x, tlY - 2, x + 1, tlY + 8, GHOST);
                    g.fill(x - 1, tlY - 6, x + 2, tlY - 3, GHOST);
                }
                else g.fill(x, tlY - 2, x + 1, tlY + 8, col);
            }
        }
        g.fill(tlX + prog - 1, tlY - 3, tlX + prog + 1, tlY + 9, Theme.TEXT);

        // buttons
        int by = barY + 24;
        String play = r.playing ? "Pause" : (r.playhead >= r.dur ? "Replay" : "Play");
        button(g, barX + 10, by, 44, play, true, mx, my);
        int x = barX + 60;
        for (int i = 0; i < SPEED_LABELS.length; i++) {
            button(g, x, by, 32, SPEED_LABELS[i], i == r.speedIdx, mx, my);
            x += 34;
        }
        x += 6;
        Replay3D.Mode[] modes = Replay3D.Mode.values();
        for (int i = 0; i < modes.length; i++) {
            int w = font.width(modes[i].label) + 10;
            if (x + w > barX + barW - 62) break;
            button(g, x, by, w, modes[i].label, modes[i] == r.mode, mx, my);
            x += w + 2;
        }
        String time = Theme.clock((long) r.playhead) + " / " + Theme.clock(r.dur);
        g.text(font, time, barX + barW - 10 - font.width(time), by + 5, Theme.LABEL, true);
    }

    private void button(Gfx g, int x, int y, int w, String text, boolean on, int mx, int my) {
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        Theme.box(g, x, y, w, 16, on ? (hov ? Theme.lighten(Theme.accent()) : Theme.accent()) : (hov ? Theme.ROW_HOVER : Theme.CONTROL));
        g.text(font, text, x + w / 2 - font.width(text) / 2, y + 4, Theme.TEXT, true);
    }

    // ------------------------------------------------------------------ input

    private void togglePlay() {
        if (!r.playing && r.playhead >= r.dur) r.seekTo(0);
        r.playing = !r.playing;
    }

    private void seekMouse(double mx) {
        r.seekTo((mx - tlX) / tlW * r.dur);
    }

    @Override
    protected boolean onClick(double evX, double evY, int evB, boolean doubled) {
        double mx = evX / k, my = evY / k;
        if (evB == 0 && (recorder != null || !hideUi) && Theme.inside(mx, my, recX(), 8, 96, 16)) {
            toggleRecording();
            return true;
        }
        if (evB == 0 && !hideUi) {
            if (Theme.inside(mx, my, vw - 24, 8, 16, 16)) { onClose(); return true; }
            if (Theme.inside(mx, my, tlX, tlY - 5, tlW, 16)) { scrubbing = true; seekMouse(mx); return true; }
            int by = barY + 24;
            if (Theme.inside(mx, my, barX + 10, by, 44, 16)) { togglePlay(); return true; }
            int x = barX + 60;
            for (int i = 0; i < SPEED_LABELS.length; i++) {
                if (Theme.inside(mx, my, x, by, 32, 16)) { r.speedIdx = i; return true; }
                x += 34;
            }
            x += 6;
            for (Replay3D.Mode m : Replay3D.Mode.values()) {
                int w = font.width(m.label) + 10;
                if (x + w > barX + barW - 62) break;
                if (Theme.inside(mx, my, x, by, w, 16)) { r.setMode(m); return true; }
                x += w + 2;
            }
            if (Theme.inside(mx, my, barX, barY, barW, barH)) return true;
        }
        // anywhere else: drag to look (free camera)
        looking = true;
        lastMx = evX;
        lastMy = evY;
        return true;
    }

    @Override
    protected boolean onDrag(double evX, double evY, int evB, double dx, double dy) {
        if (scrubbing) { seekMouse(evX / k); return true; }
        if (looking) {
            if (r.mode == Replay3D.Mode.FREE) r.look((evX - lastMx) * 0.35, (evY - lastMy) * 0.35);
            lastMx = evX;
            lastMy = evY;
            return true;
        }
        return false;
    }

    @Override
    protected boolean onRelease(double evX, double evY, int evB) {
        scrubbing = false;
        looking = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int step = scrollY > 0 ? 1 : scrollY < 0 ? -1 : 0;
        if (r.mode == Replay3D.Mode.ORBIT) Prefs.Replay.ORBIT.set(Prefs.Replay.ORBIT.i() - step);
        else Prefs.Replay.FLY_SPEED.set(Prefs.Replay.FLY_SPEED.i() + step * 2);
        return true;
    }

    @Override
    protected boolean onKey(int key) {
        held.add(key);
        switch (key) {
            case 80, 75 -> togglePlay();                                   // P, K
            case 263 -> r.seekTo(r.playhead - 2000);                       // Left
            case 262 -> r.seekTo(r.playhead + 2000);                       // Right
            case 82 -> { r.seekTo(0); r.playing = true; }                  // R
            case 72 -> hideUi = !hideUi;                                   // H
            case 86 -> toggleRecording();                                  // V: record video
            case 70 -> r.flipBroadcastSide();                              // F
            case 66 -> Prefs.Replay.HITBOXES.toggle();                     // B: hitboxes
            case 78 -> Prefs.Replay.REACH_LINES.toggle();                  // N: reach lines
            case 49, 50, 51, 52, 53 -> r.setMode(Replay3D.Mode.values()[key - 49]); // 1-5
            default -> { return false; }                 // Esc closes
        }
        return true;
    }

    @Override
    protected boolean onKeyUp(int key) {
        held.remove(key);
        return true;
    }
}
