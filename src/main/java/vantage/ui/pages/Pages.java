package vantage.ui.pages;

import vantage.ui.Page;

import java.util.List;
import java.util.Set;

/** The sidebar, top to bottom, in groups. */
public final class Pages {
    public static final Page OVERVIEW = new OverviewPage();
    // while you play
    public static final Page HUD = new HudPage();
    public static final Page COMBAT = new CombatPage();
    public static final Page HITREG = new HitRegPage();
    // after the fight
    public static final Page FIGHT_LOGS = new FightLogsPage();
    public static final Page REPLAY = new ReplayPage();
    // the mod itself
    public static final Page APPEARANCE = new AppearancePage();
    public static final Page GENERAL = new GeneralPage();

    /** The pages that start a new group in the sidebar (a small gap and a line above them). */
    private static final Set<Page> GROUP_STARTS = Set.of(HUD, FIGHT_LOGS, APPEARANCE);

    private Pages() {}

    public static List<Page> main() { return List.of(OVERVIEW, HUD, COMBAT, HITREG, FIGHT_LOGS, REPLAY, APPEARANCE, GENERAL); }

    public static boolean startsGroup(Page p) { return GROUP_STARTS.contains(p); }
}
