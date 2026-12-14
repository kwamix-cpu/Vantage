package vantage.ui.pages;

import vantage.ui.Theme;

/** Settings (1.3.4-beta.12): profiles, how Vantage looks, the Optimizer and the rest, as tabs of one page. */
public final class SettingsPage extends Tabbed {
    static final int PROFILES = 0, LOOK = 1, OPTIMIZER = 2, GENERAL = 3;

    SettingsPage() {
        super("Settings", Theme.Icon.GEAR, new String[]{"Profiles", "Look", "Optimizer", "General"},
                new ProfilesPage(), new AppearancePage(), new HitRegPage(), new GeneralPage());
    }

    /** This page on a tab. */
    public SettingsPage at(int t) {
        selectTab(t);
        return this;
    }
}
