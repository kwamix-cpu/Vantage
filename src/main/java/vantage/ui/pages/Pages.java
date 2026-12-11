package vantage.ui.pages;

import vantage.ui.Page;

import java.util.List;

/** The sidebar, top to bottom, in groups. */
public final class Pages {
    public static final Page OVERVIEW = new OverviewPage();
    // while you play
    public static final Page HUD = new HudPage();
    public static final Page CROSSHAIR = new CrosshairPage();
    public static final Page COMBAT = new CombatPage();
    public static final Page HITREG = new HitRegPage();
    public static final Page COACH = new CoachPage();
    public static final Page COACH_REPLAYS = new CoachReplaysPage();
    public static final Page TWEAKS = new TweaksPage();
    // after the fight
    public static final Page PROFILE = new ProfilePage();
    public static final Page FIGHT_LOGS = new FightLogsPage();
    public static final Page REPLAY = new ReplayPage();
    // the mod itself
    public static final Page APPEARANCE = new AppearancePage();
    public static final Page GENERAL = new GeneralPage();

    /** The sidebar section label shown above the page that starts each group. */
    private static final java.util.Map<Page, String> GROUP_LABELS = java.util.Map.of(
            OVERVIEW, "HOME", HUD, "PLAY", PROFILE, "STATS", HITREG, "MOD");

    private Pages() {}

    public static List<Page> main() { return List.of(OVERVIEW, HUD, CROSSHAIR, COMBAT, TWEAKS, COACH, COACH_REPLAYS, PROFILE, FIGHT_LOGS, REPLAY, HITREG, APPEARANCE, GENERAL); }

    public static boolean startsGroup(Page p) { return GROUP_LABELS.containsKey(p); }

    /** The label above this page's group, or null when it doesn't start one. */
    public static String groupLabel(Page p) { return GROUP_LABELS.get(p); }
}
