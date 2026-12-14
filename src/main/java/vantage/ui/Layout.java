package vantage.ui;

import net.minecraft.client.gui.Font;

import java.util.List;

/**
 * Stacks widgets down a page. Cards group rows: {@code card("Title")} ... {@code end()} draws a card
 * behind everything added in between.
 */
public final class Layout {
    public static final int GAP = 6, CARD_PAD = 9, CARD_GAP = 12;
    /** Sections are cards (1.3.4-beta.9), so their rows sit this far inside the card's edges. */
    private static final int SIDE_PAD = 9;

    private final List<Widget> out;
    private final Font font;
    private final int x0, w0;
    private int y;
    private Widgets.CardBg card;
    private int cardTop;

    public Layout(List<Widget> out, Font font, int x, int y, int w) {
        this.out = out;
        this.font = font;
        this.x0 = x;
        this.y = y;
        this.w0 = w;
    }

    public int width() { return card != null ? w0 - SIDE_PAD * 2 : w0; }

    private int left() { return card != null ? x0 + SIDE_PAD : x0; }

    public int y() { return y; }

    public void gap(int g) { y += g; }

    /** Full-width widget. */
    public <T extends Widget> T add(T wd) {
        wd.x = left();
        wd.y = y;
        wd.w = width();
        wd.measure(font);
        out.add(wd);
        y += wd.h + GAP;
        return wd;
    }

    /** Widgets side by side, sharing the width equally. */
    public void row(Widget... ws) {
        int n = ws.length, cw = (width() - GAP * (n - 1)) / n, h = 0;
        for (int i = 0; i < n; i++) {
            Widget wd = ws[i];
            wd.x = left() + i * (cw + GAP);
            wd.y = y;
            wd.w = cw;
            wd.measure(font);
            out.add(wd);
            h = Math.max(h, wd.h);
        }
        for (Widget wd : ws) wd.h = h; // side by side widgets line up
        y += h + GAP;
    }

    /** A grid of widgets, n per row. */
    public void grid(int cols, List<? extends Widget> ws) {
        for (int i = 0; i < ws.size(); i += cols) {
            Widget[] r = new Widget[cols];
            int k = 0;
            for (; k < cols && i + k < ws.size(); k++) r[k] = ws.get(i + k);
            for (; k < cols; k++) r[k] = new Spacer(ws.get(i).h);
            row(r);
        }
    }

    /**
     * Two columns side by side from here down; the left one takes {@code frac} of the width. Build into
     * each, then call {@link #join} to carry on below the taller one.
     */
    public Layout[] split(float frac) {
        if (card != null) end();
        int lw = Math.round((w0 - CARD_GAP) * frac);
        return new Layout[]{new Layout(out, font, x0, y, lw), new Layout(out, font, x0 + lw + CARD_GAP, y, w0 - lw - CARD_GAP)};
    }

    /** Ends the columns made by {@link #split} and continues below the tallest. */
    public void join(Layout... cols) {
        int bottom = y;
        for (Layout c : cols) {
            c.end();
            bottom = Math.max(bottom, c.y);
        }
        y = bottom;
    }

    public int fullWidth() { return w0; }

    /** True when there's room for two columns of cards side by side (the full menu size). */
    public boolean wide() { return w0 >= 600; }

    /** Two equal columns when wide, else this layout twice (one column, top to bottom). Call {@link #join} after. */
    public Layout[] columns() { return wide() ? split(0.5f) : new Layout[]{this, this}; }

    public void card(String title) { card(title, null); }

    public void card(String title, String right) {
        if (card != null) end();
        card = new Widgets.CardBg();
        card.x = x0;
        card.y = y;
        card.w = w0;
        cardTop = y;
        out.add(card);
        y += CARD_PAD;
        if (title != null) add(new Widgets.Heading(title, right));
    }

    public void end() {
        if (card == null) return;
        y += CARD_PAD - GAP;
        card.h = y - cardTop;
        card = null;
        y += CARD_GAP;
    }

    /** Empty space that takes a grid slot. */
    public static final class Spacer extends Widget {
        public Spacer(int h) { super(h); }

        @Override public void render(Ctx c) {}
    }
}
