package vantage.replay;

import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Theme;
import vantage.config.Prefs;
import vantage.combat.HitQuality;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Top-down replay of a recorded fight: you and your opponent as discs with fading trails,
 * rings on hits, a distance line, a timeline you can scrub, and 0.5x to 4x playback.
 */
public class MapScreen extends Screen {
    private static final int YOU = 0xFF8B5CF6;
    private static final int THEM = 0xFFFF5A5F;
    private static final int CANVAS = 0xFF0B0D12;
    private static final int GRID = 0xFF151922;

    private static final double TRAIL_MS = 1500;
    private static final double RING_MS = 700;
    private static final double[] SPEEDS = {0.5, 1, 2, 4};
    private static final String[] SPEED_LABELS = {"0.5x", "1x", "2x", "4x"};

    private final Screen parent;
    private final FightRecord rec;
    private final int dur;

    private double playhead;
    private boolean playing = true;
    private int speedIdx = 1;
    private boolean scrubbing;
    private long lastNanos;

    private double camX, camZ, camScale;
    private boolean camInit;

    private int wx, wy, ww, wh;
    private int cx, cy, cw, ch;      // canvas
    private int tlY, btnY;           // timeline and button row

    public MapScreen(Screen parent, FightRecord rec) {
        super(Component.literal("Replay"));
        this.parent = parent;
        this.rec = rec;
        this.dur = Math.max(1, rec.t[rec.t.length - 1]);
        this.lastNanos = System.nanoTime();
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        super.init();
        ww = Math.min(460, width - 16);
        wh = Math.min(260, height - 16);
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        cx = wx + 8;
        cy = wy + 32;
        cw = ww - 16;
        ch = wh - 32 - 58;
        tlY = cy + ch + 10;
        btnY = tlY + 16;
        camInit = false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    // ------------------------------------------------------------------ data helpers

    /** Largest sample index whose time is at or before t. */
    private int idx(double t) {
        int lo = 0, hi = rec.t.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (rec.t[mid] <= t) lo = mid; else hi = mid - 1;
        }
        return lo;
    }

    /** Interpolated {youX, youZ, themX, themZ} at time t. */
    private double[] pos(double t) {
        int i = idx(t);
        int j = Math.min(i + 1, rec.t.length - 1);
        double span = rec.t[j] - rec.t[i];
        double f = span <= 0 ? 0 : Math.max(0, Math.min(1, (t - rec.t[i]) / span));
        return new double[]{
                rec.px[i] + (rec.px[j] - rec.px[i]) * f, rec.pz[i] + (rec.pz[j] - rec.pz[i]) * f,
                rec.ox[i] + (rec.ox[j] - rec.ox[i]) * f, rec.oz[i] + (rec.oz[j] - rec.oz[i]) * f};
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);

        long now = System.nanoTime();
        double dt = Math.min(100, (now - lastNanos) / 1_000_000.0);
        lastNanos = now;
        if (playing && !scrubbing) {
            playhead += dt * SPEEDS[speedIdx];
            if (playhead >= dur) { playhead = dur; playing = false; }
        }

        // window + header
        Theme.glass(g, wx, wy, ww, wh, Theme.BG);
        g.fill(wx + 1, wy, wx + ww - 1, wy + 2, rec.resultColor());
        String res = rec.resultText();
        g.text(font, res, wx + 12, wy + 11, rec.resultColor(), true);
        int nx = wx + 16 + font.width(res);
        g.text(font, "vs", nx, wy + 11, Theme.DIM, true);
        g.text(font, rec.opponent, nx + font.width("vs "), wy + 11, Theme.TEXT, true);
        int pageX = wx + ww - 22 - 6 - 40, d3X = pageX - 4 - 72;
        headerButton(g, pageX, wy + 7, 40, "Page", Theme.ROW_HOVER, mx, my);
        if (rec.has3d()) headerButton(g, d3X, wy + 7, 72, "Watch in 3D", Theme.accent(), mx, my);
        String sub = Theme.ago(rec.start) + " \u00b7 " + Theme.clock(rec.durationMs);
        int subRight = (rec.has3d() ? d3X : pageX) - 8;
        g.text(font, sub, subRight - font.width(sub), wy + 11, Theme.DIM, true);
        boolean xHov = inside(mx, my, wx + ww - 22, wy + 8, 14, 14);
        rounded(g, wx + ww - 22, wy + 8, 14, 14, xHov ? Theme.BAD : Theme.CONTROL);
        g.text(font, "x", wx + ww - 18, wy + 11, Theme.TEXT, true);

        // canvas
        g.fill(cx, cy, cx + cw, cy + ch, CANVAS);
        g.outline(cx, cy, cw, ch, Theme.LINE);
        updateCamera();
        drawGrid(g);
        drawTrails(g);
        drawLinkAndRings(g);
        drawPlayers(g);
        drawScaleBar(g);

        int[] live = liveCounts(playhead);
        chip(g, cx + 6, cy + 5, "Hits " + live[0], Theme.HITS);
        chip(g, cx + 6, cy + 19, "Combo " + live[2], 0xFFA78BFA);
        chip(g, cx + 6, cy + 33, "Streak " + live[3], 0xFFA78BFA);
        chip(g, cx + 6, cy + 47, "Taken " + live[1], Theme.BAD);

        if (notice != null && System.currentTimeMillis() - noticeAt < 6000) {
            int nw = font.width(notice) + 10;
            Theme.box(g, cx + 4, cy + ch - 18, Math.min(nw, cw - 8), 13, 0xE0101318);
            g.text(font, notice, cx + 9, cy + ch - 15, Theme.WARN, true);
        }
        drawTimeline(g, mx, my);
        drawButtons(g, mx, my);
    }

    /** {hits, taken, combo, streak} as of time t: combo resets when you take a hit, streak when you miss. */
    private int[] liveCounts(double t) {
        int hits = 0, taken = 0, combo = 0, streak = 0;
        if (rec.et != null) {
            for (int i = 0; i < rec.et.length && rec.et[i] <= t; i++) {
                int k = rec.ek[i];
                if (k == 0) { hits++; combo++; streak++; }
                else if (k == 1) { taken++; combo = 0; }
                else if (k == 2) { streak = 0; }
            }
        }
        return new int[]{hits, taken, combo, streak};
    }

    private void chip(GuiGraphicsExtractor g, int x, int y, String text, int color) {
        int w = font.width(text) + 10;
        Theme.box(g, x, y, w, 12, 0xC0101318);
        g.text(font, text, x + 5, y + 2, color, true);
    }

    private void updateCamera() {
        // Frame both players over a window of +-2 s around the playhead
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        int a = idx(playhead - 2000), b = idx(playhead + 2000);
        for (int i = a; i <= b; i++) {
            minX = Math.min(minX, Math.min(rec.px[i], rec.ox[i])); maxX = Math.max(maxX, Math.max(rec.px[i], rec.ox[i]));
            minZ = Math.min(minZ, Math.min(rec.pz[i], rec.oz[i])); maxZ = Math.max(maxZ, Math.max(rec.pz[i], rec.oz[i]));
        }
        double tx = (minX + maxX) / 2, tz = (minZ + maxZ) / 2;
        double extent = Math.max(10, Math.max(maxX - minX, maxZ - minZ) + 4);
        double ts = Math.min(cw, ch) * 0.72 / extent;
        if (!camInit) { camX = tx; camZ = tz; camScale = ts; camInit = true; return; }
        camX += (tx - camX) * 0.12;
        camZ += (tz - camZ) * 0.12;
        camScale = Math.exp(Math.log(camScale) + (Math.log(ts) - Math.log(camScale)) * 0.12);
    }

    private int sx(double wxp) { return (int) Math.round(cx + cw / 2.0 + (wxp - camX) * camScale); }
    private int sy(double wzp) { return (int) Math.round(cy + ch / 2.0 + (wzp - camZ) * camScale); }

    private void drawGrid(GuiGraphicsExtractor g) {
        double[] steps = {1, 2, 5, 10, 20, 50};
        double step = 50;
        for (double s : steps) if (s * camScale >= 22) { step = s; break; }
        double halfW = cw / 2.0 / camScale, halfH = ch / 2.0 / camScale;
        for (double gx = Math.floor((camX - halfW) / step) * step; gx <= camX + halfW; gx += step) {
            int x = sx(gx);
            if (x > cx && x < cx + cw) g.fill(x, cy + 1, x + 1, cy + ch - 1, GRID);
        }
        for (double gz = Math.floor((camZ - halfH) / step) * step; gz <= camZ + halfH; gz += step) {
            int y = sy(gz);
            if (y > cy && y < cy + ch) g.fill(cx + 1, y, cx + cw - 1, y + 1, GRID);
        }
    }

    private void drawTrails(GuiGraphicsExtractor g) {
        int a = idx(playhead - TRAIL_MS), b = idx(playhead);
        for (int i = a; i <= b; i++) {
            double age = (playhead - rec.t[i]) / TRAIL_MS;
            if (age < 0 || age > 1) continue;
            int alpha = (int) (200 * (1 - age)) + 20;
            dot(g, sx(rec.px[i]), sy(rec.pz[i]), 1, (alpha << 24) | (YOU & 0xFFFFFF));
            dot(g, sx(rec.ox[i]), sy(rec.oz[i]), 1, (alpha << 24) | (THEM & 0xFFFFFF));
        }
    }

    private void drawLinkAndRings(GuiGraphicsExtractor g) {
        double[] p = pos(playhead);
        int ax = sx(p[0]), ay = sy(p[1]), bx = sx(p[2]), by = sy(p[3]);

        // dashed distance line
        double len = Math.hypot(bx - ax, by - ay);
        int dots = (int) Math.min(250, len / 6);
        for (int k = 1; k < dots; k++) {
            double f = k / (double) dots;
            dot(g, (int) (ax + (bx - ax) * f), (int) (ay + (by - ay) * f), 0, 0x66FFFFFF);
        }
        String d = String.format("%.1f b", Math.hypot(p[2] - p[0], p[3] - p[1]));
        label(g, d, (ax + bx) / 2 - font.width(d) / 2, (ay + by) / 2 - 12, Theme.LABEL);

        // events
        if (rec.et == null) return;
        for (int i = 0; i < rec.et.length; i++) {
            double age = playhead - rec.et[i];
            if (age < 0 || age > RING_MS) continue;
            double[] q = pos(rec.et[i]);
            double f = age / RING_MS;
            int alpha = (int) (230 * (1 - f));
            int kind = rec.ek[i];
            if (kind == 0) {
                HitQuality tier = rec.eq != null ? HitQuality.byCode(rec.eq[i]) : HitQuality.NORMAL;
                int hx = sx(q[2]), hy = sy(q[3]);
                ring(g, hx, hy, (int) (5 + f * 16), (alpha << 24) | (tier.color() & 0xFFFFFF));
                if (age < 500) {
                    String pill = (rec.er != null ? String.format("%.2f ", rec.er[i]) : "") + tier.label;
                    int pw = font.width(pill) + 8;
                    int px0 = hx - pw / 2, py0 = hy + 10;
                    if (px0 > cx + 2 && px0 + pw < cx + cw - 2 && py0 > cy + 2 && py0 + 12 < cy + ch - 2) {
                        Theme.box(g, px0, py0, pw, 12, 0xE0101318);
                        g.fill(px0, py0 + 1, px0 + 2, py0 + 11, tier.color());
                        g.text(font, pill, px0 + 5, py0 + 2, tier.color(), true);
                    }
                }
            } else if (kind == 1) {
                ring(g, sx(q[0]), sy(q[1]), (int) (5 + f * 16), (alpha << 24) | (Theme.BAD & 0xFFFFFF));
            } else if (kind == 3 || kind == 4) {
                String jr = kind == 3 ? "JR ok" : "JR x";
                label(g, jr, sx(q[0]) - font.width(jr) / 2, sy(q[1]) + 9, (Math.max(alpha, 8) << 24) | ((kind == 3 ? Theme.GOOD : Theme.BAD) & 0xFFFFFF));
            } else {
                // miss: a small fading X just ahead of you
                int mx0 = sx(q[0]) + 8, my0 = sy(q[1]) - 8;
                int col = (alpha << 24) | (Theme.BAD & 0xFFFFFF);
                for (int k = -2; k <= 2; k++) { dot(g, mx0 + k, my0 + k, 0, col); dot(g, mx0 + k, my0 - k, 0, col); }
            }
        }
    }

    private void drawPlayers(GuiGraphicsExtractor g) {
        double[] p = pos(playhead);
        int i = idx(playhead);
        player(g, sx(p[0]), sy(p[1]), rec.pyaw[i], YOU, "You");
        player(g, sx(p[2]), sy(p[3]), rec.oyaw[i], THEM, rec.opponent);
    }

    private void player(GuiGraphicsExtractor g, int x, int y, short yaw, int color, String name) {
        disc(g, x, y, 5, color);
        double rad = Math.toRadians(yaw);
        // Minecraft yaw 0 faces +z (south); 90 faces -x (west)
        int nx = x + (int) Math.round(-Math.sin(rad) * 9);
        int ny = y + (int) Math.round(Math.cos(rad) * 9);
        dot(g, nx, ny, 1, 0xFFFFFFFF);
        label(g, name, x - font.width(name) / 2, y - 16, Theme.TEXT);
    }

    private void drawScaleBar(GuiGraphicsExtractor g) {
        double[] opts = {1, 2, 5, 10, 20, 50};
        double blocks = 1;
        for (double o : opts) { blocks = o; if (o * camScale >= 30) break; }
        int px = (int) Math.round(blocks * camScale);
        int x = cx + 8, y = cy + ch - 10;
        hline(g, x, x + px, y, Theme.LABEL);
        hline(g, x, x + 1, y - 1, Theme.LABEL);
        hline(g, x + px - 1, x + px, y - 1, Theme.LABEL);
        label(g, (int) blocks + " b", x + px + 4, y - 4, Theme.LABEL);
    }

    private void drawTimeline(GuiGraphicsExtractor g, int mx, int my) {
        rounded(g, cx, tlY, cw, 8, Theme.OFF);
        int prog = (int) Math.round(playhead / dur * cw);
        if (prog > 0) rounded(g, cx, tlY, Math.max(2, prog), 8, Theme.accent());
        if (rec.et != null) {
            for (int i = 0; i < rec.et.length; i++) {
                int x = cx + (int) Math.round(rec.et[i] / (double) dur * (cw - 1));
                int k = rec.ek[i];
                int col = k == 0 ? (rec.eq != null ? HitQuality.byCode(rec.eq[i]).color() : Theme.GOOD)
                        : k == 1 ? Theme.BAD : k == 3 ? Theme.INFO : Theme.DIM;
                g.fill(x, tlY - 2, x + 1, tlY + 10, col);
            }
        }
        g.fill(cx + prog - 1, tlY - 3, cx + prog + 1, tlY + 11, Theme.TEXT);
    }

    private void drawButtons(GuiGraphicsExtractor g, int mx, int my) {
        String play = playing ? "Pause" : (playhead >= dur ? "Replay" : "Play");
        button(g, cx, btnY, 60, 20, play, Theme.accent(), mx, my, true);
        for (int i = 0; i < SPEEDS.length; i++) {
            button(g, cx + 68 + i * 38, btnY, 34, 20, SPEED_LABELS[i], Theme.accent(), mx, my, i == speedIdx);
        }
        String time = clock(playhead) + " / " + clock(dur);
        g.text(font, time, cx + cw - font.width(time), btnY + 6, Theme.LABEL, true);
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String text, int color, int mx, int my, boolean on) {
        boolean hov = inside(mx, my, x, y, w, h);
        rounded(g, x, y, w, h, on ? (hov ? lighten(color) : color) : (hov ? Theme.ROW_HOVER : Theme.CONTROL));
        g.text(font, text, x + w / 2 - font.width(text) / 2, y + 6, Theme.TEXT, true);
    }

    private String notice;
    private long noticeAt;

    private void headerButton(GuiGraphicsExtractor g, int x, int y, int w, String text, int color, int mx, int my) {
        boolean hov = inside(mx, my, x, y, w, 15);
        Theme.box(g, x, y, w, 15, hov ? Theme.lighten(color) : color);
        g.text(font, text, x + w / 2 - font.width(text) / 2, y + 4, Theme.TEXT, true);
    }

    private static String clock(double ms) {
        int s = (int) (ms / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    // ------------------------------------------------------------------ clipped primitives

    private void hline(GuiGraphicsExtractor g, int x1, int x2, int y, int color) {
        if (y <= cy || y >= cy + ch - 1) return;
        int a = Math.max(x1, cx + 1), b = Math.min(x2, cx + cw - 1);
        if (a < b) g.fill(a, y, b, y + 1, color);
    }

    private void dot(GuiGraphicsExtractor g, int x, int y, int r, int color) {
        for (int dy = -r; dy <= r; dy++) hline(g, x - r, x + r + 1, y + dy, color);
    }

    private void disc(GuiGraphicsExtractor g, int x, int y, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            hline(g, x - half, x + half + 1, y + dy, color);
        }
    }

    private void ring(GuiGraphicsExtractor g, int x, int y, int radius, int color) {
        for (int deg = 0; deg < 360; deg += 12) {
            double rad = Math.toRadians(deg);
            dot(g, x + (int) Math.round(Math.cos(rad) * radius), y + (int) Math.round(Math.sin(rad) * radius), 0, color);
        }
    }

    private void label(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        if (x < cx + 2 || y < cy + 2 || x + font.width(s) > cx + cw - 2 || y + 9 > cy + ch - 2) return;
        g.text(font, s, x, y, color, true);
    }

    private static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int lighten(int argb) {
        int r = Math.min(255, ((argb >> 16) & 0xFF) + 40);
        int gr = Math.min(255, ((argb >> 8) & 0xFF) + 40);
        int b = Math.min(255, (argb & 0xFF) + 40);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    // ------------------------------------------------------------------ input

    private void togglePlay() {
        if (!playing && playhead >= dur) playhead = 0;
        playing = !playing;
    }

    private void seekTo(double mx) {
        playhead = Math.max(0, Math.min(dur, (mx - cx) / cw * dur));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double mx = click.x(), my = click.y();
        if (click.button() == 0) {
            if (inside(mx, my, wx + ww - 22, wy + 8, 14, 14)) { onClose(); return true; }
            int pageX = wx + ww - 22 - 6 - 40, d3X = pageX - 4 - 72;
            if (inside(mx, my, pageX, wy + 7, 40, 15)) { FightExport.exportAndOpen(rec); return true; }
            if (rec.has3d() && inside(mx, my, d3X, wy + 7, 72, 15)) {
                String why = Replay3D.open(rec, parent);
                if (why != null) { notice = why; noticeAt = System.currentTimeMillis(); }
                return true;
            }
            if (inside(mx, my, cx, btnY, 60, 20)) { togglePlay(); return true; }
            for (int i = 0; i < SPEEDS.length; i++) {
                if (inside(mx, my, cx + 68 + i * 38, btnY, 34, 20)) { speedIdx = i; return true; }
            }
            if (inside(mx, my, cx, tlY - 6, cw, 20)) { scrubbing = true; seekTo(mx); return true; }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
        if (scrubbing) { seekTo(click.x()); return true; }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (scrubbing) { scrubbing = false; return true; }
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == 32 || key == 75) { togglePlay(); return true; }                 // Space or K
        if (key == 263) { playhead = Math.max(0, playhead - 1000); return true; }  // Left
        if (key == 262) { playhead = Math.min(dur, playhead + 1000); return true; } // Right
        return super.keyPressed(event);
    }
}
