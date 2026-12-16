package vantage.ui;

import net.minecraft.client.gui.Font;
import vantage.config.Prefs;
import vantage.compat.Gfx;

/** Colours and drawing helpers shared by every Vantage screen and HUD module. */
public final class Theme {
    // surfaces, darkest to lightest: a deep navy window, a darker sidebar, and raised components with a faint
    // border (the 1.3.3-beta.20 "glass" look). Not final: refresh() swaps in see-through versions when the
    // menu opacity is below 100%.
    public static int BG = 0xF20F1620;
    public static int SIDEBAR = 0xFF0C121A;
    public static int CARD = 0xFF131B26;
    public static int ROW = 0xFF151E2A;
    public static int ROW_HOVER = 0xFF1C2735;
    public static int CONTROL = 0xFF233042;
    public static final int LINE = 0x1AFFFFFF;
    /** The faint border around rows, cards and controls. */
    public static final int BORDER = 0x17FFFFFF;
    /** The border of a hovered or focused row. */
    public static final int BORDER_HOT = 0x2EFFFFFF;
    /** The second colour of gradients (sliders, the logo, meters): a violet that sits well next to any accent. */
    public static final int ACCENT2 = 0xFF8B5CF6;

    /** Buttons drawn straight over the game (HUD editor, replays) rather than on a menu panel. */
    public static int BUTTON = 0xFF233042;
    public static int BUTTON_HOVER = 0xFF1C2735;

    /** Tooltips and popovers: always solid, so their text stays readable over whatever is under them. */
    public static final int POPUP = 0xFF151E2A;

    /** Panels drawn over the game (replays, the HUD): a dark navy, faded by the menu opacity. */
    public static final int GLASS = 0x0C1219;

    /**
     * When the menu is see-through, the inner surfaces become a light tint laid over the window background
     * instead of solid colours, so stacking a row on a card on the window doesn't turn opaque again. The
     * tint strengths are chosen so that over a solid window they give the solid colours above.
     */
    private static final int TINT = 0xBFD6F5;

    private static float opacity = 1f;

    // text
    public static final int TEXT = 0xFFE9EEF6;
    public static final int LABEL = 0xFFAEB8C8;
    public static final int DIM = 0xFF6E7A8C;
    public static final int OFF = 0xFF2B3747;

    // states
    public static final int GOOD = 0xFF3DDC84;
    public static final int WARN = 0xFFFFC53D;
    public static final int BAD = 0xFFFF5A5F;
    public static final int INFO = 0xFF22D3EE;
    public static final int HITS = 0xFF7C9EF5;
    public static final int PINK = 0xFFF0A6CA;

    /** Accent colours offered in the colour picker. */
    public static final int[] PALETTE = {
            0xFF22C3E6, 0xFF8B5CF6, 0xFF6366F1, 0xFF3B82F6, 0xFF405DFF, 0xFF0EA5E9, 0xFF14B8A6,
            0xFF3DDC84, 0xFF84CC16, 0xFFFACC15, 0xFFF97316, 0xFFEF4444, 0xFFEC4899,
            0xFFD946EF, 0xFFF5F7FA, 0xFF9CA3AF};

    private Theme() {}

    /** Re-reads the menu opacity setting. Every Vantage screen calls this before it draws. */
    public static void refresh() {
        int op = Prefs.Appearance.OPACITY.i();
        opacity = op / 100f;
        if (op >= 100) {
            BG = 0xF20F1620;
            SIDEBAR = 0xFF0C121A;
            CARD = 0xFF131B26;
            ROW = 0xFF151E2A;
            ROW_HOVER = 0xFF1C2735;
            CONTROL = 0xFF233042;
        } else {
            BG = alpha(0x0F1620, Math.round(242 * opacity));
            SIDEBAR = alpha(0x05080D, Math.round(90 * opacity));
            CARD = alpha(TINT, 6);
            ROW = alpha(TINT, 10);
            ROW_HOVER = alpha(TINT, 20);
            CONTROL = alpha(TINT, 32);
        }
        BUTTON = alpha(0x233042, Math.round(255 * opacity));
        BUTTON_HOVER = alpha(0x1C2735, Math.round(255 * opacity));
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
        float p = g.pixelScale();
        if (p >= SMOOTH_FROM) {
            fine(g, p, x, y, w, h, r, 0, K_FILL, 0, color, x1, y1, x2, y2);
            return;
        }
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

    // ------------------------------------------------------------------ smooth shapes at screen resolution

    /**
     * From this many screen pixels per GUI pixel up, rounded shapes are drawn from cached mask textures.
     * Every GUI scale uses them (1.3.4-beta.9): the per-row path above cost dozens of draws per box at GUI
     * scale 1, and the textures look the same there.
     */
    private static final float SMOOTH_FROM = 1f;

    /** How much of a screen pixel a shape covers, given the pixel centre's distance from the shape's edge. */
    private interface Cover { float at(float dist); }

    private static float cover(float dist) { return Math.max(0f, Math.min(1f, 0.5f - dist)); }

    private static final Cover FILL = Theme::cover;

    /** Kinds of mask: a filled box, a ring of a given thickness, or the soft shadow at a given pixel scale. */
    private static final int K_FILL = 0, K_RING = 1, K_SHADOW = 2;

    /** Shadow strength per GUI pixel out from a panel's edge. */
    private static final int[] SHADOW = {0x46, 0x26, 0x12, 0x07};

    /** How much of a screen pixel a mask of this kind covers at a distance from the edge. Only made once per mask. */
    private static Cover coverFor(int kind, int param, float p) {
        return switch (kind) {
            case K_RING -> d -> cover(d) - cover(d + param);
            case K_SHADOW -> d -> {
                if (d <= -0.5f) return 0f;
                float out = 1 - cover(d), k = d / p;   // k: distance from the box in GUI pixels
                float a = k <= 0.5f ? SHADOW[0] : k >= SHADOW.length + 0.5f ? 0
                        : lerpTable(SHADOW, k - 0.5f);
                return out * a / 255f;
            };
            default -> FILL;
        };
    }

    private static String kindName(int kind, int param) {
        return switch (kind) {
            case K_RING -> "ring" + param;
            case K_SHADOW -> "shadow" + param;
            default -> "fill";
        };
    }

    private static float lerpTable(int[] t, float at) {
        int i = (int) Math.floor(at);
        float f = at - i;
        float a = i < t.length ? t[i] : 0, b = i + 1 < t.length ? t[i + 1] : 0;
        return a + (b - a) * f;
    }

    /**
     * Draws the rounded box (x, y, w, h) with corner radius r (all in GUI units) at the screen's real
     * resolution, so curves and corners are anti-aliased instead of stepping in whole GUI pixels. f gives
     * how much of a screen pixel is covered from its distance to the box edge; pad (screen pixels) lets it
     * reach outside the box, for shadows. kind and param pick f (see coverFor), and key the texture cache. Clipped to x1..x2, y1..y2.
     *
     * The shape is worked out once into a small texture (four corners around a straight middle row and
     * column) and drawn as at most nine pieces, so a box costs the same few draws whatever its size.
     */
    private static void fine(Gfx g, float p, int x, int y, int w, int h, float r, int pad, int kind, int param, int color,
                             int x1, int y1, int x2, int y2) {
        if ((color >>> 24) == 0) return;
        int X = Math.round(x * p), Y = Math.round(y * p);
        int W = Math.round((x + w) * p) - X, H = Math.round((y + h) * p) - Y;
        if (W <= 0 || H <= 0) return;
        // radius in half screen pixels, so pills of odd height and their textures match
        float R = Math.round(2 * Math.max(0f, Math.min(r * p, Math.min(W, H) / 2f))) / 2f;
        if (bakeSmall && x1 <= x && y1 <= y && x2 >= x + w && y2 >= y + h) {
            // the whole box as one texture of its exact size: one draw instead of up to nine
            ShapeAtlas.Region e = exact(kind, param, p, W, H, R, pad);
            if (e != null) {
                g.push();
                g.scale(1 / p, 1 / p);
                g.blit(e.id(), X - pad, Y - pad, e.w(), e.h(), e.u(), e.v(), e.w(), e.h(), ShapeAtlas.SIZE, ShapeAtlas.SIZE, color);
                g.pop();
                return;
            }
        }
        Mask m = mask(kind, param, p, R, pad);
        g.push();
        g.scale(1 / p, 1 / p);
        int cx1 = Math.round(x1 * p), cy1 = Math.round(y1 * p), cx2 = Math.round(x2 * p), cy2 = Math.round(y2 * p);
        int ox = X - pad, oy = Y - pad, RW = W + 2 * pad, RH = H + 2 * pad, E = m.edge, S = m.size;
        // columns: left part, stretched middle, right part (taken from the texture's own right side)
        int lw = Math.min(E, RW / 2), rw = Math.min(E, RW - lw), mw = RW - lw - rw;
        int th = Math.min(E, RH / 2), bh = Math.min(E, RH - th), mh = RH - th - bh;
        // reused between calls (drawing is on the render thread only), so a box allocates nothing
        int[] dx = FX, dw = FW, su = FU, sw = FUW, dy = FY, dh = FH, sv = FV, sh = FVH;
        dx[0] = ox; dx[1] = ox + lw; dx[2] = ox + lw + mw;
        dw[0] = lw; dw[1] = mw; dw[2] = rw;
        su[0] = 0; su[1] = E; su[2] = S - rw;
        sw[0] = lw; sw[1] = 1; sw[2] = rw;
        dy[0] = oy; dy[1] = oy + th; dy[2] = oy + th + mh;
        dh[0] = th; dh[1] = mh; dh[2] = bh;
        sv[0] = 0; sv[1] = E; sv[2] = S - bh;
        sh[0] = th; sh[1] = 1; sh[2] = bh;
        for (int j = 0; j < 3; j++) {
            if (dh[j] <= 0) continue;
            for (int i = 0; i < 3; i++) {
                if (dw[i] <= 0) continue;
                if (i == 1 && j == 1) {
                    // the middle is the same everywhere: solid for a fill, empty for a ring or a shadow
                    if (m.solidMiddle) {
                        int l = Math.max(cx1, dx[1]), t = Math.max(cy1, dy[1]);
                        int rr = Math.min(cx2, dx[1] + dw[1]), b = Math.min(cy2, dy[1] + dh[1]);
                        if (l < rr && t < b) g.fill(l, t, rr, b, color);
                    }
                    continue;
                }
                piece(g, m, dx[i], dy[j], dw[i], dh[j], su[i], sv[j], sw[i], sh[j], color, cx1, cy1, cx2, cy2);
            }
        }
        g.pop();
    }

    private static final int[] FX = new int[3], FW = new int[3], FU = new int[3], FUW = new int[3],
            FY = new int[3], FH = new int[3], FV = new int[3], FVH = new int[3];

    /** One piece of a mask, clipped. A piece is either 1:1 with the texture or a stretched 1 texel line. */
    private static void piece(Gfx g, Mask m, int x, int y, int w, int h, int u, int v, int uw, int vh, int color,
                              int cx1, int cy1, int cx2, int cy2) {
        int l = Math.max(x, cx1), t = Math.max(y, cy1), r = Math.min(x + w, cx2), b = Math.min(y + h, cy2);
        if (l >= r || t >= b) return;
        if (uw == w) { u += l - x; uw = r - l; }
        if (vh == h) { v += t - y; vh = b - t; }
        g.blit(m.id, l, t, r - l, b - t, m.u + u, m.v + v, uw, vh, m.texW, m.texH, color);
    }

    /**
     * A shape worked out into a texture: white, with the coverage in the alpha. It sits at (u, v) of a
     * texture texW x texH: the shared ShapeAtlas (so every shape batches into one draw), or its own when too big
     * (generation -1).
     */
    private record Mask(net.minecraft.resources.Identifier id, int u, int v, int texW, int texH, int size, int edge,
                        boolean solidMiddle, int generation) {}

    /** Masks by kind, parameter, radius and pad packed into one number, so looking one up builds no strings. */
    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Mask> MASKS = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    /** The last mask handed out: most shapes in a row are the same, so this skips the map most of the time. */
    private static long lastMaskKey = -1;
    private static Mask lastMask;

    /**
     * The mask for a box of corner radius R with pad around it: a square texture of a box 2 * ceil(R) + 1
     * wide (so its middle row and column are straight) plus the pad, made the first time it is asked for.
     */
    private static Mask mask(int kind, int param, float p, float R, int pad) {
        int r2 = Math.round(R * 2);
        long k = ((long) kind << 60) | ((long) (param & 0xFFFFF) << 40) | ((long) (r2 & 0xFFFFFF) << 16) | (pad & 0xFFFF);
        // with HUD batching off (Performance page), only masks in their own texture count
        int gen = vantage.config.Prefs.Performance.HUD_BATCH.on() ? ShapeAtlas.generation() : -1;
        if (k == lastMaskKey && (lastMask.generation == gen || lastMask.generation == -1)) return lastMask;
        Mask m = MASKS.get(k);
        if (m == null || (m.generation != gen && m.generation != -1)) m = makeMask(k, kind, param, p, R, pad);
        lastMaskKey = k;
        lastMask = m;
        return m;
    }

    private static Mask makeMask(long k, int kind, int param, float p, float R, int pad) {
        String name = "shape/" + kindName(kind, param) + "_" + Math.round(R * 2) + "_" + pad;
        Cover f = coverFor(kind, param, p);
        Mask m;
        int box = 2 * (int) Math.ceil(R) + 1, size = box + 2 * pad, edge = (size - 1) / 2;
        int[] argb = new int[size * size];
        for (int j = 0; j < size; j++)
            for (int i = 0; i < size; i++) {
                float a = clamp01(f.at(sdf(i - pad + 0.5f, j - pad + 0.5f, box, box, R)));
                argb[j * size + i] = (Math.round(a * 255) << 24) | 0xFFFFFF;
            }
        float mid = clamp01(f.at(sdf(box / 2f, box / 2f, box, box, R)));
        ShapeAtlas.Region at = vantage.config.Prefs.Performance.HUD_BATCH.on() ? ShapeAtlas.add(size, size, argb) : null;
        if (at != null) {
            m = new Mask(at.id(), at.u(), at.v(), ShapeAtlas.SIZE, ShapeAtlas.SIZE, size, edge, mid >= 0.999f, at.generation());
        } else {
            // too big for the atlas: its own texture
            m = new Mask(Gfx.texture(name, size, size, argb), 0, 0, size, size, size, edge, mid >= 0.999f, -1);
        }
        MASKS.put(k, m);
        return m;
    }

    /**
     * While true (the HUD sets it around its own drawing), small rounded boxes are drawn from a texture
     * of their exact size, one draw each. The HUD redraws the same few panels every frame, so these are
     * made once and reused; the menu's many sizes keep using the nine-piece masks.
     */
    public static boolean bakeSmall;

    /** Exact-size masks by kind, parameter, size, radius and pad: their places in the ShapeAtlas. */
    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<ShapeAtlas.Region> EXACT = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    private static int exactGeneration, exactMadeThisFrame;
    private static long exactFrame;

    /**
     * The exact-size mask for a box, or null to fall back to the nine-piece mask (too big, or too many new this
     * frame). It lives in the ShapeAtlas with every other shape, so the HUD's boxes all batch into one draw.
     */
    private static ShapeAtlas.Region exact(int kind, int param, float p, int W, int H, float R, int pad) {
        if (!vantage.config.Prefs.Performance.HUD_BATCH.on()) return null;   // nine pieces, each mask its own texture
        int w = W + 2 * pad, h = H + 2 * pad;
        if (w <= 0 || h <= 0 || w > ShapeAtlas.MAX_SIDE || h > ShapeAtlas.MAX_SIDE) return null;
        long key = ((long) kind << 62) ^ ((long) (param & 0xFFFF) << 46) ^ ((long) w << 34) ^ ((long) h << 22)
                ^ ((long) Math.round(R * 2) << 8) ^ (pad & 0xFF);
        if (exactGeneration != ShapeAtlas.generation()) { EXACT.clear(); exactGeneration = ShapeAtlas.generation(); }
        ShapeAtlas.Region e = EXACT.get(key);
        if (e != null) return e;
        // never stall a frame making many at once (a window resize changes every size): a few per frame
        long frame = System.nanoTime() / 16_000_000L;
        if (frame != exactFrame) { exactFrame = frame; exactMadeThisFrame = 0; }
        if (++exactMadeThisFrame > 3) return null;
        Cover f = coverFor(kind, param, p);
        int[] argb = new int[w * h];
        for (int j = 0; j < h; j++)
            for (int i = 0; i < w; i++) {
                float a = clamp01(f.at(sdf(i - pad + 0.5f, j - pad + 0.5f, W, H, R)));
                argb[j * w + i] = (Math.round(a * 255) << 24) | 0xFFFFFF;
            }
        e = ShapeAtlas.add(w, h, argb);
        if (e == null) return null;
        if (exactGeneration != e.generation()) { EXACT.clear(); exactGeneration = e.generation(); }
        EXACT.put(key, e);
        return e;
    }

    /** Signed distance from the point to the edge of the rounded box (0, 0, W, H) of radius R: negative inside. */
    private static float sdf(float px, float py, float W, float H, float R) {
        float hx = W / 2f, hy = H / 2f;
        float qx = Math.abs(px - hx) - (hx - R), qy = Math.abs(py - hy) - (hy - R);
        float ox = Math.max(qx, 0), oy = Math.max(qy, 0);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0) - R;
    }

    private static float clamp01(float v) { return Math.max(0f, Math.min(1f, v)); }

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
        boolean fine = g.pixelScale() >= SMOOTH_FROM;
        int ri = fine ? Math.max(0, r - 1) : r <= 1 ? Math.min(1, radius(w - 2, h - 2)) : r - 1;
        if ((fill >>> 24) == 0xFF) {
            // solid fill: the border colour laid over the fill, then the fill inside it (smooth corners)
            shape(g, x, y, w, h, r, over(border, fill), x, y, x + w, y + h);
            shape(g, x + 1, y + 1, w - 2, h - 2, ri, fill, x, y, x + w, y + h);
            return;
        }
        // see-through fill: fill and border must not overlap
        shape(g, x + 1, y + 1, w - 2, h - 2, ri, fill, x, y, x + w, y + h);
        if (fine) {
            // a 1 px band that follows the outer corner and meets the inner fill exactly
            float p = g.pixelScale();
            int t = Math.max(1, Math.round(p));
            fine(g, p, x, y, w, h, r, 0, K_RING, t, border, x, y, x + w, y + h);
            return;
        }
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
        int[] shadow = SHADOW;
        float p = g.pixelScale();
        if (p >= SMOOTH_FROM) {
            // the same falloff, but fading a screen pixel at a time and following the round corners
            int pad = (int) Math.ceil(shadow.length * p) + 1;
            fine(g, p, x, y, w, h, r, pad, K_SHADOW, Math.round(p * 100), alpha(0, Math.round(255 * opacity)), x - shadow.length - 1, y - shadow.length - 1, x + w + shadow.length + 1, y + h + shadow.length + 1);
        } else for (int k = 1; k <= shadow.length; k++)
            ring(g, x - k, y - k, w + 2 * k, h + 2 * k, r + k, r + k - 1, alpha(0, Math.round(shadow[k - 1] * opacity)));
        box(g, x, y, w, h, bg);
        boxPart(g, x, y, w, h, 0x14FFFFFF, x + 1, y + 1, x + w - 1, y + 2);
    }

    /** A raised component: its fill and a faint 1 px border (brighter when hot). Rows, cards and tiles use it. */
    public static void card(Gfx g, int x, int y, int w, int h, int fill, boolean hot) {
        frame(g, x, y, w, h, fill, hot ? BORDER_HOT : BORDER);
    }

    /**
     * A panel drawn over the game (replays, the HUD editor): dark navy glass with a soft shadow, a faint
     * border and a light line under the top edge. Faded by the menu opacity setting, never below 55%.
     */
    public static void overlay(Gfx g, int x, int y, int w, int h) {
        glass(g, x, y, w, h, 0);
        frame(g, x, y, w, h, overlayFill(), BORDER);
        boxPart(g, x, y, w, h, 0x10FFFFFF, x + 1, y + 1, x + w - 1, y + 2);
    }

    /** The fill of panels and chips drawn over the game: dark navy, at least 55% solid so text reads over a bright sky. */
    public static int overlayFill() { return alpha(GLASS, Math.round(255 * Math.max(0.55f, Math.min(0.94f, 0.25f + opacity)))); }

    /**
     * A left-to-right gradient from a to b in the shape of a pill (sliders, meters): the round ends in the
     * end colours, the straight middle in thin slices.
     */
    public static void gradientPill(Gfx g, int x, int y, int w, int h, int a, int b) {
        if (w <= 0 || h <= 0) return;
        int r = Math.min(w, h) / 2;
        if (w <= h + 1) { pill(g, x, y, w, h, mix(a, b, 0.5f)); return; }
        shape(g, x, y, w, h, r, a, x, y, x + r, y + h);
        shape(g, x, y, w, h, r, b, x + w - r, y, x + w, y + h);
        int mid = w - 2 * r, step = Math.max(2, mid / 48);
        for (int i = 0; i < mid; i += step) {
            int s = Math.min(step, mid - i);
            g.fill(x + r + i, y, x + r + i + s, y + h, mix(a, b, (i + s / 2f) / mid));
        }
    }

    /** A left-to-right gradient in a rounded box (the logo badge, primary buttons). */
    public static void gradientBox(Gfx g, int x, int y, int w, int h, int a, int b) {
        if (w <= 0 || h <= 0) return;
        int r = Math.max(1, radius(w, h));
        if (w <= 2 * r + 1) { box(g, x, y, w, h, mix(a, b, 0.5f)); return; }
        boxPart(g, x, y, w, h, a, x, y, x + r, y + h);
        boxPart(g, x, y, w, h, b, x + w - r, y, x + w, y + h);
        int mid = w - 2 * r, step = Math.max(2, mid / 48);
        for (int i = 0; i < mid; i += step) {
            int s = Math.min(step, mid - i);
            g.fill(x + r + i, y, x + r + i + s, y + h, mix(a, b, (i + s / 2f) / mid));
        }
    }

    /** A small coloured status dot with a soft halo. */
    public static void statusDot(Gfx g, int cx, int cy, int color) {
        dot(g, cx, cy, 3, alpha(color, 60));
        dot(g, cx, cy, 2, color);
    }

    /** The accent's partner for gradients: the accent itself pulled a little toward violet. */
    public static int accent2() { return mix(accent(), ACCENT2, 0.85f); }

    public static void hline(Gfx g, int x1, int x2, int y, int color) { g.fill(x1, y, x2, y + 1, color); }

    /** A round-ish dot of radius r. */
    public static void dot(Gfx g, int cx, int cy, int r, int color) {
        float p = g.pixelScale();
        if (p >= SMOOTH_FROM && r >= 1) {
            int x = cx - r, s = 2 * r + 1;
            fine(g, p, x, cy - r, s, s, s / 2f, 0, K_FILL, 0, color, x, cy - r, x + s, cy - r + s);
            return;
        }
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - dy * dy + 0.25));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    // ------------------------------------------------------------------ text

    public static void text(Gfx g, Font f, String s, int x, int y, int color) { draw(g, f, s, x, y, color, true); }

    /** Every menu text goes through here: the owner's new words for it (MenuEdits), and picking it to rename. */
    private static void draw(Gfx g, Font f, String s, int x, int y, int color, boolean shadow) {
        s = MenuEdits.t(s);
        if (MenuEdits.probing()) MenuEdits.probe(g, s, x, y, width(f, s), 8);
        g.text(f, s, x, y, color, shadow);
    }

    /** Text at about three quarters size, without a shadow: section labels and small print. */
    public static void small(Gfx g, Font f, String s, int x, int y, int color) { smallAt(g, f, s, x, y, color); }

    /** Small text centred on cx. */
    public static void smallCentered(Gfx g, Font f, String s, int cx, int y, int color) {
        smallAt(g, f, s, cx - width(f, s) * smallScale(g) / 2, y, color);
    }

    /**
     * The size small text is drawn at. Minecraft's font is pixel art, so at three quarters size its pixels
     * can land between screen pixels and letters get uneven strokes. From 3 screen pixels per GUI pixel up
     * this picks the size nearest three quarters at which each font pixel is a whole number of screen
     * pixels (2/3 at 3, exactly 3/4 at 4), so small text stays sharp. Below that, the nearest whole size
     * would be far smaller or bigger, so three quarters is kept.
     */
    public static float smallScale(Gfx g) {
        float p = g.pixelScale();
        if (p < 2.5f) return 0.75f;
        return Math.round(0.75f * p) / p;
    }

    private static void smallAt(Gfx g, Font f, String s, float x, int y, int color) {
        s = MenuEdits.t(s);
        float p = g.pixelScale(), k = smallScale(g);
        if (p >= 2.5f) {
            // start on a whole screen pixel; dy below keeps it centred where three quarters size would sit
            x = Math.round(x * p) / p;
        }
        float dy = p >= 2.5f ? Math.round((0.75f - k) * 4 * p) / p : 0;
        g.push();
        g.translate(x, y + dy);
        g.scale(k, k);
        if (MenuEdits.probing()) MenuEdits.probe(g, s, 0, 0, width(f, s), 8);
        g.text(f, s, 0, 0, color, false);
        g.pop();
    }

    public static void textFlat(Gfx g, Font f, String s, int x, int y, int color) { draw(g, f, s, x, y, color, false); }

    public static void centered(Gfx g, Font f, String s, int cx, int y, int color) { draw(g, f, s, cx - width(f, s) / 2, y, color, true); }

    public static void right(Gfx g, Font f, String s, int rightX, int y, int color) { draw(g, f, s, rightX - width(f, s), y, color, true); }

    // Measuring text is a glyph lookup per character, and fitting or wrapping it measures it again and
    // again, every frame. The answers only change with the text, the width or the font, so they are
    // remembered (the most recently used few hundred). If the font changes (a resource pack, the Unicode
    // font option) everything remembered is dropped: a probe string is measured now and then to notice.

    private static final class Memo<K, V> extends java.util.LinkedHashMap<K, V> {
        private final int max;

        Memo(int max) {
            super(max * 2, 0.75f, true);
            this.max = max;
        }

        @Override protected boolean removeEldestEntry(java.util.Map.Entry<K, V> e) { return size() > max; }
    }

    private record TextKey(String s, int w) {}

    private static final Memo<String, Integer> WIDTHS = new Memo<>(1024);
    private static final Memo<TextKey, String> FITS = new Memo<>(512);
    private static final Memo<TextKey, java.util.List<String>> WRAPS = new Memo<>(256);
    private static final String PROBE = "The quick brown fox jumps over the lazy dog 0123456789 ·×‹›";
    private static Font memoFont;
    private static int memoSig, memoCalls;

    /** Drops remembered text sizes when the font isn't the one they were measured with. */
    private static void memoCheck(Font f) {
        if (f == memoFont && (++memoCalls & 1023) != 0) return;
        int sig = f.width(PROBE);
        if (f != memoFont || sig != memoSig) {
            WIDTHS.clear();
            FITS.clear();
            WRAPS.clear();
            memoFont = f;
            memoSig = sig;
        }
    }

    /** f.width(s), remembered. Render thread only, like all drawing. */
    public static int width(Font f, String s) {
        if (s == null || s.isEmpty()) return 0;
        s = MenuEdits.t(s);
        memoCheck(f);
        Integer w = WIDTHS.get(s);
        if (w == null) {
            w = f.width(s);
            WIDTHS.put(s, w);
        }
        return w;
    }

    /** Keeps the end of the text that fits a width (a text box while typing). */
    public static String fitLeft(Font f, String s, int maxW) {
        if (s == null) return "";
        s = MenuEdits.t(s);
        int i = 0;
        while (i < s.length() && width(f, s.substring(i)) > maxW) i++;
        return s.substring(i);
    }

    /** Cuts text to fit a width, ending in "..". */
    public static String fit(Font f, String s, int maxW) {
        if (s == null) return "";
        String orig = s;
        s = MenuEdits.t(s);
        if (width(f, s) <= maxW) return s;
        TextKey key = new TextKey(s, maxW);
        String cut = FITS.get(key);
        if (cut == null) {
            cut = fitNow(f, s, maxW);
            FITS.put(key, cut);
        }
        MenuEdits.from(cut, orig);
        return cut;
    }

    private static String fitNow(Font f, String s, int maxW) {
        while (s.length() > 1 && f.width(s + "..") > maxW) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    /** Splits text into lines no wider than maxW, breaking between words. The list is shared: don't change it. */
    public static java.util.List<String> wrap(Font f, String s, int maxW) {
        if (s == null || s.isEmpty()) return java.util.List.of();
        memoCheck(f);
        String orig = s;
        s = MenuEdits.t(s);
        TextKey key = new TextKey(s, maxW);
        java.util.List<String> lines = WRAPS.get(key);
        if (lines == null) {
            lines = java.util.Collections.unmodifiableList(wrapNow(f, s, maxW));
            WRAPS.put(key, lines);
        }
        for (String line : lines) MenuEdits.from(line, orig);
        return lines;
    }

    private static java.util.List<String> wrapNow(Font f, String s, int maxW) {
        java.util.List<String> lines = new java.util.ArrayList<>();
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
        BULB("..####..", ".######.", "########", "########", ".######.", "..#..#..", "..####..", "...##..."),
        MOVE("...#....", "..###...", "...#....", "#.###.#.", "#######.", "#.###.#.", "...#....", "..###..."),
        SEARCH(".####...", "#....#..", "#....#..", "#....#..", ".####...", ".....##.", "......##", "........"),
        KEYS("########", "#.#.#.##", "########", "##.#.#.#", "########", "#......#", "########", "........"),
        SHIELD("########", "#......#", "#......#", "#......#", ".#....#.", "..#..#..", "...##...", "........"),
        POTION("..####..", "...##...", "..#..#..", ".#....#.", "#.####.#", "#######.", ".######.", "........"),
        SUN("...#....", "#..#..#.", ".#####..", "##...##.", ".#####..", "#..#..#.", "...#....", "........"),
        SIGNAL("......##", "......##", "....####", "....####", "..######", "..######", "########", "........");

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
        String c = CLOCKS.get(s);
        if (c == null) {
            if (CLOCKS.size() > 512) CLOCKS.clear();
            c = (s / 60) + ":" + String.format("%02d", s % 60);
            CLOCKS.put(s, c);
        }
        return c;
    }

    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<String> CLOCKS = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    @SuppressWarnings("unchecked")
    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<String>[] FIXED = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap[4];
    private static final String[] FIXED_PATTERNS = {"%.0f", "%.1f", "%.2f", "%.3f"};

    /**
     * String.format("%.2f", v) (for 0 to 3 decimals), remembered: replays and HUDs draw the same few
     * numbers every frame, and String.format parses its pattern on every call. Render thread only.
     */
    public static String fixed(double v, int decimals) {
        if (decimals < 0 || decimals >= FIXED.length) return String.format("%." + decimals + "f", v);
        var m = FIXED[decimals];
        if (m == null) m = FIXED[decimals] = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
        long bits = Double.doubleToLongBits(v);
        String s = m.get(bits);
        if (s == null) {
            if (m.size() > 1024) m.clear();
            s = String.format(FIXED_PATTERNS[decimals], v);
            m.put(bits, s);
        }
        return s;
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
