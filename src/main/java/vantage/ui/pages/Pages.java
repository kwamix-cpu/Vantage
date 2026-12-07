package vantage.ui.pages;

import vantage.ui.Page;

import java.util.List;

/** The sidebar, top to bottom. */
public final class Pages {
    public static final Page OVERVIEW = new OverviewPage();
    public static final Page HUD = new HudPage();
    public static final Page COMBAT = new CombatPage();
    public static final Page FIGHTS = new FightsPage();
    public static final Page OPPONENTS = new OpponentsPage();
    public static final Page REPLAY = new ReplayPage();
    public static final Page HITREG = new HitRegPage();
    public static final Page APPEARANCE = new AppearancePage();

    private Pages() {}

    public static List<Page> main() { return List.of(OVERVIEW, HUD, COMBAT, FIGHTS, OPPONENTS, REPLAY, HITREG, APPEARANCE); }
}
