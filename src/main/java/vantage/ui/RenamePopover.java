package vantage.ui;

/**
 * Edit mode's box for one piece of menu text (1.3.7-beta.3): type the new words, put the original back, or hide
 * the page, card or HUD tile the text belongs to. Opens where the owner right-clicked.
 */
public final class RenamePopover extends Widget {
    private static final String BOX = "menuedit.rename";
    private final String original, hideKey;
    private final boolean hud;
    /** The setting this text labels, or null: then the box also sets it for everyone. */
    private final vantage.config.Option<?> option;
    private final Runnable onClose;
    private String buf;
    private final Widgets.TextBox box;

    RenamePopover(String original, String hideKey, int x, int y) { this(original, hideKey, x, y, false, null); }

    /** A HUD element's words (hud), closed by onClose where the screen isn't the menu. */
    public RenamePopover(String original, String hideKey, int x, int y, boolean hud, Runnable onClose) {
        super(84);
        this.original = original;
        this.hud = hud;
        this.onClose = onClose;
        this.hideKey = MenuEdits.hideable(hideKey) ? hideKey : null;
        vantage.config.Option<?> opt = null;
        if (hideKey != null && hideKey.startsWith("opt:"))
            for (vantage.config.Option<?> o : vantage.config.Settings.all()) if (o.id.equals(hideKey.substring(4))) opt = o;
        this.option = opt;
        if (opt != null) { h = 112; w = 270; }
        this.x = x;
        this.y = y;
        this.w = 236;
        buf = MenuEdits.current(original, hud);
        box = new Widgets.TextBox(BOX, "New text (empty puts the original back)", () -> buf, v -> buf = v, MenuEdits.MAX_TEXT, Theme.Icon.PAGE);
        Widgets.TextBox.focused = BOX;
    }

    private int btnY() { return y + 54; }

    private int btnW() { return (w - 16 - (hideKey != null ? 8 : 4)) / (hideKey != null ? 3 : 2); }

    private int btnX(int i) { return x + 8 + i * (btnW() + 4); }

    @Override public void render(Ctx c) {
        Theme.frame(c.g, x, y, w, h, Theme.POPUP, Theme.BORDER_HOT);
        Theme.textFlat(c.g, c.font, hud ? "RENAME HUD TEXT" : "RENAME", x + 8, y + 7, Theme.TEXT);
        Theme.small(c.g, c.font, Theme.fit(c.font, "Original: " + original, (int) ((w - 16) / 0.75f)), x + 8, y + 19, Theme.DIM);
        box.x = x + 8;
        box.y = y + 30;
        box.w = w - 16;
        box.h = 18;
        box.render(c);
        int by = btnY(), bw = btnW();
        Widgets.button(c.g, c.font, btnX(0), by, bw, 16, "Save", null, true, Theme.inside(c.mx, c.my, btnX(0), by, bw, 16), true);
        boolean renamed = MenuEdits.renamed(original, hud);
        Widgets.button(c.g, c.font, btnX(1), by, bw, 16, "Original", null, false, Theme.inside(c.mx, c.my, btnX(1), by, bw, 16), renamed);
        if (hideKey != null) {
            String label = MenuEdits.hidden(hideKey) ? "Show" : "Hide";
            Widgets.button(c.g, c.font, btnX(2), by, bw, 16, label, null, false, Theme.inside(c.mx, c.my, btnX(2), by, bw, 16), true);
        }
        if (option != null) {
            int oy = by + 22, ow = (w - 24) / 3;
            String st = MenuEdits.lockState(option.id);
            Theme.small(c.g, c.font, "Everyone: " + (st == null ? "their own choice" : st.equals("Locked") ? "locked to it" : "it's the default")
                    + (MenuEdits.lockPending(option.id) ? " (not saved)" : ""), x + 8, oy - 1, Theme.DIM);
            oy += 8;
            Widgets.button(c.g, c.font, x + 8, oy, ow, 16, "Default for all", null, false, Theme.inside(c.mx, c.my, x + 8, oy, ow, 16), true);
            Widgets.button(c.g, c.font, x + 12 + ow, oy, ow, 16, "Lock for all", null, false, Theme.inside(c.mx, c.my, x + 12 + ow, oy, ow, 16), true);
            Widgets.button(c.g, c.font, x + 16 + ow * 2, oy, ow, 16, "Unlock", null, false, Theme.inside(c.mx, c.my, x + 16 + ow * 2, oy, ow, 16), st != null);
        }
        Theme.small(c.g, c.font, option != null ? "Default/Lock use your current value." : hideKey != null ? "Enter saves. Hide takes the " + what() + " out of the menu." : "Enter saves, Esc closes.",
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
        if (Theme.inside(c.mx, c.my, btnX(1), by, bw, 16) && MenuEdits.renamed(original, hud)) {
            clickSound();
            MenuEdits.rename(original, "", hud);
            close(c);
            return true;
        }
        if (option != null) {
            int oy = by + 30, ow = (w - 24) / 3;
            if (Theme.inside(c.mx, c.my, x + 8, oy, ow, 16)) { clickSound(); MenuEdits.lockForAll(option, true); return true; }
            if (Theme.inside(c.mx, c.my, x + 12 + ow, oy, ow, 16)) { clickSound(); MenuEdits.lockForAll(option, false); return true; }
            if (Theme.inside(c.mx, c.my, x + 16 + ow * 2, oy, ow, 16) && MenuEdits.lockState(option.id) != null) {
                clickSound();
                MenuEdits.unlockForAll(option);
                return true;
            }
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
        MenuEdits.rename(original, buf.trim(), hud);
        close(c);
    }

    private void close(Ctx c) {
        Widgets.TextBox.focused = null;
        if (onClose != null) onClose.run();
        else c.screen.closePopover();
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
