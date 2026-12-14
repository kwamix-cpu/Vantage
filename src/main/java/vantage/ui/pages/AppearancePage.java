package vantage.ui.pages;

import vantage.config.Prefs;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Colours, how the menus look, and how they feel. */
public final class AppearancePage extends Page {
    @Override public String title() { return "Appearance"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BRUSH; }

    @Override public String subtitle() { return "Accent colour and how menus look"; }

    @Override public void build(MenuScreen s, Layout l) {
        // two columns: colour and menu style on the left, what's behind the menu and its feel on the right
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Colour");
        a.add(Widgets.option(Prefs.Appearance.ACCENT));
        a.end();

        a.card("Menu style");
        a.add(Widgets.option(Prefs.Appearance.MENU_SCALE));
        a.add(Widgets.option(Prefs.Appearance.OPACITY));
        a.add(Widgets.option(Prefs.Appearance.ROUNDED));
        a.add(Widgets.option(Prefs.Appearance.RADIUS));
        a.end();

        b.card("Behind the menu");
        b.add(Widgets.option(Prefs.Appearance.BLUR));
        b.add(Widgets.option(Prefs.Appearance.DIM));
        b.end();

        b.card("Main menu");
        b.add(Widgets.option(Prefs.Appearance.TITLE_MENU));
        b.end();

        b.card("Feel");
        b.add(Widgets.option(Prefs.Appearance.SOUNDS));
        b.add(Widgets.option(Prefs.Appearance.ANIMATIONS));
        l.join(a, b);
    }
}
