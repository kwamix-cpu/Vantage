package vantage.ui.pages;

import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.hud.Hud;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Sharing, resetting settings, and about Vantage. */
public final class GeneralPage extends Page {
    private static boolean confirm;

    @Override public String title() { return "General"; }

    @Override public Theme.Icon icon() { return Theme.Icon.GEAR; }

    @Override public String subtitle() { return "Sharing, reset and about"; }

    @Override public void build(MenuScreen s, Layout l) {
        l.card("Sharing");
        l.add(Widgets.option(Prefs.Share.PAGE_URL));
        l.end();

        l.card("Reset");
        l.add(new Widgets.ActionRow("Reset every setting", "Puts every option and the HUD layout back to default. Fights and opponents are kept.",
                confirm ? "Sure?" : "Reset", false, () -> {
            if (!confirm) { confirm = true; s.requestRebuild(); return; }
            confirm = false;
            Settings.resetAll("");
            Hud.resetAllLayouts();
            s.toast("Every setting is back to default.");
            s.requestRebuild();
        }));
        l.end();

        l.card("About");
        l.add(new Widgets.InfoRow("Vantage", "Fight tracking, HUD, connection check and replays", () -> vantage.Vantage.VERSION));
        l.add(new Widgets.InfoRow("Made by", "", () -> "KwamiX", () -> Theme.accentSoft()));
        l.end();
    }
}
