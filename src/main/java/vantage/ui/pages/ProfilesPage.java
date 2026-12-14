package vantage.ui.pages;

import vantage.config.Profiles;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

/**
 * Profiles (1.3.4-beta.12): each one keeps its own settings and HUD layout. Make one for each way you play,
 * switch between them here or from the sidebar.
 */
public final class ProfilesPage extends Page {
    /** The name typed in the box, for a new profile or a rename. */
    private static String draft = "";

    @Override public String title() { return "Profiles"; }

    @Override public Theme.Icon icon() { return Theme.Icon.PEOPLE; }

    @Override public void build(MenuScreen s, Layout l) {
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Profiles", "each has its own settings and HUD");
        for (String name : Profiles.list()) a.add(new Row(name, s));
        a.end();

        b.card("New or rename");
        b.add(new Widgets.TextBox("profile.name", "Profile name...", () -> draft, t -> draft = t.length() > Profiles.MAX_NAME ? t.substring(0, Profiles.MAX_NAME) : t));
        b.row(new Widgets.Button("New profile", Theme.Icon.PEOPLE, true, () -> {
                    String n = Profiles.create(draft.isBlank() ? "Profile" : draft);
                    draft = "";
                    s.toast("Made " + n + " from your current settings. You're on it now.");
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Rename " + Profiles.active(), Theme.Icon.BRUSH, false, () -> !Profiles.clean(draft).isEmpty(), () -> {
                    String old = Profiles.active();
                    if (Profiles.rename(old, draft)) { draft = ""; s.toast("Renamed."); }
                    else s.toast("That name is taken.");
                    s.requestRebuild();
                }));
        b.add(new Widgets.Note(() -> "A new profile starts as a copy of the one you're on. Changes save to the active profile."));
        l.join(a, b);
    }

    /** A profile: its name, then Use (or Active) and Delete. */
    static final class Row extends Widget {
        final String name;
        final MenuScreen s;

        Row(String name, MenuScreen s) {
            super(24);
            this.name = name;
            this.s = s;
        }

        boolean active() { return name.equals(Profiles.active()); }

        int useX() { return x + w - 6 - 50 - 4 - 50; }

        int delX() { return x + w - 6 - 50; }

        @Override public void render(Ctx c) {
            boolean act = active();
            Theme.card(c.g, x, y, w, h, act ? Theme.alpha(Theme.accent(), 0x26) : over(c) ? Theme.ROW_HOVER : Theme.ROW, act);
            Theme.icon(c.g, Theme.Icon.PEOPLE, x + 7, y + 8, act ? Theme.accentSoft() : Theme.LABEL);
            Theme.text(c.g, c.font, Theme.fit(c.font, name, useX() - x - 26), x + 19, y + 8, act ? 0xFFFFFFFF : Theme.TEXT);
            button(c, useX(), act ? "Active" : "Use", !act);
            button(c, delX(), "Delete", !act && Profiles.list().size() > 1);
        }

        private void button(Ctx c, int bx, String t, boolean enabled) {
            int by = y + 4;
            boolean hot = enabled && Theme.inside(c.mx, c.my, bx, by, 50, 16);
            Theme.card(c.g, bx, by, 50, 16, hot ? Theme.ROW_HOVER : Theme.CONTROL, hot);
            Theme.centered(c.g, c.font, t, bx + 25, by + 4, enabled ? Theme.TEXT : Theme.DIM);
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            int by = y + 4;
            if (!active() && Theme.inside(c.mx, c.my, useX(), by, 50, 16)) {
                clickSound();
                if (Profiles.use(name)) s.toast("Switched to " + name + ".");
                s.requestRebuild();
                return true;
            }
            if (!active() && Theme.inside(c.mx, c.my, delX(), by, 50, 16)) {
                clickSound();
                if (Profiles.delete(name)) s.toast("Deleted " + name + ".");
                s.requestRebuild();
                return true;
            }
            return false;
        }
    }
}
