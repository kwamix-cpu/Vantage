package vantage.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import vantage.config.Prefs;

/** Colours and drawing helpers shared by every Vantage screen and HUD module. */
public final class Theme {
    // surfaces, darkest to lightest
    public static final int BG = 0xF00B0D12;
    public static final int SIDEBAR = 0xFF08090D;
    public static final int CARD = 0xFF12151C;
    public static final int ROW = 0xFF181C25;
    public static final int ROW_HOVER = 0xFF20252F;
    public static final int CONTROL = 0xFF262B36;
    public static final int LINE = 0x1AFFFFFF;

    // text
    public static final int TEXT = 0xFFF5F7FA;
    public static final int LABEL = 0xFFB3BCC9;
    public static final int DIM = 0xFF6B7280;
    public static final int OFF = 0xFF3A404D;

    // states
    public static final int GOOD = 0xFF3DDC84;
    public static final int WARN = 0xFFFFC53D;
    public static final int BAD = 0xFFFF5A5F;
    public static final int INFO = 0xFF22D3EE;
    public static final int HITS = 0xFF7C9EF5;
    public static final int PINK = 0xFFF0A6CA;

    /** Accent colours offered in the colour picker. */
    public static final int[] PALETTE = {
            0xFF8B5CF6, 0xFF6366F1, 0xFF3B82F6, 0xFF0EA5E9, 0xFF22D3EE, 0xFF14B8A6,
            0xFF3DDC84, 0xFF84CC16, 0xFFFACC15, 0xFFF97316, 0xFFEF4444, 0xFFEC4899,
            0xFFD946EF, 0xFFF5F7FA, 0xFF9CA3AF, 0xFF4B5563};

    private Theme() {}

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

    /** Filled box with its corner pixels left out (reads as slightly rounded). */
    public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        if (w < 3 || h < 3) { g.fill(x, y, x + w, y + h, color); return; }
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
    }

    /** Box with a 1 px border. */
    public static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
        box(g, x, y, w, h, border);
        box(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    /** Panel with a soft drop shadow and a faint highlight under the top edge. */
    public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg) {
        g.fill(x + 1, y + h, x + w - 1, y + h + 1, 0x40000000);
        g.fill(x + 2, y + h + 1, x + w - 2, y + h + 2, 0x20000000);
        box(g, x, y, w, h, bg);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x10FFFFFF);
    }

    public static void hline(GuiGraphicsExtractor g, int x1, int x2, int y, int color) { g.fill(x1, y, x2, y + 1, color); }

    /** A round-ish dot of radius r. */
    public static void dot(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - dy * dy + 0.25));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    // ------------------------------------------------------------------ text

    public static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) { g.text(f, s, x, y, color, true); }

    public static void textFlat(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) { g.text(f, s, x, y, color, false); }

    public static void centered(GuiGraphicsExtractor g, Font f, String s, int cx, int y, int color) { g.text(f, s, cx - f.width(s) / 2, y, color, true); }

    public static void right(GuiGraphicsExtractor g, Font f, String s, int rightX, int y, int color) { g.text(f, s, rightX - f.width(s), y, color, true); }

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
        MOVE("...#....", "..###...", "...#....", "#.###.#.", "#######.", "#.###.#.", "...#....", "..###...");

        final String[] rows;
        Icon(String... rows) { this.rows = rows; }
    }

    public static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int color) {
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
