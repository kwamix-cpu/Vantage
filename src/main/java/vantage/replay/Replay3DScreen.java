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
 * P or K: play/pause - Left/Right: seek 2 s - , and .: step one tick - 1 to 6: camera
 * WASD, Space, Shift: fly (free camera) - Ctrl: fly faster - drag: look around - scroll: fly speed / orbit
 * distance - Alt+scroll: zoom (Z resets) - F: flip broadcast side - H: hide controls - V: record MP4
 * R: restart - B: hitboxes - N: reach lines - Esc: exit
 *
 * Camera path (keyframes): C adds a keyframe where the camera is - X or Delete removes the one at the
 * playhead (Shift+X twice clears all) - [ and ]: previous/next keyframe - G: how the camera moves to the
 * next keyframe - drag a keyframe on the timeline to retime it, right-click to delete it.
 * Trim: I sets the start, O the end, U clears both. Playback and MP4 recording keep to the trimmed part.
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
    /** The fight metrics panel on the right (T). Off at first in coach replays, where the coach's card is there. */
    private boolean metrics;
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
    private int laneY, row1, row2;

    // camera keyframes
    private int selKey = -1;
    private int dragKey = -1;
    private boolean keyMoved;
    private long clearArmedAt;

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
            notice = "No blocks were recorded for this fight (it's from an older version), so it plays on the ground here.";
        }
        noticeAt = System.currentTimeMillis();
        metrics = r.coach == null;
        stats = new FightMetrics(r.rec);
    }

    private final FightMetrics stats;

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
        barH = 68;
        barX = (vw - barW) / 2;
        barY = vh - barH - 8;
        tlX = barX + 10;
        tlW = barW - 20;
        tlY = barY + 8;
        laneY = tlY + 16;   // keyframe diamonds, centred on this line
        row1 = barY + 30;
        row2 = barY + 48;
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
        if (r.mode == Replay3D.Mode.PATH && (held.contains(87) || held.contains(83) || held.contains(68) || held.contains(65))) {
            takeOver(); // flying from the camera path: the free camera picks up exactly where it is
        }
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
        if (r.coach != null) r.coach.update(r, Prefs.Coach.REPLAY_PAUSE.on());

        // a recording ends one second after the fight does
        if (recorder != null) {
            if (ReplayRecorder.active != recorder) {
                recorder = null; // ffmpeg stopped on its own (error is reported in chat)
            } else if (!r.playing && r.playhead >= r.end()) {
                if (endReachedAt == 0) endReachedAt = System.currentTimeMillis();
                else if (System.currentTimeMillis() - endReachedAt > 1000) stopRecording();
            } else {
                endReachedAt = 0;
            }
        }
        if (r.buildProgress() < 1) {
            String b = "Building the arena... " + Math.round(r.buildProgress() * 100) + "%";
            int bw = Theme.width(font, b) + 16;
            Theme.box(g, vw / 2 - bw / 2, vh / 2 - 8, bw, 16, Theme.floating(0xE0101318));
            g.text(font, b, vw / 2 - Theme.width(font, b) / 2, vh / 2 - 4, Theme.accentSoft(), true);
        }
        drawRecord(g, mx, my);
        if (notice != null && System.currentTimeMillis() - noticeAt < 8000) {
            int nw = Math.min(vw - 16, Theme.width(font, notice) + 12);
            Theme.box(g, vw / 2 - nw / 2, 30, nw, 14, Theme.floating(0xE0101318));
            g.text(font, notice, vw / 2 - nw / 2 + 6, 33, Theme.WARN, true);
        }

        drawWinner(g);

        if (hideUi) {
            String h = "H shows the controls";
            g.text(font, h, vw - 8 - Theme.width(font, h), vh - 14, 0x80FFFFFF, true);
            return;
        }

        if (selKey >= r.path.size()) selKey = -1;
        ReplayOverlay.drawPath(g, font, r, vw, vh, selKey);
        drawHeader(g, mx, my);
        drawChips(g);
        drawHitPill(g);
        drawTakenPill(g);
        drawBar(g, mx, my);
        drawEvents(g);
        if (metrics) stats.draw(g, font, vw - 8 - FightMetrics.W, 30, barY - 8 - 30 - 18);
        else drawCoach(g);
    }

    /** The last few things that happened before the playhead, as a line of timed events over the controls. */
    private void drawEvents(Gfx g) {
        java.util.List<FightMetrics.Event> ev = stats.recent(r.playhead, 4);
        if (ev.isEmpty()) return;
        StringBuilder sb = new StringBuilder();
        int w = 12;
        for (FightMetrics.Event e : ev) w += Theme.width(font, Theme.clock(e.at()) + "  " + e.text()) + 16;
        w = Math.min(barW, w);
        int x = barX + (barW - w) / 2, y = barY - 18;
        Theme.overlay(g, x, y, w, 14);
        int tx = x + 7;
        for (int i = 0; i < ev.size(); i++) {
            FightMetrics.Event e = ev.get(i);
            String t = Theme.clock(e.at());
            if (tx + Theme.width(font, t + "  " + e.text()) > x + w - 4) break;
            g.text(font, t, tx, y + 3, Theme.DIM, true);
            tx += Theme.width(font, t + " ");
            g.text(font, e.text(), tx, y + 3, i == ev.size() - 1 ? e.color() : Theme.mix(e.color(), Theme.LABEL, 0.5f), true);
            tx += Theme.width(font, e.text()) + 6;
            if (i < ev.size() - 1) { Theme.dot(g, tx, y + 6, 1, Theme.DIM); tx += 8; }
        }
    }

    /** The coach replay's card: the moment the playhead is at, what happened and what to do. */
    private void drawCoach(Gfx g) {
        CoachReplay c = r.coach;
        if (c == null) return;
        int cw = Math.min(250, vw / 3), x = vw - 8 - cw, y = 30;
        int i = c.current(r.playhead);
        String keys = "J / L previous / next moment \u00b7 M pause " + (Prefs.Coach.REPLAY_PAUSE.on() ? "on" : "off");
        if (i < 0) {
            int next = c.step(r.playhead, true);
            String t = c.moments.isEmpty() ? "Nothing stood out in this fight." : next < 0 ? "No more moments." : "Next moment in " + Math.max(1, Math.round((c.moments.get(next).at() - r.playhead) / 1000.0)) + "s";
            Theme.overlay(g, x, y, cw, 30);
            Theme.topEdge(g, x, y, cw, 30, 1, Theme.accent());
            g.text(font, "COACH", x + 8, y + 6, Theme.accentSoft(), true);
            g.text(font, t, x + 8 + Theme.width(font, "COACH  "), y + 6, Theme.LABEL, true);
            g.text(font, keys, x + 8, y + 18, Theme.DIM, true);
            return;
        }
        CoachReplay.Moment m = c.moments.get(i);
        java.util.List<String> lines = wrapParas(m.advice(), cw - 16);
        boolean paused = c.pausedOn == i && !r.playing;
        int h = 22 + lines.size() * 11 + (paused ? 13 : 0) + 14;
        Theme.overlay(g, x, y, cw, h);
        Theme.topEdge(g, x, y, cw, h, 2, m.col());
        String kind = kindLabel(m);
        g.text(font, kind, x + 8, y + 7, m.col(), true);
        String title = Theme.fit(font, m.title(), cw - 16 - Theme.width(font, kind + "  ") - Theme.width(font, "  " + Theme.clock(m.at()))) + "  " + Theme.clock(m.at());
        g.text(font, title, x + 8 + Theme.width(font, kind + "  "), y + 7, Theme.TEXT, true);
        int ly = y + 20;
        for (String line : lines) {
            g.text(font, line, x + 8, ly, Theme.LABEL, true);
            ly += 11;
        }
        if (paused) {
            g.text(font, "Paused on a key moment: P to carry on", x + 8, ly + 1, Theme.WARN, true);
            ly += 13;
        }
        g.text(font, keys, x + 8, ly + 2, Theme.DIM, true);
        // what else happened at the same moment, so no feedback hides behind another card
        int cy = y + h + 4;
        for (int j : c.alongside(i)) {
            CoachReplay.Moment o = c.moments.get(j);
            java.util.List<String> ol = wrapParas(o.advice(), cw - 16);
            if (ol.size() > 3) ol = ol.subList(0, 3);
            int oh = 20 + ol.size() * 11;
            if (cy + oh > vh - 60) break;
            Theme.overlay(g, x, cy, cw, oh);
            Theme.topEdge(g, x, cy, cw, oh, 1, o.col());
            String ok = kindLabel(o);
            g.text(font, ok, x + 8, cy + 6, o.col(), true);
            g.text(font, Theme.fit(font, o.title(), cw - 16 - Theme.width(font, ok + "  ")), x + 8 + Theme.width(font, ok + "  "), cy + 6, Theme.TEXT, true);
            int oy = cy + 18;
            for (String line : ol) {
                g.text(font, line, x + 8, oy, Theme.LABEL, true);
                oy += 11;
            }
            cy += oh + 4;
        }
    }

    private static String kindLabel(CoachReplay.Moment m) {
        if (m.kind() == CoachReplay.TIP) return m.title().startsWith("Coach noticed") ? "COACH" : "LIVE TIP";
        return m.kind() == CoachReplay.GOOD ? "GOOD" : m.kind() == CoachReplay.BAD ? "MISTAKE" : "NOTE";
    }

    /** Wraps text that may hold several paragraphs (split on new lines). */
    private java.util.List<String> wrapParas(String text, int w) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String p : text.split("\n")) out.addAll(Theme.wrap(font, p, w));
        return out;
    }

    /** J / L: the previous or next coach moment, paused there. */
    private void jumpMoment(boolean forward) {
        CoachReplay c = r.coach;
        if (c == null) return;
        int i = c.step(r.playhead, forward);
        if (i < 0) { say(forward ? "No more moments." : "This is the first moment."); return; }
        r.playing = false;
        r.seekTo(c.moments.get(i).at());
        c.pausedOn = i;
    }

    private void drawHeader(Gfx g, int mx, int my) {
        FightRecord rec = r.rec;
        String res = rec.resultText();
        String title = res + "  vs " + rec.opponent;
        String tag = r.coach != null ? "COACH REPLAY" : "3D REPLAY";
        int w = Theme.width(font, title) + Theme.width(font, tag) + 46;
        Theme.overlay(g, 8, 8, w, 20);
        // the result as a dot, then who it was against, then the kind of replay in an accent tag
        Theme.statusDot(g, 17, 18, rec.resultColor());
        g.text(font, res, 24, 14, rec.resultColor(), true);
        g.text(font, "vs " + rec.opponent, 24 + Theme.width(font, res + "  "), 14, Theme.TEXT, true);
        int tw = Theme.width(font, tag) + 10, tagX = 8 + w - 5 - tw;
        Theme.pill(g, tagX, 11, tw, 14, Theme.alpha(Theme.accent(), 0x40));
        g.text(font, tag, tagX + 5, 14, Theme.accentSoft(), true);

        boolean xHov = Theme.inside(mx, my, vw - 24, 8, 16, 16);
        Theme.card(g, vw - 24, 8, 16, 16, xHov ? Theme.BAD : Theme.alpha(Theme.GLASS, 0xE0), xHov);
        g.text(font, "\u00d7", vw - 19, 12, Theme.TEXT, true);

        String zoom = r.zoomFov > 0 ? " · zoom " + Math.round(r.zoomFov) + "\u00b0 (Z resets)" : "";
        String hint = switch (r.mode) {
            case FREE -> "WASD fly · Space/Shift up/down · Ctrl faster · drag to look · scroll: speed " + Prefs.Replay.FLY_SPEED.i()
                    + " · Alt+scroll zoom" + zoom
                    + (Minecraft.getInstance().hasSingleplayerServer() ? "" : " · stays within 12 blocks of the fight on servers");
            case ORBIT -> "Circling the fight · scroll: distance " + Prefs.Replay.ORBIT.i() + zoom;
            case BROADCAST -> "Side-on TV angle · F flips side" + zoom;
            case YOU -> "Through your eyes";
            case THEM -> "Through " + r.rec.opponent + "'s eyes";
            case PATH -> "Camera path · " + r.path.size() + (r.path.size() == 1 ? " keyframe" : " keyframes")
                    + " · WASD or drag takes over as free camera";
        };
        int hw = Theme.width(font, hint) + 12;
        Theme.frame(g, vw / 2 - hw / 2, 10, hw, 14, Theme.overlayFill(), Theme.BORDER);
        g.text(font, hint, vw / 2 - Theme.width(font, hint) / 2, 13, Theme.LABEL, true);
    }

    private void drawRecord(Gfx g, int mx, int my) {
        int x = recX(), y = 8, w = 96;
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        if (recorder != null) {
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            Theme.box(g, x, y, w, 16, hov ? Theme.lighten(Theme.BAD) : Theme.BAD);
            String t = (blink ? "\u25cf " : "  ") + "Stop " + Theme.clock(recorder.elapsedMs());
            g.text(font, t, x + w / 2 - Theme.width(font, t) / 2, y + 4, Theme.TEXT, true);
        } else if (!hideUi) {
            Theme.card(g, x, y, w, 16, hov ? Theme.BUTTON_HOVER : Theme.alpha(Theme.GLASS, 0xE0), hov);
            g.text(font, "\u25cf", x + 8, y + 4, Theme.BAD, true);
            g.text(font, "Record MP4", x + 8 + Theme.width(font, "\u25cf "), y + 4, Theme.TEXT, true);
        }
    }

    private void toggleRecording() {
        if (recorder != null) { stopRecording(); return; }
        r.seekTo(r.inMs);
        r.playing = true;
        String why = ReplayRecorder.start(r.rec.resultText() + "-vs-" + r.rec.opponent);
        if (why != null) {
            notice = why;
            noticeAt = System.currentTimeMillis();
            return;
        }
        recorder = ReplayRecorder.active;
        endReachedAt = 0;
        notice = (r.trimmed() ? "Recording the trimmed part." : "Recording from the start.")
                + " It stops by itself at the end; switch cameras any time" + (r.mode == Replay3D.Mode.PATH ? " (filming the camera path)." : ".");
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
            String t = "Their reach avg " + Theme.fixed(rec.oppReachAvg, 2) + "  max " + Theme.fixed(rec.oppReachMax, 2)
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
        chip(g, 8, chipY + 14, "C keyframe · X delete · [ ] jump · G motion · 6 play path", Theme.DIM);
        chip(g, 8, chipY + 28, "I / O trim · U untrim · , . step a tick", Theme.DIM);
        chip(g, 8, chipY + 42, "T " + (r.coach != null ? (metrics ? "coach's notes" : "fight metrics") : metrics ? "hides the metrics" : "fight metrics"), Theme.DIM);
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
        int tw = Theme.width(font, title) * 2, sw = Theme.width(font, sub);
        int w = Math.max(tw, sw) + 28, h = 44, x = vw / 2 - w / 2, y = vh / 2 - 70;
        Theme.frame(g, x, y, w, h, Theme.fade(Theme.overlayFill(), a), Theme.fade(Theme.BORDER, a));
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
        String text = (measured ? Theme.fixed(r.lastTakenReach, 2) : ReplayOverlay.whyNot(r.lastTakenBits)) + "  " + r.rec.opponent + " " + how
                + (isLong ? "  LONG REACH" : "");
        int color = isLong ? Theme.BAD : measured ? 0xFFFF922B : Theme.DIM;
        int w = Theme.width(font, text) + 12, x = vw / 2 - w / 2, y = vh / 2 + 40;
        Theme.frame(g, x, y, w, 13, Theme.fade(Theme.overlayFill(), a), Theme.fade(Theme.BORDER, a));
        Theme.leftEdge(g, x, y, w, 13, 2, Theme.fade(color, a));
        g.text(font, text, x + 7, y + 3, Theme.fade(color, a), true);
    }

    private void chip(Gfx g, int x, int y, String text, int color) {
        int w = Theme.width(font, text) + 10;
        Theme.frame(g, x, y, w, 12, Theme.overlayFill(), Theme.BORDER);
        g.text(font, text, x + 5, y + 2, color, true);
    }

    private void drawHitPill(Gfx g) {
        if (r.lastTier == null) return;
        long age = System.currentTimeMillis() - r.lastHitShownAt;
        if (age < 0 || age > 900) return;
        float a = age < 600 ? 1f : 1f - (age - 600) / 300f;
        String text = Theme.fixed(r.lastReach, 2) + "  " + r.lastTier.label + (r.lastGhost ? "  · GHOST HIT" : "");
        int w = Theme.width(font, text) + 12, x = vw / 2 - w / 2, y = vh / 2 + 24;
        Theme.frame(g, x, y, w, 13, Theme.fade(Theme.overlayFill(), a), Theme.fade(Theme.BORDER, a));
        Theme.leftEdge(g, x, y, w, 13, 2, Theme.fade(r.lastTier.color(), a));
        g.text(font, text, x + 7, y + 3, Theme.fade(r.lastTier.color(), a), true);
    }

    private void drawBar(Gfx g, int mx, int my) {
        Theme.overlay(g, barX, barY, barW, barH);

        // timeline with hit ticks: a rounded track that fills from the accent into violet
        Theme.pill(g, tlX, tlY + 1, tlW, 4, Theme.OFF);
        int prog = tx(r.playhead) - tlX;
        if (prog > 0) Theme.gradientPill(g, tlX, tlY + 1, Math.max(4, prog), 4, Theme.accent(), Theme.mix(Theme.accent(), Theme.accent2(), prog / (float) tlW));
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
        // trimmed-off parts are dimmed, with a bracket at each end of what's kept
        if (r.trimmed()) {
            int ix = tx(r.inMs), ox = tx(r.end());
            if (ix > tlX) g.fill(tlX, tlY - 3, ix, tlY + 9, 0xA0000000);
            if (ox < tlX + tlW) g.fill(ox, tlY - 3, tlX + tlW, tlY + 9, 0xA0000000);
            g.fill(ix, tlY - 4, ix + 1, tlY + 10, Theme.WARN);
            g.fill(ix, tlY - 4, ix + 3, tlY - 3, Theme.WARN);
            g.fill(ix, tlY + 9, ix + 3, tlY + 10, Theme.WARN);
            g.fill(ox - 1, tlY - 4, ox, tlY + 10, Theme.WARN);
            g.fill(ox - 3, tlY - 4, ox, tlY - 3, Theme.WARN);
            g.fill(ox - 3, tlY + 9, ox, tlY + 10, Theme.WARN);
        }
        // coach moments: a flag above the timeline, taller for the ones it pauses on
        if (r.coach != null) {
            for (CoachReplay.Moment m : r.coach.moments) {
                int x = tx(m.at());
                int top = m.key() ? tlY - 7 : tlY - 5;
                g.fill(x - 1, top, x + 2, top + 2, m.col());
                if (m.key()) g.fill(x, top + 2, x + 1, tlY, m.col());
            }
        }
        // the playhead: a white knob with an accent ring
        Theme.dot(g, tlX + prog, tlY + 3, 4, Theme.accent());
        Theme.dot(g, tlX + prog, tlY + 3, 3, 0xFFFFFFFF);

        // camera keyframes: a lane of diamonds under the timeline, joined while the path is in use
        java.util.List<CameraPath.Key> keys = r.path.keys();
        if (keys.size() >= 2) {
            int x0 = tx(keys.get(0).t), x1 = tx(keys.get(keys.size() - 1).t);
            g.fill(x0, laneY, x1, laneY + 1, Theme.alpha(Theme.accentSoft(), r.mode == Replay3D.Mode.PATH ? 200 : 90));
        }
        int hovKey = keyAt(mx, my);
        for (int i = 0; i < keys.size(); i++) {
            int col = i == selKey ? 0xFFFFD43B : i == hovKey ? Theme.TEXT : Theme.accentSoft();
            diamond(g, tx(keys.get(i).t), laneY, col);
        }
        if (keys.isEmpty() && Theme.inside(mx, my, tlX, laneY - 5, tlW, 10)) {
            String t = "Camera keyframes go here: press C";
            g.text(font, t, tlX + tlW / 2 - Theme.width(font, t) / 2, laneY - 4, Theme.DIM, true);
        }

        // row 1: play, speed, trim
        String play = r.playing ? "Pause" : (r.playhead >= r.end() ? "Replay" : "Play");
        button(g, barX + 10, row1, 44, play, true, mx, my);
        int x = barX + 60;
        for (int i = 0; i < SPEED_LABELS.length; i++) {
            button(g, x, row1, 32, SPEED_LABELS[i], i == r.speedIdx, mx, my);
            x += 34;
        }
        x += 6;
        button(g, x, row1, 36, "In", r.inMs > 0, mx, my);
        x += 38;
        button(g, x, row1, 36, "Out", r.outMs < r.dur, mx, my);
        String time = Theme.clock((long) r.playhead) + " / " + Theme.clock(r.dur);
        g.text(font, time, barX + barW - 10 - Theme.width(font, time), row1 + 5, Theme.LABEL, true);

        // row 2: cameras, then keyframe buttons on the right
        int right = keyButtonsX();
        x = barX + 10;
        Replay3D.Mode[] modes = Replay3D.Mode.values();
        for (int i = 0; i < modes.length; i++) {
            int w = Theme.width(font, modes[i].label) + 8;
            if (x + w > right - 6) break;
            button(g, x, row2, w, modes[i].label, modes[i] == r.mode, mx, my);
            x += w + 2;
        }
        int kx = right;
        boolean onKey = r.path.indexNear(r.playhead, CameraPath.SAME_MS) >= 0;
        button(g, kx, row2, 50, onKey ? "Update" : "+ Key", false, mx, my);
        kx += 52;
        if (selKey >= 0) {
            button(g, kx, row2, 62, keys.get(selKey).ease.label, false, mx, my);
            kx += 64;
            boolean hov = Theme.inside(mx, my, kx, row2, 16, 16);
            Theme.card(g, kx, row2, 16, 16, hov ? Theme.BAD : Theme.CONTROL, hov);
            g.text(font, "x", kx + 5, row2 + 4, Theme.TEXT, true);
        }
    }

    /** Left edge of the keyframe buttons (+ Key, motion, delete) on the second row. */
    private int keyButtonsX() { return barX + barW - 10 - 50 - (selKey >= 0 ? 64 + 18 : 0); }

    /** Timeline x for a replay time. */
    private int tx(double t) { return tlX + (int) Math.round(Math.max(0, Math.min(1, t / r.dur)) * tlW); }

    private static void diamond(Gfx g, int x, int y, int color) {
        g.fill(x, y - 3, x + 1, y + 4, color);
        g.fill(x - 1, y - 2, x + 2, y + 3, color);
        g.fill(x - 2, y - 1, x + 3, y + 2, color);
        g.fill(x - 3, y, x + 4, y + 1, color);
    }

    /** The keyframe whose diamond is under the mouse, or -1. */
    private int keyAt(double mx, double my) {
        if (my < laneY - 6 || my > laneY + 6) return -1;
        java.util.List<CameraPath.Key> keys = r.path.keys();
        int best = -1;
        double bestD = 5;
        for (int i = 0; i < keys.size(); i++) {
            double d = Math.abs(tx(keys.get(i).t) - mx);
            if (d <= bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private void button(Gfx g, int x, int y, int w, String text, boolean on, int mx, int my) {
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        if (on) {
            // picked: an accent tint with an accent border, like the menu's selected chips
            Theme.frame(g, x, y, w, 16, Theme.mix(0xFF0F1620, Theme.accent(), hov ? 0.45f : 0.32f), Theme.alpha(Theme.accent(), 0xA0));
        } else {
            Theme.card(g, x, y, w, 16, hov ? Theme.ROW_HOVER : Theme.CONTROL, hov);
        }
        g.text(font, text, x + w / 2 - Theme.width(font, text) / 2, y + 4, on || hov ? 0xFFFFFFFF : Theme.LABEL, true);
    }

    // ------------------------------------------------------------------ input

    private void togglePlay() {
        if (!r.playing && r.playhead >= r.end()) r.seekTo(r.inMs);
        r.playing = !r.playing;
    }

    private void seekMouse(double mx) {
        r.seekTo((mx - tlX) / tlW * r.dur);
    }

    private void say(String text) {
        notice = text;
        noticeAt = System.currentTimeMillis();
    }

    private void takeOver() {
        r.takeOverPath();
        say("Free camera from the path's spot. Move it, then C updates or adds a keyframe; 6 plays the path again.");
    }

    private void addKey() {
        boolean had = r.path.indexNear(r.playhead, CameraPath.SAME_MS) >= 0;
        selKey = r.addKeyframe();
        int n = r.path.size();
        if (had) say("Updated keyframe " + (selKey + 1) + " at " + Theme.clock((long) r.playhead) + ".");
        else if (n == 1) say("Keyframe 1 at " + Theme.clock((long) r.playhead) + ". Move the playhead, fly to the next spot and press C again.");
        else say("Keyframe " + (selKey + 1) + " of " + n + " at " + Theme.clock((long) r.playhead) + ". Press 6 to watch the camera path.");
    }

    private void deleteKey(int i) {
        if (i < 0) i = r.path.indexNear(r.playhead, 250);
        if (i < 0) i = selKey;
        if (i < 0 || i >= r.path.size()) { say("No keyframe here to delete. [ and ] jump to one."); return; }
        r.path.remove(i);
        selKey = -1;
        say("Deleted keyframe " + (i + 1) + ". " + r.path.size() + " left.");
        if (r.path.size() == 0 && r.mode == Replay3D.Mode.PATH) r.setMode(Replay3D.Mode.FREE);
    }

    private void clearKeys() {
        if (r.path.size() == 0) return;
        if (System.currentTimeMillis() - clearArmedAt > 2000) {
            clearArmedAt = System.currentTimeMillis();
            say("Press Shift+X again to delete all " + r.path.size() + " keyframes.");
            return;
        }
        clearArmedAt = 0;
        r.path.clear();
        selKey = -1;
        if (r.mode == Replay3D.Mode.PATH) r.setMode(Replay3D.Mode.FREE);
        say("Deleted every keyframe.");
    }

    private void cycleEase() {
        int i = selKey >= 0 ? selKey : r.path.indexNear(r.playhead, 250);
        if (i < 0) { say("Select a keyframe first (click it on the timeline, or [ and ])."); return; }
        selKey = i;
        r.path.cycleEase(i);
        CameraPath.Ease e = r.path.keys().get(i).ease;
        String what = switch (e) {
            case SMOOTH -> "glides on a curve through the keyframes";
            case LINEAR -> "moves in a straight line at a steady speed";
            case EASE -> "moves in a straight line, slowing into each end";
            case HOLD -> "stays still, then cuts to the next keyframe";
        };
        say("From keyframe " + (i + 1) + " the camera " + what + ".");
    }

    private void jumpKey(boolean back) {
        int i = r.path.neighbour(r.playhead, back);
        if (i < 0) { say(r.path.size() == 0 ? "No keyframes yet: press C to add one." : back ? "No keyframe before this." : "No keyframe after this."); return; }
        selKey = i;
        r.playing = false;
        r.seekTo(r.path.keys().get(i).t);
    }

    private void setMode(Replay3D.Mode m) {
        if (m == Replay3D.Mode.PATH && !r.path.usable()) {
            say("No camera path yet: fly the free camera (1), pause, and press C at each shot you want.");
            return;
        }
        r.setMode(m);
    }

    private void setIn() {
        r.inMs = r.playhead;
        if (r.outMs <= r.inMs + 100) r.outMs = r.dur;
        say("Start set to " + Theme.clock((long) r.inMs) + ". Playback and videos start here (U clears).");
    }

    private void setOut() {
        r.outMs = r.playhead;
        if (r.outMs <= r.inMs + 100) r.inMs = 0;
        r.playing = false;
        say("End set to " + Theme.clock((long) r.outMs) + ". Playback and videos stop here (U clears).");
    }

    private boolean shift() { return held.contains(340) || held.contains(344); }

    private boolean alt() { return held.contains(342) || held.contains(346); }

    @Override
    protected boolean onClick(double evX, double evY, int evB, boolean doubled) {
        double mx = evX / k, my = evY / k;
        if (evB == 0 && (recorder != null || !hideUi) && Theme.inside(mx, my, recX(), 8, 96, 16)) {
            toggleRecording();
            return true;
        }
        if (!hideUi) {
            int hk = keyAt(mx, my);
            if (hk >= 0 && evB == 1) { deleteKey(hk); return true; }
            if (hk >= 0 && evB == 0) {
                selKey = hk;
                dragKey = hk;
                keyMoved = false;
                r.playing = false;
                r.seekTo(r.path.keys().get(hk).t);
                return true;
            }
        }
        if (evB == 0 && !hideUi) {
            if (Theme.inside(mx, my, vw - 24, 8, 16, 16)) { onClose(); return true; }
            if (Theme.inside(mx, my, tlX, tlY - 5, tlW, 16)) { scrubbing = true; seekMouse(mx); return true; }
            if (Theme.inside(mx, my, barX + 10, row1, 44, 16)) { togglePlay(); return true; }
            int x = barX + 60;
            for (int i = 0; i < SPEED_LABELS.length; i++) {
                if (Theme.inside(mx, my, x, row1, 32, 16)) { r.speedIdx = i; return true; }
                x += 34;
            }
            x += 6;
            if (Theme.inside(mx, my, x, row1, 36, 16)) { if (r.inMs > 0 && Math.abs(r.inMs - r.playhead) < 50) { r.inMs = 0; say("Start marker cleared."); } else setIn(); return true; }
            x += 38;
            if (Theme.inside(mx, my, x, row1, 36, 16)) { if (r.outMs < r.dur && Math.abs(r.outMs - r.playhead) < 50) { r.outMs = r.dur; say("End marker cleared."); } else setOut(); return true; }
            int right = keyButtonsX();
            x = barX + 10;
            for (Replay3D.Mode m : Replay3D.Mode.values()) {
                int w = Theme.width(font, m.label) + 8;
                if (x + w > right - 6) break;
                if (Theme.inside(mx, my, x, row2, w, 16)) { setMode(m); return true; }
                x += w + 2;
            }
            int kx = right;
            if (Theme.inside(mx, my, kx, row2, 50, 16)) { addKey(); return true; }
            kx += 52;
            if (selKey >= 0) {
                if (Theme.inside(mx, my, kx, row2, 62, 16)) { cycleEase(); return true; }
                kx += 64;
                if (Theme.inside(mx, my, kx, row2, 16, 16)) { deleteKey(selKey); return true; }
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
        if (dragKey >= 0) {
            double t = Math.max(0, Math.min(r.dur, (evX / k - tlX) / tlW * r.dur));
            dragKey = r.path.retime(dragKey, t);
            selKey = dragKey;
            keyMoved = true;
            r.seekTo(t);
            return true;
        }
        if (scrubbing) { seekMouse(evX / k); return true; }
        if (looking) {
            if (r.mode == Replay3D.Mode.PATH && (Math.abs(evX - lastMx) > 2 || Math.abs(evY - lastMy) > 2)) takeOver();
            if (r.mode == Replay3D.Mode.FREE) r.look((evX - lastMx) * 0.35, (evY - lastMy) * 0.35);
            lastMx = evX;
            lastMy = evY;
            return true;
        }
        return false;
    }

    @Override
    protected boolean onRelease(double evX, double evY, int evB) {
        if (dragKey >= 0 && keyMoved) {
            r.path.commit();
            say("Keyframe " + (dragKey + 1) + " moved to " + Theme.clock((long) r.path.keys().get(dragKey).t) + ".");
        }
        dragKey = -1;
        scrubbing = false;
        looking = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        int step = scrollY > 0 ? 1 : scrollY < 0 ? -1 : 0;
        if (alt() && r.mode != Replay3D.Mode.YOU && r.mode != Replay3D.Mode.THEM && r.mode != Replay3D.Mode.PATH) r.zoom(step);
        else if (r.mode == Replay3D.Mode.ORBIT) Prefs.Replay.ORBIT.set(Prefs.Replay.ORBIT.i() - step);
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
            case 44 -> r.step(-1);                                         // , one tick back
            case 46 -> r.step(1);                                          // . one tick forward
            case 82 -> { r.seekTo(r.inMs); r.playing = true; }             // R
            case 72 -> hideUi = !hideUi;                                   // H
            case 86 -> toggleRecording();                                  // V: record video
            case 70 -> r.flipBroadcastSide();                              // F
            case 66 -> Prefs.Replay.HITBOXES.toggle();                     // B: hitboxes
            case 78 -> Prefs.Replay.REACH_LINES.toggle();                  // N: reach lines
            case 67 -> addKey();                                           // C: camera keyframe
            case 88 -> { if (shift()) clearKeys(); else deleteKey(-1); }   // X: delete keyframe
            case 261 -> deleteKey(-1);                                     // Delete
            case 91 -> jumpKey(true);                                      // [
            case 93 -> jumpKey(false);                                     // ]
            case 71 -> cycleEase();                                        // G: keyframe motion
            case 73 -> setIn();                                            // I: trim start
            case 79 -> setOut();                                           // O: trim end
            case 85 -> { r.inMs = 0; r.outMs = r.dur; say("Trim cleared: the whole fight plays."); } // U
            case 90 -> r.zoomFov = 0;                                      // Z: reset zoom
            case 84 -> metrics = !metrics;                                 // T: fight metrics (or the coach's card)
            case 74 -> { if (r.coach == null) return false; jumpMoment(false); }   // J: previous coach moment
            case 76 -> { if (r.coach == null) return false; jumpMoment(true); }    // L: next coach moment
            case 77 -> {                                                   // M: coach pauses on key moments
                if (r.coach == null) return false;
                Prefs.Coach.REPLAY_PAUSE.toggle();
                say("Pause on key moments: " + (Prefs.Coach.REPLAY_PAUSE.on() ? "on" : "off"));
            }
            case 49, 50, 51, 52, 53, 54 -> setMode(Replay3D.Mode.values()[key - 49]); // 1-6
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
