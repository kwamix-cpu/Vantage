package vantage.ui.pages;

import vantage.ui.Page;

import java.util.List;

/** The sidebar, top to bottom, in groups. */
public final class Pages {
    // the HUD
    /** The HUD elements as cards (the same ones Edit layout moves). */
    public static final Page HUD = new ModsPage();
    public static final Page CROSSHAIR = new CrosshairPage();
    // while you play
    public static final Page COMBAT = new CombatPage();
    public static final Page COACH = new CoachPage();
    public static final Page TWEAKS = new TweaksPage();
    // after the fight
    public static final Page OVERVIEW = new OverviewPage();
    public static final Page PROFILE = new ProfilePage();
    /** Replays, fights, opponents, recordings and the replay settings (Fight Logs before 1.3.4-beta.12). */
    public static final Page FIGHT_LOGS = new FightLogsPage();
    // the mod itself: profiles, look, optimizer, general
    public static final SettingsPage SETTINGS = new SettingsPage();

    /** The sidebar section label shown above the page that starts each group. */
    private static final java.util.Map<Page, String> GROUP_LABELS = java.util.Map.of(
            HUD, "HUD", COMBAT, "PLAY", OVERVIEW, "STATS", SETTINGS, "CLIENT");

    private Pages() {}

    public static List<Page> main() { return List.of(HUD, CROSSHAIR, COMBAT, COACH, TWEAKS, OVERVIEW, PROFILE, FIGHT_LOGS, SETTINGS); }

    public static boolean startsGroup(Page p) { return GROUP_LABELS.containsKey(p); }

    /** The label above this page's group, or null when it doesn't start one. */
    public static String groupLabel(Page p) { return GROUP_LABELS.get(p); }
}
