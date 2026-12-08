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
        l.card("Colour");
        l.add(Widgets.option(Prefs.Appearance.ACCENT));
        l.end();

        l.card("Menu style");
        l.add(Widgets.option(Prefs.Appearance.MENU_SCALE));
        l.add(Widgets.option(Prefs.Appearance.OPACITY));
        l.add(Widgets.option(Prefs.Appearance.ROUNDED));
        l.add(Widgets.option(Prefs.Appearance.RADIUS));
        l.end();

        l.card("Behind the menu");
        l.add(Widgets.option(Prefs.Appearance.BLUR));
        l.add(Widgets.option(Prefs.Appearance.DIM));
        l.end();

        l.card("Feel");
        l.add(Widgets.option(Prefs.Appearance.SOUNDS));
        l.add(Widgets.option(Prefs.Appearance.ANIMATIONS));
        l.end();
    }
}
