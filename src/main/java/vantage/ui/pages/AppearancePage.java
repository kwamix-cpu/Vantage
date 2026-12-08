package vantage.ui.pages;

import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.hud.Hud;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Colours, menu background and feel. */
public final class AppearancePage extends Page {
    private static boolean confirm;

    @Override public String title() { return "Appearance"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BRUSH; }

    @Override public String subtitle() { return "Accent colour and how menus look"; }

    @Override public void build(MenuScreen s, Layout l) {
        l.card("Look");
        l.add(Widgets.option(Prefs.Appearance.ACCENT));
        l.add(Widgets.option(Prefs.Appearance.BLUR));
        l.add(Widgets.option(Prefs.Appearance.DIM));
        l.add(Widgets.option(Prefs.Appearance.OPACITY));
        l.add(Widgets.option(Prefs.Appearance.ROUNDED));
        l.add(Widgets.option(Prefs.Appearance.RADIUS));
        l.end();

        l.card("Feel");
        l.add(Widgets.option(Prefs.Appearance.SOUNDS));
        l.add(Widgets.option(Prefs.Appearance.ANIMATIONS));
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
        l.add(new Widgets.InfoRow("Vantage", "Fight tracking, HUD, BetterHitReg and replays", () -> vantage.Vantage.VERSION));
        l.add(new Widgets.InfoRow("Made by", "", () -> "KwamiX", () -> Theme.accentSoft()));
        l.end();
    }
}
