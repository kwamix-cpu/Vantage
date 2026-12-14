package vantage.ui.pages;

import vantage.config.Option;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** A small settings page for one HUD-section entry that isn't drawn on the HUD (nametags, chat, hitboxes...). */
final class OptionsPage extends Page {
    private final String title, hint;
    private final Theme.Icon icon;
    private final Option<?>[] options;

    OptionsPage(String title, Theme.Icon icon, String hint, Option<?>... options) {
        this.title = title;
        this.icon = icon;
        this.hint = hint;
        this.options = options;
    }

    @Override public String title() { return title; }

    @Override public Theme.Icon icon() { return icon; }

    @Override public void build(MenuScreen s, Layout l) {
        Layout[] c = l.columns();
        Layout a = c[0];
        a.card(title, hint);
        for (Option<?> o : options) a.add(Widgets.option(o));
        a.end();
        l.join(c);
    }
}
