package vantage.ui.pages;

import vantage.ui.Page;

import java.util.List;

/** The sidebar, top to bottom, in groups. */
public final class Pages {
    // the HUD
    /** The HUD elements, the crosshair and the game tweaks as cards (1.3.4-beta.13). Crosshair opens from its card. */
    public static final Page HUD = new ModsPage();
    public static final Page CROSSHAIR = new CrosshairPage();
    // while you play
    public static final Page COACH = new CoachPage();
    // after the fight
    public static final Page OVERVIEW = new OverviewPage();
    public static final Page PROFILE = new ProfilePage();
    /** Replays, fights, opponents, recordings and the replay settings (Fight Logs before 1.3.4-beta.12). */
    public static final Page FIGHT_LOGS = new FightLogsPage();
    // the mod itself: profiles, look, optimizer, general
    public static final SettingsPage SETTINGS = new SettingsPage();
    /** Mod Mode, and for the owner live control of every client. Only in the sidebar for staff in roles.json. */
    public static final Page STAFF = new StaffPage();

    /** The sidebar section label shown above the page that starts each group. */
    private static final java.util.Map<Page, String> GROUP_LABELS = java.util.Map.of(
            HUD, "HUD", COACH, "PLAY", OVERVIEW, "STATS", SETTINGS, "CLIENT", STAFF, "STAFF");

    private Pages() {}

    public static List<Page> main() {
        if (StaffPage.visible()) return List.of(HUD, COACH, OVERVIEW, PROFILE, FIGHT_LOGS, SETTINGS, STAFF);
        return List.of(HUD, COACH, OVERVIEW, PROFILE, FIGHT_LOGS, SETTINGS);
    }

    /**
     * Pages that open from a card on the HUD page (each HUD element, Nametags, Time & Weather and the rest), for search:
     * the name to show and how to make the page. Performance is left out: it's a Settings tab, searched there.
     */
    public static List<java.util.Map.Entry<String, java.util.function.Supplier<Page>>> cardPages() {
        List<java.util.Map.Entry<String, java.util.function.Supplier<Page>>> out = new java.util.ArrayList<>();
        for (ModsPage.Mod m : ModsPage.mods()) {
            if (m.page == null || "Performance".equals(m.name) || !ModsPage.listed(m)) continue;
            out.add(java.util.Map.entry(m.name, m.page));
        }
        return out;
    }

    /** The group a page ships in (the label above the first page of it), whatever order the owner put the sidebar in. */
    public static String groupOf(Page p) {
        String g = null;
        for (Page x : List.of(HUD, COACH, OVERVIEW, PROFILE, FIGHT_LOGS, SETTINGS, STAFF)) {
            String l = GROUP_LABELS.get(x);
            if (l != null) g = l;
            if (x == p) return g;
        }
        return null;
    }

    public static boolean startsGroup(Page p) { return GROUP_LABELS.containsKey(p); }

    /** The label above this page's group, or null when it doesn't start one. */
    public static String groupLabel(Page p) { return GROUP_LABELS.get(p); }
}
