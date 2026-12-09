package vantage.ui;

import net.minecraft.client.gui.Font;
import vantage.config.Prefs;
import vantage.compat.Gfx;

/** Colours and drawing helpers shared by every Vantage screen and HUD module. */
public final class Theme {
    // surfaces, darkest to lightest: a deep blue-grey page, a slightly lighter sidebar, and raised
    // components. Not final: refresh() swaps in see-through versions when the menu opacity is below 100%.
    public static int BG = 0xF211171C;
    public static int SIDEBAR = 0xFF151C22;
    public static int CARD = 0xFF151C22;
    public static int ROW = 0xFF1A2228;
    public static int ROW_HOVER = 0xFF232D32;
    public static int CONTROL = 0xFF2A353B;
    public static final int LINE = 0x1AFFFFFF;

    /** Buttons drawn straight over the game (HUD editor, replays) rather than on a menu panel. */
    public static int BUTTON = 0xFF2A353B;
    public static int BUTTON_HOVER = 0xFF232D32;

    /** Tooltips and popovers: always solid, so their text stays readable over whatever is under them. */
    public static final int POPUP = 0xFF1A2228;

    /**
     * When the menu is see-through, the inner surfaces become a light tint laid over the window background
     * instead of solid colours, so stacking a row on a card on the window doesn't turn opaque again. The
     * tint strengths are chosen so that over a solid window they give the solid colours above.
     */
    private static final int TINT = 0xC2ECF8;

    private static float opacity = 1f;

    // text
    public static final int TEXT = 0xFFE8EBFF;
    public static final int LABEL = 0xFFB4BAD3;
    public static final int DIM = 0xFF78818D;
    public static final int OFF = 0xFF3A454C;

    // states
    public static final int GOOD = 0xFF3DDC84;
    public static final int WARN = 0xFFFFC53D;
    public static final int BAD = 0xFFFF5A5F;
    public static final int INFO = 0xFF22D3EE;
    public static final int HITS = 0xFF7C9EF5;
    public static final int PINK = 0xFFF0A6CA;

    /** Accent colours offered in the colour picker. */
    public static final int[] PALETTE = {
            0xFF405DFF, 0xFF8B5CF6, 0xFF6366F1, 0xFF3B82F6, 0xFF0EA5E9, 0xFF22D3EE, 0xFF14B8A6,
            0xFF3DDC84, 0xFF84CC16, 0xFFFACC15, 0xFFF97316, 0xFFEF4444, 0xFFEC4899,
            0xFFD946EF, 0xFFF5F7FA, 0xFF9CA3AF};

    private Theme() {}

    /** Re-reads the menu opacity setting. Every Vantage screen calls this before it draws. */
    public static void refresh() {
        int op = Prefs.Appearance.OPACITY.i();
        opacity = op / 100f;
        if (op >= 100) {
            BG = 0xF211171C;
            SIDEBAR = 0xFF151C22;
            CARD = 0xFF151C22;
            ROW = 0xFF1A2228;
            ROW_HOVER = 0xFF232D32;
            CONTROL = 0xFF2A353B;
        } else {
            BG = alpha(0x11171C, Math.round(242 * opacity));
            SIDEBAR = alpha(TINT, 6);
            CARD = alpha(TINT, 6);
            ROW = alpha(TINT, 13);
            ROW_HOVER = alpha(TINT, 26);
            CONTROL = alpha(TINT, 36);
        }
        BUTTON = alpha(0x2A353B, Math.round(255 * opacity));
        BUTTON_HOVER = alpha(0x232D32, Math.round(255 * opacity));
    }

    /** A label or chip background drawn over the game, faded by the menu opacity setting. */
    public static int floating(int argb) { return fade(argb, opacity); }

    public static int accent() { return Prefs.Appearance.ACCENT.argb(); }

    /** The accent mixed 40% toward white, for text on dark backgrounds. */
    public static int accentSoft() { return mix(accent(), 0xFFFFFFFF, 0.4f); }

    // ------------------------------------------------------------------ colour maths

    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF, aa = (a >>> 24);
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF, ba = (b >>> 24);
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    /** Multiplies the colour's alpha by f (0..1). */
    public static int fade(int argb, float f) {
        int a = (int) (((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, f)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static int alpha(int argb, int alpha) { return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0xFFFFFF); }

    public static int lighten(int argb) { return mix(argb, 0xFFFFFFFF, 0.18f) | (argb & 0xFF000000); }

    // ------------------------------------------------------------------ shapes

    /**
     * The corner radius boxes are drawn with: the Rounded corners setting, or 1 (just the corner pixel
     * left out) when it is off. Never more than half the box's short side, so small boxes become pills.
     */
    public static int radius(int w, int h) {
        if (w < 3 || h < 3) return 0;
        int r = Prefs.Appearance.ROUNDED.on() ? Prefs.Appearance.RADIUS.i() : 1;
        return Math.max(0, Math.min(r, Math.min(w, h) / 2));
    }

    /** How far row i (counted from the nearest top or bottom edge) of a corner of radius r is pulled in. */
    private static int cornerInset(int r, int i) {
        if (r <= 0 || i >= r) return 0;
        if (r == 1) return 1;
        double dy = r - i - 0.5;
        return Math.max(0, (int) Math.ceil(r - Math.sqrt(r * r - dy * dy) - 0.25));
    }

    /** The inset of row j of a box h tall with corner radius r. */
    private static int rowInset(int r, int j, int h) {
        if (j < r) return cornerInset(r, j);
        if (j >= h - r) return cornerInset(r, h - 1 - j);
        return 0;
    }

    /** Filled box with rounded corners (see radius()). Rows never overlap, so see-through colours stay even. */
    public static void box(Gfx g, int x, int y, int w, int h, int color) {
        boxPart(g, x, y, w, h, color, x, y, x + w, y + h);
    }

    /** A box whose ends are fully round (switches, slider knobs, chips), whatever the corner setting. */
    public static void pill(Gfx g, int x, int y, int w, int h, int color) {
        if (w < 3 || h < 3) { g.fill(x, y, x + w, y + h, color); return; }
        shape(g, x, y, w, h, Math.min(w, h) / 2, color, x, y, x + w, y + h);
    }

    /**
     * Fills only the part of the rounded box (x, y, w, h) that lies inside the rectangle x1..x2, y1..y2.
     * For a stripe along the edge of a box (a coloured top bar, a side marker) that follows its corners.
     */
    public static void boxPart(Gfx g, int x, int y, int w, int h, int color, int x1, int y1, int x2, int y2) {
        shape(g, x, y, w, h, radius(w, h), color, x1, y1, x2, y2);
    }

    /** Rounded box of radius r, clipped to x1..x2, y1..y2. Radius 2 and up gets smoothed (anti-aliased) corners. */
    private static void shape(Gfx g, int x, int y, int w, int h, int r, int color, int x1, int y1, int x2, int y2) {
        if (w <= 0 || h <= 0) return;
        x1 = Math.max(x, x1); x2 = Math.min(x + w, x2);
        y1 = Math.max(y, y1); y2 = Math.min(y + h, y2);
        if (x1 >= x2 || y1 >= y2) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        int midTop = Math.max(y1, y + r), midBottom = Math.min(y2, y + h - r);
        for (int row = y1; row < Math.min(y2, y + r); row++) cornerRow(g, x, w, r, row - y, row, x1, x2, color);
        if (midTop < midBottom) g.fill(x1, midTop, x2, midBottom, color);
        for (int row = Math.max(y1, Math.max(y + r, y + h - r)); row < y2; row++) cornerRow(g, x, w, r, y + h - 1 - row, row, x1, x2, color);
    }

    /** One row of a corner: the solid part, then the edge pixels at their coverage. */
    private static void cornerRow(Gfx g, int x, int w, int r, int i, int row, int x1, int x2, int color) {
        if (r < 2) { span(g, x, w, cornerInset(r, i), row, x1, x2, color); return; }
        float[] cov = coverage(r)[i];
        int solid = cov.length;   // pixels before this are partly covered
        span(g, x, w, solid, row, x1, x2, color);
        int a = color >>> 24;
        for (int px = 0; px < cov.length; px++) {
            if (cov[px] <= 0) continue;
            int c = alpha(color, Math.round(a * cov[px]));
            int lx = x + px, rx = x + w - 1 - px;
            if (lx >= x1 && lx < x2) g.fill(lx, row, lx + 1, row + 1, c);
            if (rx != lx && rx >= x1 && rx < x2) g.fill(rx, row, rx + 1, row + 1, c);
        }
    }

    private static final float[][][] COVERAGE = new float[17][][];

    /**
     * For a corner of radius r: per row from the edge, the coverage of each pixel before the first fully
     * covered one, measured with 4 x 4 samples per pixel.
     */
    private static float[][] coverage(int r) {
        r = Math.min(r, 16);
        if (COVERAGE[r] != null) return COVERAGE[r];
        float[][] rows = new float[r][];
        for (int py = 0; py < r; py++) {
            float[] c = new float[r];
            int solid = r;
            for (int px = r - 1; px >= 0; px--) {
                int in = 0;
                for (int sy = 0; sy < 4; sy++)
                    for (int sx = 0; sx < 4; sx++) {
                        double dx = px + (sx + 0.5) / 4 - r, dy = py + (sy + 0.5) / 4 - r;
                        if (dx * dx + dy * dy <= r * r) in++;
                    }
                c[px] = in / 16f;
                if (in == 16 && solid == px + 1) solid = px;
            }
            rows[py] = java.util.Arrays.copyOf(c, solid);
        }
        return COVERAGE[r] = rows;
    }

    private static void span(Gfx g, int x, int w, int inset, int row, int x1, int x2, int color) {
        int l = Math.max(x1, x + inset), r = Math.min(x2, x + w - inset);
        if (l < r) g.fill(l, row, r, row + 1, color);
    }

    /** A stripe of the given thickness along the top of a box, following its corners. */
    public static void topEdge(Gfx g, int x, int y, int w, int h, int thickness, int color) {
        boxPart(g, x, y, w, h, color, x, y, x + w, y + thickness);
    }

    /** A stripe of the given thickness down the left side of a box, following its corners. */
    public static void leftEdge(Gfx g, int x, int y, int w, int h, int thickness, int color) {
        boxPart(g, x, y, w, h, color, x, y, x + thickness, y + h);
    }

    /** A faint light over the top half of a box, so flat surfaces read as slightly raised. */
    public static void gloss(Gfx g, int x, int y, int w, int h) {
        boxPart(g, x, y, w, h, 0x0BFFFFFF, x, y, x + w, y + h / 2);
        boxPart(g, x, y, w, h, 0x0AFFFFFF, x, y, x + w, y + 1);
    }

    /** Box with a 1 px border. */
    public static void frame(Gfx g, int x, int y, int w, int h, int fill, int border) {
        if (w <= 0 || h <= 0) return;
        if (w < 3 || h < 3) { box(g, x, y, w, h, border); return; }
        int r = radius(w, h);
        int ri = r <= 1 ? Math.min(1, radius(w - 2, h - 2)) : r - 1;
        if ((fill >>> 24) == 0xFF) {
            // solid fill: the border colour laid over the fill, then the fill inside it (smooth corners)
            shape(g, x, y, w, h, r, over(border, fill), x, y, x + w, y + h);
            shape(g, x + 1, y + 1, w - 2, h - 2, ri, fill, x, y, x + w, y + h);
            return;
        }
        // see-through fill: fill and border must not overlap
        shape(g, x + 1, y + 1, w - 2, h - 2, ri, fill, x, y, x + w, y + h);
        ring(g, x, y, w, h, r, ri, border);
    }

    /** A 1 px ring: the box (x, y, w, h) with corner r, minus the box 1 px inside it with corner ri. */
    private static void ring(Gfx g, int x, int y, int w, int h, int r, int ri, int color) {
        if (w < 3 || h < 3) return;
        int ih = h - 2;
        g.fill(x + rowInset(r, 0, h), y, x + w - rowInset(r, 0, h), y + 1, color);
        g.fill(x + rowInset(r, h - 1, h), y + h - 1, x + w - rowInset(r, h - 1, h), y + h, color);
        int m1 = Math.max(r, 1 + ri), m2 = h - m1;
        for (int j = 1; j < h - 1; j++) {
            if (j >= m1 && j < m2) {
                g.fill(x, y + j, x + 1, y + m2, color);
                g.fill(x + w - 1, y + j, x + w, y + m2, color);
                j = m2 - 1;
                continue;
            }
            int o = rowInset(r, j, h), i = rowInset(ri, j - 1, ih);
            g.fill(x + o, y + j, x + 1 + i, y + j + 1, color);
            g.fill(x + w - 1 - i, y + j, x + w - o, y + j + 1, color);
        }
    }

    /** src laid over an opaque dst. */
    private static int over(int src, int dst) {
        return mix(dst, src | 0xFF000000, (src >>> 24) / 255f) | 0xFF000000;
    }

    /** Panel with a soft shadow all round and a faint highlight under the top edge. */
    public static void glass(Gfx g, int x, int y, int w, int h, int bg) {
        int r = Math.max(1, radius(w, h));
        int[] shadow = {0x46, 0x26, 0x12, 0x07};
        for (int k = 1; k <= shadow.length; k++)
            ring(g, x - k, y - k, w + 2 * k, h + 2 * k, r + k, r + k - 1, alpha(0, Math.round(shadow[k - 1] * opacity)));
        box(g, x, y, w, h, bg);
        boxPart(g, x, y, w, h, 0x14FFFFFF, x + 1, y + 1, x + w - 1, y + 2);
    }

    public static void hline(Gfx g, int x1, int x2, int y, int color) { g.fill(x1, y, x2, y + 1, color); }

    /** A round-ish dot of radius r. */
    public static void dot(Gfx g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - dy * dy + 0.25));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    // ------------------------------------------------------------------ text

    public static void text(Gfx g, Font f, String s, int x, int y, int color) { g.text(f, s, x, y, color, true); }

    /** Text at three quarters size, without a shadow: section labels and small print. */
    public static void small(Gfx g, Font f, String s, int x, int y, int color) {
        g.push();
        g.translate(x, y);
        g.scale(0.75f, 0.75f);
        g.text(f, s, 0, 0, color, false);
        g.pop();
    }

    public static void textFlat(Gfx g, Font f, String s, int x, int y, int color) { g.text(f, s, x, y, color, false); }

    public static void centered(Gfx g, Font f, String s, int cx, int y, int color) { g.text(f, s, cx - f.width(s) / 2, y, color, true); }

    public static void right(Gfx g, Font f, String s, int rightX, int y, int color) { g.text(f, s, rightX - f.width(s), y, color, true); }

    /** Cuts text to fit a width, ending in "..". */
    public static String fit(Font f, String s, int maxW) {
        if (s == null) return "";
        if (f.width(s) <= maxW) return s;
        while (s.length() > 1 && f.width(s + "..") > maxW) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    /** Splits text into lines no wider than maxW, breaking between words. */
    public static java.util.List<String> wrap(Font f, String s, int maxW) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (s == null || s.isEmpty()) return lines;
        maxW = Math.max(20, maxW);
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (f.width(next) <= maxW) { line.setLength(0); line.append(next); continue; }
            if (line.length() > 0) lines.add(line.toString());
            line.setLength(0);
            // a single word longer than the line: cut it
            while (f.width(word) > maxW && word.length() > 1) {
                int n = word.length();
                while (n > 1 && f.width(word.substring(0, n)) > maxW) n--;
                lines.add(word.substring(0, n));
                word = word.substring(n);
            }
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    // ------------------------------------------------------------------ icons

    /**
     * 8x8 pixel icons for the sidebar and buttons, drawn with fills so they stay crisp at any GUI scale.
     * '#' is a pixel.
     */
    public enum Icon {
        HOME("...##...", "..####..", ".######.", "########", ".##..##.", ".##..##.", ".######.", "........"),
        HUD("########", "#......#", "#.##...#", "#......#", "#...##.#", "#......#", "########", "........"),
        SWORD("......##", ".....###", "....###.", "#..###..", ".####...", "..##....", ".#.#....", "#......."),
        LIST("##.#####", "........", "##.#####", "........", "##.#####", "........", "##.#####", "........"),
        PEOPLE(".##..##.", ".##..##.", "........", "###.####", "###.####", "###.####", "........", "........"),
        BOLT("....##..", "...##...", "..##....", ".######.", "....##..", "...##...", "..##....", "........"),
        FILM("#.####.#", "########", "#......#", "#......#", "#......#", "########", "#.####.#", "........"),
        BRUSH(".....###", "....####", "...####.", "..###...", ".##.....", "###.....", "##......", "........"),
        GEAR("..#..#..", ".######.", "##.##.##", ".##..##.", ".##..##.", "##.##.##", ".######.", "..#..#.."),
        PLAY(".#......", ".##.....", ".###....", ".####...", ".###....", ".##.....", ".#......", "........"),
        MAP("#..#..#.", "##.##.##", "#.##.##.", "#..#..#.", "#..#..#.", "##.##.##", "#.##.##.", "........"),
        PAGE("#####...", "#...##..", "#....##.", "#.####.#", "#......#", "#.####.#", "########", "........"),
        REC("..####..", ".######.", "########", "########", "########", "########", ".######.", "..####.."),
        BACK("...#....", "..##....", ".#######", "########", ".#######", "..##....", "...#....", "........"),
        RESET("..####..", ".#....#.", "#.......", "#....###", "#.....##", ".#...#.#", "..###...", "........"),
        TRASH("..####..", "########", ".#.##.#.", ".#.##.#.", ".#.##.#.", ".#.##.#.", ".######.", "........"),
        CROSSHAIR("...##...", "...##...", "........", "##.##.##", "##.##.##", "........", "...##...", "...##..."),
        MOVE("...#....", "..###...", "...#....", "#.###.#.", "#######.", "#.###.#.", "...#....", "..###...");

        final String[] rows;
        Icon(String... rows) { this.rows = rows; }
    }

    public static void icon(Gfx g, Icon icon, int x, int y, int color) {
        for (int r = 0; r < 8; r++) {
            String row = icon.rows[r];
            int c = 0;
            while (c < 8) {
                if (row.charAt(c) != '#') { c++; continue; }
                int start = c;
                while (c < 8 && row.charAt(c) == '#') c++;
                g.fill(x + start, y + r, x + c, y + r + 1, color);
            }
        }
    }

    // ------------------------------------------------------------------ small formatting

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public static String clock(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    /** "5m ago", "3d ago". */
    public static String ago(long then) {
        if (then <= 0) return "never";
        long s = Math.max(0, (System.currentTimeMillis() - then) / 1000);
        if (s < 60) return s + "s ago";
        if (s < 3600) return (s / 60) + "m ago";
        if (s < 86400) return (s / 3600) + "h ago";
        return (s / 86400) + "d ago";
    }

    public static String pct(int part, int whole) {
        return whole <= 0 ? "-" : Math.round(part * 100.0 / whole) + "%";
    }
}
