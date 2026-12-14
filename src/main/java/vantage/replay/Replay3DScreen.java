package vantage.replay;

import vantage.data.FightRecord;
import vantage.ui.Theme;
import vantage.config.Prefs;
import vantage.combat.HitQuality;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;

/**
 * The replay viewer: the fight plays in 3D in the middle of the screen, in the world, with a dashboard
 * around it. Along the top the session and four tabs (3D Replay, Combat Metrics, Movement Tracks, Coach
 * Insights); on the left the rounds against this player and a read of the opponent; on the right your
 * combat metrics and the coach's insights; under the fight the timeline with its event markers, activity
 * waveform and momentum strip, and a strip of what just happened. Every number comes from the recording.
 *
 * P or K: play/pause - Left/Right: seek 2 s - , and .: step one tick - 1 to 6: camera - T or Tab: next tab
 * WASD, Space, Shift: fly (free camera) - Ctrl: fly faster - drag: look around - scroll: fly speed / orbit
 * distance - Alt+scroll: zoom (Z resets) - F: flip broadcast side - H: hide everything - V: record MP4
 * R: restart - B: hitboxes - N: reach lines - Y: trails and distance - J / L: previous / next coach moment
 * M: pause on key moments (Coach Insights tab) - Esc: exit
 *
 * Camera path (keyframes): C adds a keyframe where the camera is - X or Delete removes the one at the
 * playhead (Shift+X twice clears all) - [ and ]: previous/next keyframe - G: how the camera moves to the
 * next keyframe - drag a keyframe on the timeline to retime it, right-click to delete it.
 * Trim: I sets the start, O the end, U clears both. Playback and MP4 recording keep to the trimmed part.
 */
public class Replay3DScreen extends VScreen {
    /** Ghost hits (hits the server never registered) are violet everywhere in the replay. */
    static final int GHOST = 0xFFB197FC;
    private static final String[] TABS = {"3D Replay", "Combat Metrics", "Movement Tracks", "Coach Insights"};
    static final int T_REPLAY = 0, T_METRICS = 1, T_MOVES = 2, T_COACH = 3;
    /** The speeds the chips under the play buttons offer (indexes into Replay3D.SPEEDS). */
    private static final int[] CHIP_SPEEDS = {1, 2, 3};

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
    private boolean help;
    /** Trails and the distance line ("View: Tactical overlays"). */
    private static boolean tactical = true;
    private int tab;
    private boolean scrubbing, scrubWave;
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
    private static final int TOP = 26, M = 6;
    private boolean showL, showR;
    private int colW, cx0, cx1, ctrlY;
    private int tpX, tpY, tpW, tpH;
    private int tlX, tlY, tlW, laneY, row2, wvX, wvW;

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

    private final FightMetrics stats;
    private final ReplayData data;
    /** Reach of each of your hits, 2.0 to 3.6 in 0.1 steps (16 bins). */
    private final int[] reachBins = new int[16];
    private int reachN;
    /** Clickable areas drawn this frame (rounds, coach moments, top bar), checked on click. */
    private final java.util.List<Hot> hots = new java.util.ArrayList<>();

    private record Hot(int x, int y, int w, int h, Runnable action) {}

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
        // the coach is part of every replay now; opened from the coach it starts on Coach Insights
        tab = r.coach != null ? T_COACH : T_REPLAY;
        if (r.coach == null) r.coach = CoachReplay.build(r.rec);
        stats = new FightMetrics(r.rec);
        data = new ReplayData(r.rec);
        FightRecord f = r.rec;
        if (f.er != null && f.ek != null) {
            for (int i = 0; i < f.er.length && i < f.ek.length; i++) {
                if (f.ek[i] != 0 || f.er[i] <= 0) continue;
                reachBins[Math.max(0, Math.min(15, (int) Math.floor((f.er[i] - 2.0) / 0.1)))]++;
                reachN++;
            }
        }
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
        showR = vw >= 470;
        showL = vw >= 640;
        colW = Math.max(132, Math.min(178, Math.round(vw * 0.18f)));
        cx0 = showL ? M + colW + M : M;
        cx1 = showR ? vw - M - colW - M : vw - M;
        ctrlY = TOP + M + 5;
        tpH = 54;
        tpX = cx0 + 4;
        tpW = cx1 - cx0 - 8;
        tpY = vh - M - 16 - 4 - tpH;
        int timeW = Theme.width(font, "00:00 / 00:00");
        tlX = tpX + 74;
        tlW = Math.max(40, tpX + tpW - 10 - timeW - 8 - tlX);
        tlY = tpY + 10;
        laneY = tlY + 11;
        row2 = tpY + 25;
        wvX = tlX;
        wvW = tpX + tpW - 10 - wvX;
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

    /** Centre of the 3D view, between the side columns. */
    private int midX() { return (cx0 + cx1) / 2; }

    private void drawScaled(Gfx g, int mx, int my, float delta) {
        long now = System.nanoTime();
        double dt = Math.min(100, (now - lastNanos) / 1_000_000.0);
        lastNanos = now;
        r.frame(Minecraft.getInstance(), dt, input());
        hots.clear();

        ReplayOverlay.draw(g, font, r, vw, vh, delta, tactical, tab == T_MOVES);
        // the coach pauses on key moments only on its own tab, so the plain replay plays straight through
        if (r.coach != null) r.coach.update(r, tab == T_COACH && Prefs.Coach.REPLAY_PAUSE.on());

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

        if (hideUi) {
            if (recorder != null) drawRecButton(g, mx, my, vw - 8 - 70, 6);
            String h = "H shows the dashboard";
            g.text(font, h, vw - 8 - Theme.width(font, h), vh - 14, 0x80FFFFFF, true);
            drawWinner(g);
            return;
        }

        if (selKey >= r.path.size()) selKey = -1;
        ReplayOverlay.drawPath(g, font, r, vw, vh, selKey);
        drawTopBar(g, mx, my);
        if (showL) drawLeft(g, mx, my);
        if (showR) drawRight(g, mx, my);
        drawControls(g, mx, my);
        drawHitPill(g);
        drawTakenPill(g);
        drawTimeline(g, mx, my);
        drawEvents(g);
        drawWinner(g);
        if (notice != null && System.currentTimeMillis() - noticeAt < 8000) {
            int nw = Math.min(cx1 - cx0 - 8, Theme.width(font, notice) + 12);
            int ny = ctrlY + 38;
            Theme.box(g, midX() - nw / 2, ny, nw, 14, Theme.floating(0xE0101318));
            g.text(font, Theme.fit(font, notice, nw - 12), midX() - nw / 2 + 6, ny + 3, Theme.WARN, true);
        }
        if (help) drawHelp(g);
    }

    // ------------------------------------------------------------------ dashboard pieces

    /** A side panel: solid dark navy with a faint border and its title in capitals. */
    private void panel(Gfx g, int x, int y, int w, int h, String title) {
        Theme.glass(g, x, y, w, h, 0);
        Theme.frame(g, x, y, w, h, 0xEB0B1119, 0x2E9FB8D0);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x14FFFFFF);
        if (title != null) g.text(font, Theme.fit(font, title, w - 14), x + 8, y + 8, Theme.TEXT, true);
    }

    /** A card inside a panel. */
    private static void sub(Gfx g, int x, int y, int w, int h) {
        Theme.frame(g, x, y, w, h, 0x7A141C28, 0x229FB8D0);
    }

    private void small(Gfx g, String s, int x, int y, int color) { Theme.small(g, font, s, x, y, color); }

    private int smallW(Gfx g, String s) { return Math.round(Theme.width(font, s) * Theme.smallScale(g)); }

    private void smallRight(Gfx g, String s, int right, int y, int color) { small(g, s, right - smallW(g, s), y, color); }

    private void drawTopBar(Gfx g, int mx, int my) {
        g.fill(0, 0, vw, TOP, 0xF00A0F16);
        g.fill(0, TOP - 1, vw, TOP, 0x2E9FB8D0);
        Theme.gradientBox(g, 0, TOP - 1, Math.min(vw, 220), 1, Theme.alpha(ReplayData.YOU, 0xA0), Theme.alpha(ReplayData.YOU, 0));
        // logo and name
        vantage.ui.Logo.draw(g, 8, 4, 18, 1f);
        int x = 8 + vantage.ui.Logo.widthFor(18) + 6;
        g.text(font, "VANTAGE CLIENT", x, 5, Theme.TEXT, true);
        String ver = vantage.Vantage.VERSION;
        int nameW = Theme.width(font, "VANTAGE CLIENT");
        small(g, "v" + ver.replaceAll("\\+.*", ""), x + nameW + 4, 6, Theme.DIM);
        small(g, "REPLAY & SESSION ANALYSIS", x, 15, Theme.LABEL);
        int left = x + Math.max(nameW + 4 + smallW(g, "v" + ver.replaceAll("\\+.*", "")), smallW(g, "REPLAY & SESSION ANALYSIS")) + 10;

        // the right: record, help, hide, close
        int bx = vw - 8 - 16;
        if (icon(g, mx, my, bx, 5, "×", true)) hots.add(new Hot(bx, 5, 16, 16, this::onClose));
        bx -= 18;
        icon(g, mx, my, bx, 5, "–", false);
        hots.add(new Hot(bx, 5, 16, 16, () -> hideUi = true));
        bx -= 18;
        icon(g, mx, my, bx, 5, "?", help);
        hots.add(new Hot(bx, 5, 16, 16, () -> help = !help));
        bx -= 6 + 70;
        drawRecButton(g, mx, my, bx, 5);
        int right = bx - 8;

        // tabs, in a pill group
        int[] tw = new int[TABS.length];
        int all = 4;
        for (int i = 0; i < TABS.length; i++) { tw[i] = Theme.width(font, TABS[i]) + 12; all += tw[i] + 2; }
        boolean shortTabs = right - left < all + 60;
        if (shortTabs) {
            all = 4;
            for (int i = 0; i < TABS.length; i++) { tw[i] = Theme.width(font, shortTab(i)) + 10; all += tw[i] + 2; }
        }
        int tx = right - all;
        Theme.frame(g, tx, 4, all, 18, 0xC0101722, 0x2E9FB8D0);
        int cx = tx + 3;
        for (int i = 0; i < TABS.length; i++) {
            boolean on = i == tab, hov = Theme.inside(mx, my, cx, 6, tw[i], 14);
            if (on) Theme.frame(g, cx, 6, tw[i], 14, Theme.mix(0xFF101722, Theme.accent(), 0.35f), Theme.alpha(Theme.accent(), 0x90));
            else if (hov) Theme.box(g, cx, 6, tw[i], 14, 0x18FFFFFF);
            String label = shortTabs ? shortTab(i) : TABS[i];
            g.text(font, label, cx + tw[i] / 2 - Theme.width(font, label) / 2, 9, on ? 0xFFFFFFFF : hov ? Theme.TEXT : Theme.LABEL, true);
            int ti = i;
            hots.add(new Hot(cx, 6, tw[i], 14, () -> setTab(ti)));
            cx += tw[i] + 2;
        }

        // the session, between the name and the tabs
        int sw = tx - 10 - left;
        if (sw > 90) {
            FightRecord f = r.rec;
            String kit = kitName(f);
            String you = r.actor(false).getName().getString();
            String s = "Session: " + (kit == null ? "Duel" : kit) + "  ·  " + you + " vs " + f.opponent + "  ·  Duration: " + Theme.clock(f.durationMs)
                    + "  ·  " + where(f) + "  ·  " + Theme.ago(f.start);
            String fit = Theme.fit(font, s, sw - 14);
            int w = Math.min(sw, Theme.width(font, fit) + 14);
            Theme.frame(g, left, 5, w, 16, 0xC0101722, 0x2E9FB8D0);
            g.text(font, fit, left + 7, 9, Theme.LABEL, true);
        }
    }

    private static String shortTab(int i) { return switch (i) { case 0 -> "3D"; case 1 -> "Metrics"; case 2 -> "Movement"; default -> "Coach"; }; }

    private static String kitName(FightRecord f) {
        if (f.mode == null) return null;
        try { return vantage.coach.CoachMode.valueOf(f.mode).label; } catch (IllegalArgumentException e) { return null; }
    }

    /** Where the fight was: the dimension, without its namespace. */
    private static String where(FightRecord f) {
        String d = f.dimension == null ? "" : f.dimension.replaceFirst("^minecraft:", "").replace('_', ' ');
        if (d.isEmpty() || d.equals("unknown")) return "Map: -";
        return "Map: " + Character.toUpperCase(d.charAt(0)) + d.substring(1);
    }

    /** A square icon button; returns whether it's hovered. */
    private boolean icon(Gfx g, int mx, int my, int x, int y, String glyph, boolean on) {
        boolean hov = Theme.inside(mx, my, x, y, 16, 16);
        int fill = glyph.equals("×") && hov ? Theme.BAD : on ? Theme.mix(0xFF101722, Theme.accent(), 0.35f) : hov ? 0x30FFFFFF : 0xC0101722;
        Theme.frame(g, x, y, 16, 16, fill, 0x2E9FB8D0);
        g.text(font, glyph, x + 8 - Theme.width(font, glyph) / 2, y + 4, Theme.TEXT, true);
        return hov;
    }

    private void drawRecButton(Gfx g, int mx, int my, int x, int y) {
        int w = 70;
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        if (recorder != null) {
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            Theme.frame(g, x, y, w, 16, hov ? Theme.lighten(Theme.BAD) : Theme.BAD, 0x40FFFFFF);
            String t = (blink ? "● " : "  ") + "Stop " + Theme.clock(recorder.elapsedMs());
            g.text(font, t, x + w / 2 - Theme.width(font, t) / 2, y + 4, Theme.TEXT, true);
        } else {
            Theme.frame(g, x, y, w, 16, hov ? 0x30FFFFFF : 0xC0101722, 0x2E9FB8D0);
            g.text(font, "●", x + 7, y + 4, Theme.BAD, true);
            g.text(font, "Record", x + 7 + Theme.width(font, "● "), y + 4, Theme.TEXT, true);
        }
        hots.add(new Hot(x, y, w, 16, this::toggleRecording));
    }

    private void setTab(int t) {
        tab = t;
        if (t != T_COACH && r.coach != null) r.coach.pausedOn = -1;
    }

    // ------------------------------------------------------------------ left column

    private void drawLeft(Gfx g, int mx, int my) {
        int x = M, y = TOP + M, w = colW, h = vh - M - y;
        switch (tab) {
            case T_METRICS -> {
                panel(g, x, y, w, h, null);
                stats.draw(g, font, x, y, w, h);
            }
            case T_MOVES -> drawMovement(g, x, y, w, h);
            case T_COACH -> drawMoments(g, mx, my, x, y, w, h);
            default -> {
                int oh = opponentHeight(g, w);
                drawRounds(g, mx, my, x, y, w, h - oh - M);
                drawOpponent(g, x, y + h - oh, w, oh);
            }
        }
    }

    private void drawRounds(Gfx g, int mx, int my, int x, int y, int w, int h) {
        panel(g, x, y, w, h, "ROUND SUMMARIES");
        List<ReplayData.Round> rounds = data.rounds;
        int cw = w - 12, th = Math.round(cw * 0.46f), compact = 30;
        int room = h - 24 - 4;
        int cur = 0;
        for (int i = 0; i < rounds.size(); i++) if (rounds.get(i).f() == r.rec) cur = i;
        // thumbnails for every round when they all fit, else only for this one
        boolean allThumbs = rounds.size() * (compact + th + 4) <= room;
        int each = compact + 4, fits = Math.max(1, (room - th) / each);
        int from = Math.max(0, Math.min(cur - fits / 2, rounds.size() - fits)), to = Math.min(rounds.size(), from + fits);
        if (allThumbs) { from = 0; to = rounds.size(); }
        int cy = y + 22;
        if (from > 0) { smallRight(g, from + " earlier", x + w - 8, y + 9, Theme.DIM); }
        for (int i = from; i < to; i++) {
            ReplayData.Round rd = rounds.get(i);
            FightRecord f = rd.f();
            boolean me = f == r.rec, thumb = allThumbs || me;
            int ch = compact + (thumb ? th + 4 : 0);
            if (cy + ch > y + h - 4) break;
            boolean hov = Theme.inside(mx, my, x + 6, cy, cw, ch) && !me;
            int res = f.result == FightRecord.WIN ? Theme.GOOD : f.result == FightRecord.LOSS ? Theme.BAD : Theme.LABEL;
            int fill = me ? Theme.mix(0xFF0E1620, ReplayData.YOU, 0.10f) : f.result == FightRecord.LOSS ? 0x50401018 : hov ? 0x60202A38 : 0x7A141C28;
            int border = me ? Theme.alpha(ReplayData.YOU, 0xC0) : f.result == FightRecord.LOSS ? 0x60FF5A5F : 0x2E9FB8D0;
            Theme.frame(g, x + 6, cy, cw, ch, fill, border);
            if (me) Theme.frame(g, x + 5, cy - 1, cw + 2, ch + 2, 0, Theme.alpha(ReplayData.YOU, 0x40));
            String word = f.result == FightRecord.WIN ? "VICTORY" : f.result == FightRecord.LOSS ? "DEFEAT" : "ENDED";
            String head = "Round " + rd.number() + " • ";
            g.text(font, head, x + 12, cy + 6, Theme.TEXT, true);
            g.text(font, word, x + 12 + Theme.width(font, head), cy + 6, res, true);
            float left = ReplayData.hpLeft(f);
            String hp = left >= 0 ? (f.result == FightRecord.LOSS ? "0.0 HP" : "+" + Theme.fixed(left, 1) + " HP left")
                    : f.minHp >= 0 ? "low " + Theme.fixed(f.minHp, 1) + " HP" : f.taken + " taken";
            small(g, Theme.fit(font, f.hitsDealt + " hits · " + hp + " · " + Theme.clock(f.durationMs), Math.round((cw - 12) / Theme.smallScale(g))), x + 12, cy + 18, Theme.LABEL);
            if (thumb) {
                float[][] p = f == r.rec ? data.path : ReplayData.paths(f, 60);
                drawMap(g, x + 12, cy + compact, cw - 12, th - 2, p, f == r.rec ? r.playhead / Math.max(1, r.dur) : 1, false);
            }
            if (!me) {
                hots.add(new Hot(x + 6, cy, cw, ch, () -> {
                    if (!f.has3d()) { say("That round has no 3D recording."); return; }
                    String why = Replay3D.open(f, back);
                    if (why != null) say(why);
                }));
            }
            cy += ch + 4;
        }
        if (to < rounds.size()) smallRight(g, (rounds.size() - to) + " later", x + w - 8, y + h - 10, Theme.DIM);
    }

    private int opponentHeight(Gfx g, int w) {
        int lines = 1, lx = 0;
        for (String t : data.oppTags) {
            int tw = smallW(g, t) + 10;
            if (lx + tw > w - 16 && lx > 0) { lines++; lx = 0; }
            lx += tw + 3;
        }
        return 46 + (data.oppTags.isEmpty() ? 0 : lines * 14);
    }

    private void drawOpponent(Gfx g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, "OPPONENT ANALYSIS");
        FightRecord f = r.rec;
        // a badge with their initial, in their colour
        Theme.box(g, x + 8, y + 22, 16, 16, Theme.mix(0xFF1A1030, ReplayData.THEM, 0.55f));
        String init = f.opponent.isEmpty() ? "?" : f.opponent.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        g.text(font, init, x + 16 - Theme.width(font, init) / 2, y + 26, 0xFFFFFFFF, true);
        int wins = 0, losses = 0;
        for (ReplayData.Round rd : data.rounds) {
            if (rd.f().result == FightRecord.WIN) wins++;
            if (rd.f().result == FightRecord.LOSS) losses++;
        }
        String rec = wins + "W " + losses + "L";
        g.text(font, Theme.fit(font, f.opponent, w - 40 - Theme.width(font, rec)), x + 30, y + 26, Theme.TEXT, true);
        g.text(font, rec, x + w - 8 - Theme.width(font, rec), y + 26, wins > losses ? Theme.GOOD : wins < losses ? Theme.BAD : Theme.LABEL, true);
        int lx = x + 8, ly = y + 44;
        for (int i = 0; i < data.oppTags.size(); i++) {
            String t = data.oppTags.get(i);
            int tw = smallW(g, t) + 10;
            if (lx + tw > x + w - 8 && lx > x + 8) { lx = x + 8; ly += 14; }
            Theme.frame(g, lx, ly, tw, 12, 0x7A1A2230, 0x309FB8D0);
            small(g, t, lx + 5, ly + 3, data.oppTagColors.get(i));
            lx += tw + 3;
        }
    }

    /** Movement Tracks: both paths from above, where they are now, and the distance between them over time. */
    private void drawMovement(Gfx g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, "MOVEMENT TRACKS");
        int mh = Math.min(w - 12, h - 130);
        drawMap(g, x + 6, y + 22, w - 12, Math.max(60, mh), data.path, r.playhead / Math.max(1, r.dur), true);
        int ly = y + 22 + Math.max(60, mh) + 6;
        Theme.dot(g, x + 10, ly + 4, 2, ReplayData.YOU);
        small(g, r.actor(false).getName().getString(), x + 16, ly + 2, Theme.LABEL);
        Theme.dot(g, x + w / 2 + 4, ly + 4, 2, ReplayData.THEM);
        small(g, Theme.fit(font, r.rec.opponent, Math.round((w / 2 - 16) / Theme.smallScale(g))), x + w / 2 + 10, ly + 2, Theme.LABEL);
        // distance over the fight
        int gy = ly + 14, gh = 40;
        if (gy + gh + 30 > y + h) return;
        sub(g, x + 6, gy, w - 12, gh + 16);
        small(g, "Distance", x + 12, gy + 4, Theme.LABEL);
        FightRecord f = r.rec;
        int n = f.t == null ? 0 : f.t.length, cols = w - 24;
        double[] d = new double[cols];
        double max = 4;
        for (int c = 0; c < cols && n > 1; c++) {
            int i = (int) ((long) c * (n - 1) / Math.max(1, cols - 1));
            d[c] = Math.min(10, Math.hypot(f.px[i] - f.ox[i], f.pz[i] - f.oz[i]));
            max = Math.max(max, d[c]);
        }
        int base = gy + gh + 12, ph = gh - 6;
        // the 3-block band, where hits land
        int b3 = base - (int) Math.round(3.0 / max * ph);
        g.fill(x + 12, b3, x + 12 + cols, b3 + 1, 0x403DDC84);
        int playCol = (int) Math.round(r.playhead / Math.max(1, r.dur) * (cols - 1));
        for (int c = 0; c < cols; c++) {
            int bh = Math.max(1, (int) Math.round(d[c] / max * ph));
            int col = c <= playCol ? Theme.mix(ReplayData.YOU, ReplayData.THEM, c / (float) cols) : 0x30FFFFFF;
            g.fill(x + 12 + c, base - bh, x + 13 + c, base - bh + 1, col);
            if (c <= playCol) g.fill(x + 12 + c, base - bh + 1, x + 13 + c, base, Theme.alpha(col, 0x30));
        }
        smallRight(g, Theme.fixed(n > 1 ? d[Math.max(0, Math.min(cols - 1, playCol))] : 0, 2) + "m now", x + w - 12, gy + 4, Theme.TEXT);
        int sy = gy + gh + 22;
        if (sy + 40 > y + h) return;
        line(g, x + 10, sy, x + w - 10, "Sprint hits", f.hitsDealt == 0 ? "-" : Theme.pct(f.sprints, f.hitsDealt));
        line(g, x + 10, sy + 12, x + w - 10, "W-taps on time", f.taps == 0 ? "-" : Theme.pct(f.tapsOnTime, f.taps));
        line(g, x + 10, sy + 24, x + w - 10, "Jump resets", f.resetsTried == 0 ? "-" : f.resetsOk + "/" + f.resetsTried);
        if (sy + 52 <= y + h) line(g, x + 10, sy + 36, x + w - 10, "Their resets", f.oppResetChances == 0 ? "-" : f.oppJumpResets + "/" + f.oppResetChances);
    }

    /** A label on the left and its value on the right of one line. */
    private void line(Gfx g, int x, int y, int right, String label, String value) {
        g.text(font, label, x, y, Theme.LABEL, true);
        g.text(font, value, right - Theme.width(font, value), y, Theme.TEXT, true);
    }

    /**
     * A top-down map of both fighters' paths (you cyan, them violet) up to a point in the fight, on a dark
     * grid, with a dot where each one is at that point.
     */
    private void drawMap(Gfx g, int x, int y, int w, int h, float[][] p, double upTo, boolean big) {
        Theme.frame(g, x, y, w, h, 0xFF0A0F16, 0x229FB8D0);
        for (int gx = x + 8; gx < x + w - 2; gx += 8) g.fill(gx, y + 1, gx + 1, y + h - 1, 0x0CFFFFFF);
        for (int gy = y + 8; gy < y + h - 2; gy += 8) g.fill(x + 1, gy, x + w - 1, gy + 1, 0x0CFFFFFF);
        if (p == null) {
            small(g, "No movement recorded", x + 6, y + h / 2 - 3, Theme.DIM);
            return;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int s = 0; s < 4; s += 2) {
            for (int i = 0; i < p[s].length; i++) {
                minX = Math.min(minX, p[s][i]); maxX = Math.max(maxX, p[s][i]);
                minZ = Math.min(minZ, p[s + 1][i]); maxZ = Math.max(maxZ, p[s + 1][i]);
            }
        }
        float span = Math.max(4, Math.max(maxX - minX, maxZ - minZ));
        float sc = Math.min((w - 10) / span, (h - 10) / span);
        float ox = x + w / 2f - (minX + maxX) / 2 * sc, oz = y + h / 2f - (minZ + maxZ) / 2 * sc;
        int n = p[0].length, upto = (int) Math.max(1, Math.min(n - 1, Math.round(upTo * (n - 1))));
        g.push();
        g.scale(0.5f, 0.5f);
        for (int s = 0; s < 4; s += 2) {
            int col = s == 0 ? ReplayData.YOU : ReplayData.THEM;
            for (int i = 1; i <= upto; i++) {
                double x0 = (ox + p[s][i - 1] * sc) * 2, y0 = (oz + p[s + 1][i - 1] * sc) * 2, x1 = (ox + p[s][i] * sc) * 2, y1 = (oz + p[s + 1][i] * sc) * 2;
                float a = 0.35f + 0.65f * i / upto;
                ReplayOverlay.line2(g, x0, y0 + 1, x1, y1 + 1, Theme.alpha(col, Math.round(60 * a)), vw * 2, vh * 2);
                ReplayOverlay.line2(g, x0, y0, x1, y1, Theme.alpha(col, Math.round(255 * a)), vw * 2, vh * 2);
            }
        }
        g.pop();
        for (int s = 0; s < 4; s += 2) {
            int col = s == 0 ? ReplayData.YOU : ReplayData.THEM;
            int px = Math.round(ox + p[s][upto] * sc), py = Math.round(oz + p[s + 1][upto] * sc);
            Theme.dot(g, px, py, big ? 3 : 2, Theme.alpha(col, 0x60));
            Theme.dot(g, px, py, big ? 2 : 1, col);
        }
    }

    /** Coach Insights tab, left: every coach moment in the fight; click one to jump there. */
    private void drawMoments(Gfx g, int mx, int my, int x, int y, int w, int h) {
        CoachReplay c = r.coach;
        panel(g, x, y, w, h, "COACH MOMENTS");
        if (c == null || c.moments.isEmpty()) {
            small(g, "Nothing stood out in this fight.", x + 8, y + 24, Theme.DIM);
            return;
        }
        int cur = c.current(r.playhead);
        int rowH = 22, room = (h - 26) / rowH;
        int first = Math.max(0, Math.min(Math.max(0, cur) - room / 2, c.moments.size() - room));
        int cy = y + 22;
        for (int i = first; i < c.moments.size() && cy + rowH <= y + h - 4; i++) {
            CoachReplay.Moment m = c.moments.get(i);
            boolean on = i == cur, hov = Theme.inside(mx, my, x + 4, cy, w - 8, rowH - 2), past = m.at() <= r.playhead;
            Theme.frame(g, x + 4, cy, w - 8, rowH - 2, on ? Theme.mix(0xFF101722, m.col(), 0.25f) : hov ? 0x40202A38 : 0x50141C28, on ? Theme.alpha(m.col(), 0xA0) : 0x209FB8D0);
            g.fill(x + 5, cy + 1, x + 7, cy + rowH - 3, m.col());
            small(g, Theme.clock(m.at()), x + 11, cy + 3, Theme.DIM);
            small(g, kindLabel(m), x + 11 + smallW(g, "00:00 "), cy + 3, m.col());
            small(g, Theme.fit(font, m.title(), Math.round((w - 24) / Theme.smallScale(g))), x + 11, cy + 11, past ? Theme.TEXT : Theme.LABEL);
            int at = m.at(), idx = i;
            hots.add(new Hot(x + 4, cy, w - 8, rowH - 2, () -> {
                r.playing = false;
                r.seekTo(at);
                c.pausedOn = idx;
            }));
            cy += rowH;
        }
    }

    // ------------------------------------------------------------------ right column

    private void drawRight(Gfx g, int mx, int my) {
        int x = vw - M - colW, y = TOP + M, w = colW, h = vh - M - y;
        if (tab == T_COACH) {
            drawCoach(g, x, y, w, h);
            return;
        }
        java.util.List<MCard> cards = metricCards();
        int need = 24;
        for (MCard c : cards) need += c.h() + 4;
        int ch = Math.max(coachHeight(g, w), h - need - M);
        drawMetrics(g, x, y, w, h - ch - M, cards);
        drawInsights(g, x, y + h - ch, w, ch);
    }

    private interface MCard { int h(); void draw(Gfx g, int x, int y, int w); }

    private void drawMetrics(Gfx g, int x, int y, int w, int h, java.util.List<MCard> cards) {
        panel(g, x, y, w, h, w >= 168 ? "COMBAT PERFORMANCE METRICS" : "COMBAT METRICS");
        int cy = y + 22;
        for (MCard c : cards) {
            if (cy + c.h() > y + h - 4) break;
            sub(g, x + 5, cy, w - 10, c.h());
            c.draw(g, x + 5, cy, w - 10);
            cy += c.h() + 4;
        }
    }

    private java.util.List<MCard> metricCards() {
        FightRecord f = r.rec;
        java.util.List<MCard> cards = new java.util.ArrayList<>();
        cards.add(new MCard() { // aim tracking, as a line over the fight
            public int h() { return 50; }
            public void draw(Gfx g, int x, int y, int w) {
                g.text(font, "Aim Tracking", x + 6, y + 5, Theme.TEXT, true);
                String v = data.aimAvg < 0 ? "-" : Math.round(data.aimAvg * 100) + "% avg";
                g.text(font, v, x + w - 6 - Theme.width(font, v), y + 5, ReplayData.YOU, true);
                drawLine(g, x + 6, y + 17, w - 12, 28, data.aim);
            }
        });
        if (data.cps.length > 0) cards.add(new MCard() { // clicks per second, second by second
            public int h() { return 50; }
            public void draw(Gfx g, int x, int y, int w) {
                g.text(font, "CPS Consistency", x + 6, y + 5, Theme.TEXT, true);
                String v = "avg " + Theme.fixed(data.cpsAvg, 1) + " · peak " + data.cpsPeak;
                smallRight(g, v, x + w - 6, y + 6, Theme.LABEL);
                drawBars(g, x + 6, y + 17, w - 12, 28, data.cps);
            }
        });
        int reg = f.regOk + f.regFail;
        cards.add(new MCard() { // hit registration (or accuracy on fights without it)
            public int h() { return 30; }
            public void draw(Gfx g, int x, int y, int w) {
                boolean has = reg > 0;
                g.text(font, has ? "Hit Quality & Reg" : "Accuracy", x + 6, y + 5, Theme.TEXT, true);
                float frac = has ? f.regOk / (float) reg : f.swings > 0 ? f.hitsDealt / (float) f.swings : 0;
                String v = has ? Theme.fixed(frac * 100, 1) + "% Hit Reg" : f.swings > 0 ? Math.round(frac * 100) + "%" : "-";
                g.text(font, v, x + w - 6 - Theme.width(font, v), y + 5, ReplayData.YOU, true);
                Theme.pill(g, x + 6, y + 19, w - 12, 5, 0x30FFFFFF);
                if (frac > 0) Theme.gradientPill(g, x + 6, y + 19, Math.max(5, Math.round((w - 12) * frac)), 5, ReplayData.YOU, Theme.mix(ReplayData.YOU, ReplayData.THEM, frac));
            }
        });
        if (reachN > 0) cards.add(new MCard() { // reach spread
            public int h() { return 54; }
            public void draw(Gfx g, int x, int y, int w) {
                g.text(font, "Reach Distribution", x + 6, y + 5, Theme.TEXT, true);
                smallRight(g, "avg " + Theme.fixed(f.reachAvg, 2) + "m", x + w - 6, y + 6, Theme.LABEL);
                int max = 1;
                for (int b : reachBins) max = Math.max(max, b);
                int bx0 = x + 8, bw = (w - 16) / 16, by = y + 42;
                for (int i = 0; i < 16; i++) {
                    int bh = reachBins[i] == 0 ? 1 : Math.max(2, Math.round(24f * reachBins[i] / max));
                    int bx = bx0 + i * bw;
                    int col = Theme.mix(ReplayData.YOU, ReplayData.THEM, i / 15f);
                    g.fill(bx, by - bh, bx + bw - 1, by, reachBins[i] == 0 ? 0x24FFFFFF : col);
                    if (reachBins[i] > 0) g.fill(bx, by - bh, bx + bw - 1, by - bh + 1, Theme.lighten(col));
                }
                g.fill(bx0, by, bx0 + 16 * bw - 1, by + 1, 0x30FFFFFF);
                small(g, "2.0m", bx0, by + 3, Theme.DIM);
                String mid = "2.8m";
                small(g, mid, bx0 + 8 * bw - smallW(g, mid) / 2, by + 3, Theme.DIM);
                smallRight(g, "3.6m+", bx0 + 16 * bw, by + 3, Theme.DIM);
            }
        });
        cards.add(new MCard() { // footwork: a dial for w-tap timing, then the numbers
            public int h() { return 44; }
            public void draw(Gfx g, int x, int y, int w) {
                g.text(font, "Movement & Footwork", x + 6, y + 5, Theme.TEXT, true);
                float wt = f.taps > 0 ? f.tapsOnTime / (float) f.taps : f.resetsTried > 0 ? f.resetsOk / (float) f.resetsTried : -1;
                gauge(g, x + 8, y + 19, 14, wt);
                int tx = x + 42;
                small(g, "W-Tap Timing: ", tx, y + 20, Theme.LABEL);
                small(g, f.taps == 0 ? "-" : Theme.pct(f.tapsOnTime, f.taps), tx + smallW(g, "W-Tap Timing: "), y + 20, ReplayData.YOU);
                small(g, "Jump Resets: ", tx, y + 30, Theme.LABEL);
                small(g, f.resetsTried == 0 ? "-" : Theme.pct(f.resetsOk, f.resetsTried), tx + smallW(g, "Jump Resets: "), y + 30, ReplayData.YOU);
            }
        });
        return cards;
    }

    /** A line chart of 0..1 values (-1 = no data), with a soft fill under it and a dot at the end. */
    private void drawLine(Gfx g, int x, int y, int w, int h, float[] v) {
        g.fill(x, y + h, x + w, y + h + 1, 0x20FFFFFF);
        if (v.length < 2) {
            small(g, "No aim data in this fight", x, y + h / 2 - 3, Theme.DIM);
            return;
        }
        int n = v.length;
        double[] xs = new double[n], ys = new double[n];
        for (int i = 0; i < n; i++) {
            xs[i] = x + (double) i * (w - 1) / (n - 1);
            ys[i] = v[i] < 0 ? -1 : y + h - v[i] * (h - 2);
        }
        int play = (int) Math.round(r.playhead / Math.max(1, r.dur) * (n - 1));
        // fill under the line
        for (int c = 0; c < w; c++) {
            double fi = (double) c / Math.max(1, w - 1) * (n - 1);
            int i = (int) Math.floor(fi), j = Math.min(n - 1, i + 1);
            if (v[i] < 0 || v[j] < 0) continue;
            double yy = ys[i] + (ys[j] - ys[i]) * (fi - i);
            int col = Theme.mix(ReplayData.YOU, ReplayData.THEM, c / (float) w);
            g.fillGradient(x + c, (int) Math.round(yy), x + c + 1, y + h, Theme.alpha(col, 0x50), Theme.alpha(col, 0x04));
        }
        g.push();
        g.scale(0.5f, 0.5f);
        for (int i = 1; i < n; i++) {
            if (ys[i - 1] < 0 || ys[i] < 0) continue;
            int col = Theme.mix(ReplayData.YOU, ReplayData.THEM, i / (float) n);
            if (i > play + 1) col = Theme.alpha(col, 0x70);
            ReplayOverlay.line2(g, xs[i - 1] * 2, ys[i - 1] * 2 - 1, xs[i] * 2, ys[i] * 2 - 1, Theme.alpha(col, 0x50), vw * 2, vh * 2);
            ReplayOverlay.line2(g, xs[i - 1] * 2, ys[i - 1] * 2, xs[i] * 2, ys[i] * 2, col, vw * 2, vh * 2);
            ReplayOverlay.line2(g, xs[i - 1] * 2, ys[i - 1] * 2 + 1, xs[i] * 2, ys[i] * 2 + 1, col, vw * 2, vh * 2);
        }
        g.pop();
        int p = Math.max(0, Math.min(n - 1, play));
        if (ys[p] >= 0) {
            Theme.dot(g, (int) Math.round(xs[p]), (int) Math.round(ys[p]), 3, Theme.alpha(ReplayData.THEM, 0x60));
            Theme.dot(g, (int) Math.round(xs[p]), (int) Math.round(ys[p]), 2, 0xFFFFFFFF);
        }
    }

    /** Bars per second (grouped when the fight is long), cyan to violet, the seconds already played lit. */
    private void drawBars(Gfx g, int x, int y, int w, int h, int[] v) {
        int groups = Math.min(v.length, Math.max(4, w / 5));
        float[] b = new float[groups];
        int[] cnt = new int[groups];
        for (int i = 0; i < v.length; i++) {
            int gi = (int) ((long) i * groups / v.length);
            b[gi] += v[i];
            cnt[gi]++;
        }
        float max = 1;
        for (int i = 0; i < groups; i++) { if (cnt[i] > 0) b[i] /= cnt[i]; max = Math.max(max, b[i]); }
        int bw = Math.max(2, w / groups);
        int played = (int) Math.floor(r.playhead / Math.max(1, r.dur) * groups);
        for (int i = 0; i < groups; i++) {
            int bh = Math.max(1, Math.round(h * b[i] / max));
            int bx = x + i * bw;
            int col = i % 2 == 0 ? ReplayData.YOU : Theme.mix(ReplayData.YOU, ReplayData.THEM, 0.75f);
            if (i > played) col = Theme.alpha(col, 0x55);
            g.fillGradient(bx, y + h - bh, bx + bw - 1, y + h, col, Theme.alpha(Theme.mix(col, ReplayData.THEM, 0.6f), 0xA0));
        }
        g.fill(x, y + h, x + groups * bw - 1, y + h + 1, 0x20FFFFFF);
    }

    /** A half-ring dial lit from the left by frac (cyan into violet), with a needle; grey when frac is below 0. */
    private static void gauge(Gfx g, int x, int y, int rad, float frac) {
        int cx = x + rad, cy = y + rad;
        g.push();
        g.scale(0.5f, 0.5f);
        for (int a = 0; a <= 180; a += 2) {
            double t = Math.toRadians(180 + a);
            boolean lit = frac >= 0 && a <= frac * 180;
            int col = lit ? Theme.mix(ReplayData.YOU, ReplayData.THEM, a / 180f) : 0x30FFFFFF;
            for (int rr = rad * 2 - 4; rr <= rad * 2; rr++) {
                int px = (int) Math.round(cx * 2 + Math.cos(t) * rr), py = (int) Math.round(cy * 2 + Math.sin(t) * rr);
                g.fill(px, py, px + 1, py + 1, col);
            }
        }
        if (frac >= 0) {
            double t = Math.toRadians(180 + frac * 180);
            for (int i = 0; i < rad * 2 - 6; i++) {
                int px = (int) Math.round(cx * 2 + Math.cos(t) * i), py = (int) Math.round(cy * 2 + Math.sin(t) * i);
                g.fill(px - 1, py - 1, px + 1, py + 1, 0xFFFFFFFF);
            }
        }
        g.pop();
        Theme.dot(g, cx, cy, 1, 0xFFFFFFFF);
    }

    /** What the coach has said up to the playhead (newest first), or what's coming. */
    private java.util.List<CoachReplay.Moment> insights() {
        java.util.List<CoachReplay.Moment> out = new java.util.ArrayList<>();
        CoachReplay c = r.coach;
        if (c == null) return out;
        for (int i = c.moments.size() - 1; i >= 0 && out.size() < 4; i--) if (c.moments.get(i).at() <= r.playhead) out.add(c.moments.get(i));
        if (out.isEmpty()) for (int i = 0; i < c.moments.size() && out.size() < 2; i++) out.add(c.moments.get(i));
        return out;
    }

    private int coachHeight(Gfx g, int w) {
        int h = 24;
        java.util.List<CoachReplay.Moment> ins = insights();
        if (ins.isEmpty()) return h + 26;
        for (int i = 0; i < Math.min(2, ins.size()); i++) h += Math.min(4, insightLines(g, ins.get(i), w).size()) * 9 + 6;
        return Math.min(h + 4, (vh - TOP - 2 * M) / 2);
    }

    private java.util.List<String> insightLines(Gfx g, CoachReplay.Moment m, int w) {
        float s = Theme.smallScale(g);
        return Theme.wrap(font, m.title() + ": " + m.advice().replace('\n', ' '), Math.round((w - 30) / s));
    }

    private void drawInsights(Gfx g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, "COACH INSIGHTS");
        java.util.List<CoachReplay.Moment> ins = insights();
        if (ins.isEmpty()) {
            small(g, "Nothing stood out in this fight.", x + 8, y + 24, Theme.DIM);
            return;
        }
        boolean ahead = ins.get(0).at() > r.playhead;
        int cy = y + 22;
        for (CoachReplay.Moment m : ins) {
            java.util.List<String> lines = insightLines(g, m, w);
            if (lines.size() > 4) lines = lines.subList(0, 4);
            if (cy + lines.size() * 9 > y + h - 3) break;
            badge(g, x + 8, cy, m);
            for (String l : lines) {
                small(g, l, x + 22, cy, ahead ? Theme.DIM : Theme.LABEL);
                cy += 9;
            }
            cy += 6;
        }
    }

    /** A round check for good plays, a warning triangle for mistakes, an "i" for the rest. */
    private void badge(Gfx g, int x, int y, CoachReplay.Moment m) {
        int col = m.kind() == CoachReplay.GOOD ? Theme.GOOD : m.kind() == CoachReplay.BAD ? Theme.WARN : m.col();
        if (m.kind() == CoachReplay.BAD) {
            for (int i = 0; i < 9; i++) g.fill(x + 5 - i / 2 - 1, y + i, x + 5 + i / 2 + 1, y + i + 1, col);
            g.fill(x + 4, y + 3, x + 6, y + 6, 0xFF101318);
            g.fill(x + 4, y + 7, x + 6, y + 8, 0xFF101318);
        } else {
            Theme.dot(g, x + 5, y + 4, 4, col);
            if (m.kind() == CoachReplay.GOOD) {
                g.fill(x + 2, y + 4, x + 3, y + 5, 0xFF101318);
                g.fill(x + 3, y + 5, x + 4, y + 6, 0xFF101318);
                g.fill(x + 4, y + 6, x + 5, y + 7, 0xFF101318);
                g.fill(x + 5, y + 5, x + 6, y + 6, 0xFF101318);
                g.fill(x + 6, y + 4, x + 7, y + 5, 0xFF101318);
                g.fill(x + 7, y + 3, x + 8, y + 4, 0xFF101318);
            } else {
                g.fill(x + 4, y + 1, x + 6, y + 2, 0xFF101318);
                g.fill(x + 4, y + 3, x + 6, y + 7, 0xFF101318);
            }
        }
    }

    /** Coach Insights tab, right: the moment the playhead is at, what happened and what to do. */
    private void drawCoach(Gfx g, int x, int y, int cw, int ph) {
        CoachReplay c = r.coach;
        panel(g, x, y, cw, ph, "COACH INSIGHTS");
        if (c == null) return;
        int i = c.current(r.playhead);
        String keys = "J / L moments · M pause " + (Prefs.Coach.REPLAY_PAUSE.on() ? "on" : "off");
        smallRight(g, keys, x + cw - 8, y + ph - 12, Theme.DIM);
        int cy = y + 22;
        if (i < 0) {
            int next = c.step(r.playhead, true);
            String t = c.moments.isEmpty() ? "Nothing stood out in this fight." : next < 0 ? "No more moments." : "Next moment in " + Math.max(1, Math.round((c.moments.get(next).at() - r.playhead) / 1000.0)) + "s";
            for (String l : Theme.wrap(font, t, cw - 16)) { g.text(font, l, x + 8, cy, Theme.LABEL, true); cy += 11; }
            return;
        }
        CoachReplay.Moment m = c.moments.get(i);
        java.util.List<String> lines = wrapParas(m.advice(), cw - 16);
        boolean paused = c.pausedOn == i && !r.playing;
        int titleLines = Theme.wrap(font, m.title(), cw - 18).size();
        int h = 22 + (titleLines + lines.size()) * 11 + (paused ? 13 : 0);
        sub(g, x + 4, cy, cw - 8, h);
        Theme.topEdge(g, x + 4, cy, cw - 8, h, 2, m.col());
        String kind = kindLabel(m);
        g.text(font, kind, x + 9, cy + 7, m.col(), true);
        g.text(font, Theme.clock(m.at()), x + cw - 9 - Theme.width(font, Theme.clock(m.at())), cy + 7, Theme.DIM, true);
        int ly = cy + 19;
        for (String l : Theme.wrap(font, m.title(), cw - 18)) { g.text(font, l, x + 9, ly, Theme.TEXT, true); ly += 11; }
        for (String line : lines) {
            g.text(font, line, x + 9, ly, Theme.LABEL, true);
            ly += 11;
        }
        if (paused) g.text(font, "Paused here: P carries on", x + 9, ly + 1, Theme.WARN, true);
        cy += h + 6;
        // what else happened at the same moment, so no feedback hides behind another card
        for (int j : c.alongside(i)) {
            CoachReplay.Moment o = c.moments.get(j);
            java.util.List<String> ol = wrapParas(o.advice(), cw - 16);
            if (ol.size() > 3) ol = ol.subList(0, 3);
            int oh = 20 + ol.size() * 11;
            if (cy + oh > y + ph - 16) break;
            sub(g, x + 4, cy, cw - 8, oh);
            Theme.topEdge(g, x + 4, cy, cw - 8, oh, 1, o.col());
            String ok = kindLabel(o);
            g.text(font, ok, x + 9, cy + 6, o.col(), true);
            g.text(font, Theme.fit(font, o.title(), cw - 18 - Theme.width(font, ok + "  ")), x + 9 + Theme.width(font, ok + "  "), cy + 6, Theme.TEXT, true);
            int oy = cy + 18;
            for (String line : ol) {
                g.text(font, line, x + 9, oy, Theme.LABEL, true);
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

    // ------------------------------------------------------------------ over the 3D view

    /** The 3D view's own controls along its top: camera, view, speed, trim and keyframe, and both fighters' health. */
    private void drawControls(Gfx g, int mx, int my) {
        int x = cx0 + 4, y = ctrlY;
        x += pill(g, mx, my, x, y, "Camera: ", r.mode.label, true, () -> cycleMode(1)) + 4;
        x += pill(g, mx, my, x, y, "View: ", tactical ? "Tactical overlays" : "Clean", true, () -> {
            tactical = !tactical;
            say(tactical ? "Trails and the distance line are on." : "Trails and the distance line are off.");
        }) + 4;
        x += pill(g, mx, my, x, y, "Speed: ", Theme.fixed(Replay3D.SPEEDS[r.speedIdx], Replay3D.SPEEDS[r.speedIdx] < 1 ? 2 : 1) + "x", false,
                () -> r.speedIdx = (r.speedIdx + 1) % Replay3D.SPEEDS.length) + 4;

        // health of both, on the right (or on the next line when there's no room)
        String you = r.actor(false).getName().getString(), opp = r.rec.opponent;
        float hy = ReplayData.hp(r.rec, false, r.playhead), ho = ReplayData.hp(r.rec, true, r.playhead);
        String a = you + ": " + (hy >= 0 ? Theme.fixed(hy, 1) + " HP" : r.hits + " hits");
        String b = opp + ": " + (ho >= 0 ? Theme.fixed(ho, 1) + " HP" : r.taken + " hits");
        int w = Theme.width(font, a) + Theme.width(font, b) + Theme.width(font, "  vs  ") + 30;
        int hx = cx1 - 4 - w, hy2 = y;
        boolean below = hx < x + 4;
        // trim and keyframe buttons when there's space between
        int tools = 3 * 30;
        if (!below && hx - x > tools + 8) {
            button(g, x, y, 28, "In", r.inMs > 0, mx, my);
            hots.add(new Hot(x, y, 28, 16, this::inButton));
            button(g, x + 30, y, 28, "Out", r.outMs < r.dur, mx, my);
            hots.add(new Hot(x + 30, y, 28, 16, this::outButton));
            boolean onKey = r.path.indexNear(r.playhead, CameraPath.SAME_MS) >= 0;
            button(g, x + 60, y, 34, onKey ? "Key*" : "+Key", false, mx, my);
            hots.add(new Hot(x + 60, y, 34, 16, this::addKey));
        }
        if (below) { hx = cx0 + 4; hy2 = y + 20; }
        if (hx + w <= cx1) {
            Theme.frame(g, hx, hy2, w, 16, 0xD80B1119, 0x2E9FB8D0);
            int tx = hx + 7;
            Theme.dot(g, tx + 2, hy2 + 8, 2, ReplayData.YOU);
            tx += 8;
            g.text(font, a, tx, hy2 + 4, Theme.mix(ReplayData.YOU, 0xFFFFFFFF, 0.4f), true);
            tx += Theme.width(font, a);
            g.text(font, "  vs  ", tx, hy2 + 4, Theme.DIM, true);
            tx += Theme.width(font, "  vs  ");
            Theme.dot(g, tx + 2, hy2 + 8, 2, ReplayData.THEM);
            tx += 8;
            g.text(font, b, tx, hy2 + 4, Theme.mix(ReplayData.THEM, 0xFFFFFFFF, 0.4f), true);
        }

        // live counters and the camera's keys, small, under the row
        int ly = (below ? hy2 : y) + 20;
        int[] gc = r.ghostCount();
        String live = "Hits " + r.hits + " · Combo " + r.combo + " · Taken " + r.taken + (gc[1] > 0 ? " · Ghost hits " + gc[0] + "/" + gc[1] : "");
        String zoom = r.zoomFov > 0 ? " · zoom " + Math.round(r.zoomFov) + "° (Z resets)" : "";
        String hint = switch (r.mode) {
            case FREE -> "WASD fly · drag to look · scroll: speed " + Prefs.Replay.FLY_SPEED.i() + " · Alt+scroll zoom" + zoom;
            case ORBIT -> "Circling the fight · scroll: distance " + Prefs.Replay.ORBIT.i() + zoom;
            case BROADCAST -> "Side-on TV angle · F flips side" + zoom;
            case YOU -> "Through your eyes";
            case THEM -> "Through " + r.rec.opponent + "'s eyes";
            case PATH -> "Camera path · " + r.path.size() + (r.path.size() == 1 ? " keyframe" : " keyframes") + " · WASD takes over";
        };
        int lw = smallW(g, live) + 12;
        Theme.frame(g, cx0 + 4, ly - 3, lw - 2, 12, 0xC00B1119, 0x2E9FB8D0);
        small(g, live, cx0 + 9, ly, Theme.TEXT);
        lw += 4;
        String hf = Theme.fit(font, hint, Math.round((cx1 - cx0 - lw - 22) / Theme.smallScale(g)));
        int hw = smallW(g, hf) + 10;
        Theme.frame(g, cx0 + 4 + lw, ly - 3, hw, 12, 0xA00B1119, 0x209FB8D0);
        small(g, hf, cx0 + 9 + lw, ly, Theme.LABEL);
    }

    /** A control pill "Label: value" with a small chevron; returns its width. */
    private int pill(Gfx g, int mx, int my, int x, int y, String label, String value, boolean chevron, Runnable click) {
        int w = Theme.width(font, label) + Theme.width(font, value) + 14 + (chevron ? 8 : 0);
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        Theme.frame(g, x, y, w, 16, hov ? 0xE0182230 : 0xD80B1119, hov ? 0x509FB8D0 : 0x2E9FB8D0);
        g.text(font, label, x + 7, y + 4, Theme.LABEL, true);
        g.text(font, value, x + 7 + Theme.width(font, label), y + 4, Theme.TEXT, true);
        if (chevron) {
            int cx = x + w - 10, cy = y + 7;
            g.fill(cx, cy, cx + 5, cy + 1, Theme.LABEL);
            g.fill(cx + 1, cy + 1, cx + 4, cy + 2, Theme.LABEL);
            g.fill(cx + 2, cy + 2, cx + 3, cy + 3, Theme.LABEL);
        }
        hots.add(new Hot(x, y, w, 16, click));
        return w;
    }

    private void cycleMode(int dir) {
        Replay3D.Mode[] modes = Replay3D.Mode.values();
        int i = r.mode.ordinal();
        for (int n = 0; n < modes.length; n++) {
            i = (i + dir + modes.length) % modes.length;
            if (modes[i] != Replay3D.Mode.PATH || r.path.usable()) break;
        }
        setMode(modes[i]);
    }

    private void inButton() {
        if (r.inMs > 0 && Math.abs(r.inMs - r.playhead) < 50) { r.inMs = 0; say("Start marker cleared."); } else setIn();
    }

    private void outButton() {
        if (r.outMs < r.dur && Math.abs(r.outMs - r.playhead) < 50) { r.outMs = r.dur; say("End marker cleared."); } else setOut();
    }

    /** The last few things that happened before the playhead, as a strip of timed events under the timeline. */
    private void drawEvents(Gfx g) {
        int x = cx0 + 4, w = cx1 - cx0 - 8, y = vh - M - 16;
        Theme.frame(g, x, y, w, 16, 0xD80B1119, 0x2E9FB8D0);
        java.util.List<FightMetrics.Event> ev = stats.recent(r.playhead, 5);
        if (ev.isEmpty()) {
            String t = "Events show up here as the fight plays";
            g.text(font, t, x + w / 2 - Theme.width(font, t) / 2, y + 4, Theme.DIM, true);
            return;
        }
        // newest last; drop the oldest until it fits
        int from = 0;
        while (from < ev.size() - 1) {
            int need = 0;
            for (int i = from; i < ev.size(); i++) need += Theme.width(font, Theme.clock(ev.get(i).at()) + "  " + ev.get(i).text()) + 14;
            if (need <= w - 10) break;
            from++;
        }
        int need = 0;
        for (int i = from; i < ev.size(); i++) need += Theme.width(font, Theme.clock(ev.get(i).at()) + "  " + ev.get(i).text()) + 14;
        int tx = x + Math.max(6, (w - need) / 2);
        for (int i = from; i < ev.size(); i++) {
            FightMetrics.Event e = ev.get(i);
            String t = Theme.clock(e.at());
            g.text(font, t, tx, y + 4, Theme.DIM, true);
            tx += Theme.width(font, t + "  ");
            String text = Theme.fit(font, e.text(), x + w - 6 - tx);
            g.text(font, text, tx, y + 4, i == ev.size() - 1 ? e.color() : Theme.mix(e.color(), Theme.LABEL, 0.5f), true);
            tx += Theme.width(font, text) + 6;
            if (i < ev.size() - 1) { Theme.dot(g, tx, y + 8, 1, Theme.DIM); tx += 8; }
        }
    }

    private void drawHelp(Gfx g) {
        String[] lines = {
                "P / K  play or pause · ← →  seek 2 s · , .  step one tick · R  restart",
                "1-6  camera · WASD Space Shift  fly · drag  look · scroll  speed / orbit · Alt+scroll  zoom",
                "T or Tab  next tab · H  hide everything · V  record MP4 · F  flip broadcast side",
                "B  hitboxes " + (Prefs.Replay.HITBOXES.on() ? "on" : "off") + " · N  reach lines " + (Prefs.Replay.REACH_LINES.on() ? "on" : "off")
                        + " · Y  trails and distance " + (tactical ? "on" : "off"),
                "J / L  previous / next coach moment · M  pause on key moments (Coach tab) " + (Prefs.Coach.REPLAY_PAUSE.on() ? "on" : "off"),
                "C  camera keyframe · X  delete · [ ]  jump · G  motion · 6  play the path",
                "I / O  trim start / end · U  untrim · click a round on the left to watch it"};
        int w = 0;
        for (String l : lines) w = Math.max(w, Theme.width(font, l));
        w = Math.min(cx1 - cx0 - 8, w + 20);
        int h = 26 + lines.length * 12, x = midX() - w / 2, y = ctrlY + 40;
        panel(g, x, y, w, h, "KEYS");
        for (int i = 0; i < lines.length; i++) g.text(font, Theme.fit(font, lines[i], w - 16), x + 8, y + 22 + i * 12, Theme.LABEL, true);
    }

    // ------------------------------------------------------------------ timeline

    private void drawTimeline(Gfx g, int mx, int my) {
        Theme.glass(g, tpX, tpY, tpW, tpH, 0);
        Theme.frame(g, tpX, tpY, tpW, tpH, 0xE00B1119, 0x2E9FB8D0);

        // transport: back 2 s, play/pause, forward 2 s
        int by = tpY + 4;
        transport(g, mx, my, tpX + 6, by, 0);
        transport(g, mx, my, tpX + 26, by, r.playing ? 2 : 1);
        transport(g, mx, my, tpX + 46, by, 3);
        hots.add(new Hot(tpX + 6, by, 18, 16, () -> r.seekTo(r.playhead - 2000)));
        hots.add(new Hot(tpX + 26, by, 18, 16, this::togglePlay));
        hots.add(new Hot(tpX + 46, by, 18, 16, () -> r.seekTo(r.playhead + 2000)));

        // the progress track: rounded, filling cyan into violet, with a white knob
        Theme.pill(g, tlX, tlY, tlW, 4, 0x30FFFFFF);
        int prog = tx(r.playhead) - tlX;
        if (prog > 0) Theme.gradientPill(g, tlX, tlY, Math.max(4, prog), 4, ReplayData.YOU, Theme.mix(ReplayData.YOU, ReplayData.THEM, prog / (float) tlW));
        // hit ticks above the track
        if (r.rec.et != null) {
            for (int i = 0; i < r.rec.et.length; i++) {
                int ek = r.rec.ek[i];
                if (ek != 0 && ek != 1) continue;
                int x = tx(r.rec.et[i]);
                boolean ghost = ek == 0 && r.reg(i) == vantage.combat.HitReg.REG_GHOST;
                int col = ghost ? GHOST : ek == 0 ? (r.rec.eq != null ? HitQuality.byCode(r.rec.eq[i]).color() : Theme.GOOD) : Theme.BAD;
                g.fill(x, tlY - 4, x + 1, tlY - 1, Theme.alpha(col, 0xC0));
            }
        }
        // trimmed-off parts are dimmed, with a bracket at each end of what's kept
        if (r.trimmed()) {
            int ix = tx(r.inMs), ox = tx(r.end());
            if (ix > tlX) g.fill(tlX, tlY - 3, ix, tlY + 7, 0xA0000000);
            if (ox < tlX + tlW) g.fill(ox, tlY - 3, tlX + tlW, tlY + 7, 0xA0000000);
            g.fill(ix, tlY - 4, ix + 1, tlY + 8, Theme.WARN);
            g.fill(ox - 1, tlY - 4, ox, tlY + 8, Theme.WARN);
        }
        Theme.dot(g, tlX + prog, tlY + 2, 4, Theme.alpha(ReplayData.YOU, 0x80));
        Theme.dot(g, tlX + prog, tlY + 2, 3, 0xFFFFFFFF);
        String time = Theme.clock((long) r.playhead) + " / " + Theme.clock(r.dur);
        g.text(font, time, tpX + tpW - 10 - Theme.width(font, time), tlY - 2, Theme.LABEL, true);

        // camera keyframes: diamonds just under the track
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

        // speed chips
        int sx = tpX + 6, sy = row2 + 8;
        for (int si : CHIP_SPEEDS) {
            String l = Replay3D.SPEEDS[si] == 0.5 ? "0.5x" : Math.round(Replay3D.SPEEDS[si]) + "x";
            int w = 20;
            boolean on = r.speedIdx == si, hov = Theme.inside(mx, my, sx, sy, w, 14);
            Theme.frame(g, sx, sy, w, 14, on ? Theme.mix(0xFF101722, ReplayData.YOU, 0.35f) : hov ? 0x30FFFFFF : 0x50141C28, on ? Theme.alpha(ReplayData.YOU, 0x90) : 0x2E9FB8D0);
            small(g, l, sx + w / 2 - smallW(g, l) / 2, sy + 4, on ? 0xFFFFFFFF : Theme.LABEL);
            int idx = si;
            hots.add(new Hot(sx, sy, w, 14, () -> r.speedIdx = idx));
            sx += w + 2;
        }

        // the activity waveform, with the event markers over it, then the momentum strip
        int wy = row2 + 15, amp = 6;
        float[] wave = data.wave;
        int play = (int) Math.round(r.playhead / Math.max(1, r.dur) * wvW);
        for (int c = 0; c < wvW; c += 2) {
            float v = wave[(int) Math.min(wave.length - 1, (long) c * wave.length / wvW)];
            int a = Math.max(1, Math.round(v * amp));
            int col = c <= play ? Theme.alpha(Theme.mix(0xFF8FA3BF, ReplayData.YOU, 0.35f), 0xD0) : 0x60738299;
            g.fill(wvX + c, wy - a, wvX + c + 1, wy + a, col);
        }
        int my0 = wy + amp + 3;
        float[] mo = data.momentum;
        for (int c = 0; c < wvW; c++) {
            float v = mo[(int) Math.min(mo.length - 1, (long) c * mo.length / wvW)];
            // a spectrum: violet (them on top) through grey into cyan (you on top)
            int col = v >= 0 ? Theme.mix(0xFF5C6B82, ReplayData.YOU, Math.min(1, v * 1.4f)) : Theme.mix(0xFF5C6B82, ReplayData.THEM, Math.min(1, -v * 1.4f));
            g.fill(wvX + c, my0, wvX + c + 1, my0 + 3, c <= play ? col : Theme.alpha(col, 0x70));
        }
        g.fill(wvX + play, wy - amp - 1, wvX + play + 1, my0 + 3, 0xC0FFFFFF);
        // coach moments as small flags along the top of the waveform
        if (r.coach != null) {
            for (CoachReplay.Moment m : r.coach.moments) {
                int x = wvX + (int) Math.round(Math.min(1, m.at() / (double) r.dur) * (wvW - 1));
                g.fill(x, wy - amp - 2, x + 1, wy - amp, Theme.alpha(m.col(), m.key() ? 0xFF : 0x90));
            }
        }
        // labelled markers: the most important first, never overlapping
        java.util.List<int[]> taken = new java.util.ArrayList<>();
        java.util.List<ReplayData.Marker> ms = new java.util.ArrayList<>(data.markers);
        ms.sort((p, q) -> q.prio() != p.prio() ? q.prio() - p.prio() : Long.compare(p.at(), q.at()));
        int ly = row2 - 2;
        for (ReplayData.Marker m : ms) {
            int x = wvX + (int) Math.round(Math.min(1, m.at() / (double) r.dur) * (wvW - 1));
            int lw = smallW(g, m.label()) + 8;
            int lx = Math.max(wvX, Math.min(wvX + wvW - lw, x - lw / 2));
            boolean clash = false;
            for (int[] t : taken) if (lx < t[1] + 3 && lx + lw > t[0] - 3) { clash = true; break; }
            if (clash) continue;
            taken.add(new int[]{lx, lx + lw});
            boolean past = m.at() <= r.playhead;
            int col = past ? m.color() : Theme.mix(m.color(), 0xFF5C6B82, 0.5f);
            g.fill(x, ly + 10, x + 1, wy + amp, Theme.alpha(col, 0xB0));
            Theme.dot(g, x, wy + amp, 1, col);
            Theme.frame(g, lx, ly, lw, 10, Theme.mix(0xFF0B1119, col, 0.25f), Theme.alpha(col, 0xB0));
            small(g, m.label(), lx + 4, ly + 2, past ? 0xFFFFFFFF : Theme.LABEL);
            long at = m.at();
            hots.add(new Hot(lx, ly, lw, 10, () -> r.seekTo(Math.max(0, at - 1500))));
        }
    }

    /** 0 back, 1 play, 2 pause, 3 forward: a small square button with a drawn glyph. */
    private void transport(Gfx g, int mx, int my, int x, int y, int kind) {
        boolean hov = Theme.inside(mx, my, x, y, 18, 16);
        boolean main = kind == 1 || kind == 2;
        Theme.frame(g, x, y, 18, 16, main ? (hov ? Theme.lighten(Theme.mix(0xFF101722, ReplayData.YOU, 0.45f)) : Theme.mix(0xFF101722, ReplayData.YOU, 0.35f)) : hov ? 0x30FFFFFF : 0x50141C28,
                main ? Theme.alpha(ReplayData.YOU, 0x90) : 0x2E9FB8D0);
        int c = 0xFFFFFFFF, cx = x + 9, cy = y + 8;
        switch (kind) {
            case 1 -> { for (int i = 0; i < 7; i++) g.fill(cx - 3 + i, cy - 4 + i / 2 + (i % 2 == 0 ? 0 : 0), cx - 2 + i, cy + 4 - i / 2, c); }
            case 2 -> { g.fill(cx - 3, cy - 4, cx - 1, cy + 4, c); g.fill(cx + 1, cy - 4, cx + 3, cy + 4, c); }
            case 0 -> { tri(g, cx + 1, cy, -1, c); tri(g, cx + 5, cy, -1, c); }
            default -> { tri(g, cx - 5, cy, 1, c); tri(g, cx - 1, cy, 1, c); }
        }
    }

    /** A small 4-wide triangle pointing right (dir 1) or left (dir -1), its flat side at x. */
    private static void tri(Gfx g, int x, int cy, int dir, int c) {
        for (int i = 0; i < 4; i++) {
            int xx = dir > 0 ? x + i : x - i - 1;
            g.fill(xx, cy - 3 + i, xx + 1, cy + 4 - i, c);
        }
    }

    // ------------------------------------------------------------------ recording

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
                + " It stops by itself at the end; press H to film without the dashboard" + (r.mode == Replay3D.Mode.PATH ? " (filming the camera path)." : ".");
        noticeAt = System.currentTimeMillis();
    }

    private void stopRecording() {
        if (recorder == null) return;
        recorder.stop();
        recorder = null;
        notice = "Saving video... it will open in vantage-videos when ready.";
        noticeAt = System.currentTimeMillis();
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
        int mid = hideUi ? vw / 2 : midX();
        int w = Math.max(tw, sw) + 28, h = 44, x = mid - w / 2, y = vh / 2 - 70;
        Theme.frame(g, x, y, w, h, Theme.fade(Theme.overlayFill(), a), Theme.fade(Theme.BORDER, a));
        Theme.topEdge(g, x, y, w, h, 2, Theme.fade(color, a));
        g.push();
        g.translate(mid - tw / 2f, y + 8);
        g.scale(2f, 2f);
        g.text(font, title, 0, 0, Theme.fade(color, a), true);
        g.pop();
        g.text(font, sub, mid - sw / 2, y + 30, Theme.fade(Theme.LABEL, a), true);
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
        int w = Theme.width(font, text) + 12, x = midX() - w / 2, y = vh / 2 + 40;
        Theme.frame(g, x, y, w, 13, Theme.fade(Theme.overlayFill(), a), Theme.fade(Theme.BORDER, a));
        Theme.leftEdge(g, x, y, w, 13, 2, Theme.fade(color, a));
        g.text(font, text, x + 7, y + 3, Theme.fade(color, a), true);
    }

    private void drawHitPill(Gfx g) {
        if (r.lastTier == null) return;
        long age = System.currentTimeMillis() - r.lastHitShownAt;
        if (age < 0 || age > 900) return;
        float a = age < 600 ? 1f : 1f - (age - 600) / 300f;
        String text = Theme.fixed(r.lastReach, 2) + "  " + r.lastTier.label + (r.lastGhost ? "  · GHOST HIT" : "");
        int w = Theme.width(font, text) + 12, x = midX() - w / 2, y = vh / 2 + 24;
        Theme.frame(g, x, y, w, 13, Theme.fade(Theme.overlayFill(), a), Theme.fade(Theme.BORDER, a));
        Theme.leftEdge(g, x, y, w, 13, 2, Theme.fade(r.lastTier.color(), a));
        g.text(font, text, x + 7, y + 3, Theme.fade(r.lastTier.color(), a), true);
    }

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
        if (my < laneY - 4 || my > laneY + 4) return -1;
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
            Theme.frame(g, x, y, w, 16, Theme.mix(0xFF0F1620, Theme.accent(), hov ? 0.45f : 0.32f), Theme.alpha(Theme.accent(), 0xA0));
        } else {
            Theme.frame(g, x, y, w, 16, hov ? 0xE0182230 : 0xD80B1119, hov ? 0x509FB8D0 : 0x2E9FB8D0);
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
        if (hideUi) {
            if (evB == 0 && recorder != null && Theme.inside(mx, my, vw - 8 - 70, 6, 70, 16)) { stopRecording(); return true; }
        } else {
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
            if (evB == 1 && Theme.inside(mx, my, cx0 + 4, ctrlY, 200, 16)) { cycleMode(-1); return true; }
            if (evB == 0) {
                // the newest drawn on top: check from the end
                for (int i = hots.size() - 1; i >= 0; i--) {
                    Hot h = hots.get(i);
                    if (Theme.inside(mx, my, h.x(), h.y(), h.w(), h.h())) { h.action().run(); return true; }
                }
                if (Theme.inside(mx, my, tlX - 2, tlY - 5, tlW + 4, 14)) { scrubbing = true; scrubWave = false; seekMouse(mx); return true; }
                if (Theme.inside(mx, my, wvX, row2 + 8, wvW, 22)) { scrubbing = true; scrubWave = true; seekWave(mx); return true; }
            }
            // the dashboard itself takes the click; only the 3D view starts a look-around drag
            if (my < TOP || Theme.inside(mx, my, tpX, tpY, tpW, tpH) || my >= vh - M - 16
                    || (showL && mx < cx0 - M / 2) || (showR && mx > cx1 + M / 2)) return true;
        }
        // anywhere else: drag to look (free camera)
        looking = true;
        lastMx = evX;
        lastMy = evY;
        return true;
    }

    private void seekWave(double mx) {
        r.seekTo((mx - wvX) / wvW * r.dur);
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
        if (scrubbing) { if (scrubWave) seekWave(evX / k); else seekMouse(evX / k); return true; }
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
            case 89 -> tactical = !tactical;                               // Y: trails and distance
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
            case 84, 258 -> setTab((tab + (shift() ? TABS.length - 1 : 1)) % TABS.length); // T or Tab: next tab
            case 74 -> jumpMoment(false);                                  // J: previous coach moment
            case 76 -> jumpMoment(true);                                   // L: next coach moment
            case 77 -> {                                                   // M: coach pauses on key moments
                Prefs.Coach.REPLAY_PAUSE.toggle();
                say("Pause on key moments (Coach Insights tab): " + (Prefs.Coach.REPLAY_PAUSE.on() ? "on" : "off"));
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
