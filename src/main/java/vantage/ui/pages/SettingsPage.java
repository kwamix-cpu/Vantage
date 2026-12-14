package vantage.ui.pages;

import vantage.ui.Theme;

/** Settings (1.3.4-beta.12): profiles, fight tracking (beta.13), how Vantage looks, the Optimizer and the rest, as tabs of one page. */
public final class SettingsPage extends Tabbed {
    public static final int PROFILES = 0, COMBAT = 1, LOOK = 2, OPTIMIZER = 3, GENERAL = 4;

    SettingsPage() {
        super("Settings", Theme.Icon.GEAR, new String[]{"Profiles", "Combat", "Look", "Optimizer", "General"},
                new ProfilesPage(), new CombatPage(), new AppearancePage(), new HitRegPage(), new GeneralPage());
    }

    /** This page on a tab. */
    public SettingsPage at(int t) {
        selectTab(t);
        return this;
    }
}
