package vantage.ui;

/**
 * Edit mode's box for one piece of menu text (1.3.7-beta.3): type the new words, put the original back, or hide
 * the page, card or HUD tile the text belongs to. Opens where the owner right-clicked.
 */
final class RenamePopover extends Widget {
    private static final String BOX = "menuedit.rename";
    private final String original, hideKey;
    private String buf;
    private final Widgets.TextBox box;

    RenamePopover(String original, String hideKey, int x, int y) {
        super(84);
        this.original = original;
        this.hideKey = MenuEdits.hideable(hideKey) ? hideKey : null;
        this.x = x;
        this.y = y;
        this.w = 236;
        buf = MenuEdits.current(original);
        box = new Widgets.TextBox(BOX, "New text (empty puts the original back)", () -> buf, v -> buf = v, MenuEdits.MAX_TEXT, Theme.Icon.PAGE);
        Widgets.TextBox.focused = BOX;
    }

    private int btnY() { return y + 54; }

    private int btnW() { return (w - 16 - (hideKey != null ? 8 : 4)) / (hideKey != null ? 3 : 2); }

    private int btnX(int i) { return x + 8 + i * (btnW() + 4); }

    @Override public void render(Ctx c) {
        Theme.frame(c.g, x, y, w, h, Theme.POPUP, Theme.BORDER_HOT);
        Theme.textFlat(c.g, c.font, "RENAME", x + 8, y + 7, Theme.TEXT);
        Theme.small(c.g, c.font, Theme.fit(c.font, "Original: " + original, (int) ((w - 16) / 0.75f)), x + 8, y + 19, Theme.DIM);
        box.x = x + 8;
        box.y = y + 30;
        box.w = w - 16;
        box.h = 18;
        box.render(c);
        int by = btnY(), bw = btnW();
        Widgets.button(c.g, c.font, btnX(0), by, bw, 16, "Save", null, true, Theme.inside(c.mx, c.my, btnX(0), by, bw, 16), true);
        boolean renamed = MenuEdits.renamed(original);
        Widgets.button(c.g, c.font, btnX(1), by, bw, 16, "Original", null, false, Theme.inside(c.mx, c.my, btnX(1), by, bw, 16), renamed);
        if (hideKey != null) {
            String label = MenuEdits.hidden(hideKey) ? "Show" : "Hide";
            Widgets.button(c.g, c.font, btnX(2), by, bw, 16, label, null, false, Theme.inside(c.mx, c.my, btnX(2), by, bw, 16), true);
        }
        Theme.small(c.g, c.font, hideKey != null ? "Enter saves. Hide takes the " + what() + " out of the menu." : "Enter saves, Esc closes.",
                x + 8, y + h - 10, Theme.DIM);
    }

    private String what() {
        if (hideKey.startsWith("page:")) return "page";
        if (hideKey.startsWith("hud:")) return "tile";
        return "card";
    }

    @Override public boolean click(Ctx c, int b) {
        if (b != 0) return true;
        if (Theme.inside(c.mx, c.my, box.x, box.y, box.w, box.h)) return box.click(c, b);
        int by = btnY(), bw = btnW();
        if (Theme.inside(c.mx, c.my, btnX(0), by, bw, 16)) { clickSound(); commit(c); return true; }
        if (Theme.inside(c.mx, c.my, btnX(1), by, bw, 16) && MenuEdits.renamed(original)) {
            clickSound();
            MenuEdits.rename(original, "");
            close(c);
            return true;
        }
        if (hideKey != null && Theme.inside(c.mx, c.my, btnX(2), by, bw, 16)) {
            clickSound();
            MenuEdits.setHidden(hideKey, !MenuEdits.hidden(hideKey));
            close(c);
            return true;
        }
        return true;
    }

    private void commit(Ctx c) {
        MenuEdits.rename(original, buf.trim());
        close(c);
    }

    private void close(Ctx c) {
        Widgets.TextBox.focused = null;
        c.screen.closePopover();
    }

    @Override public boolean key(Ctx c, int key) {
        if (key == 257 || key == 335) { commit(c); return true; }   // Enter
        if (key == 256) { close(c); return true; }                  // Esc
        Widgets.TextBox.focused = BOX;
        return box.key(c, key);
    }

    @Override public boolean typed(Ctx c, int cp) {
        Widgets.TextBox.focused = BOX;
        return box.typed(c, cp);
    }
}
