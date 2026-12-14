package vantage.ui.pages;

import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;

/**
 * Replays (1.3.4-beta.12, Fight Logs and Replay Settings before): your 3D replays, every saved fight, the
 * opponents you've met, your recordings, and the replay settings, as tabs of one page.
 */
public final class FightLogsPage extends Tabbed {
    static final int REPLAYS = 0, FIGHTS = 1, OPPONENTS = 2, RECORDINGS = 3, SETTINGS = 4;

    private static final Page REPLAYS_TAB = new Page() {
        @Override public String title() { return "Replays"; }

        @Override public Theme.Icon icon() { return Theme.Icon.FILM; }

        @Override public boolean showsFights() { return true; }

        @Override public void build(MenuScreen s, Layout l) { CoachPage.replays(s, l); }
    };

    FightLogsPage() {
        super("Replays", Theme.Icon.FILM, new String[]{"Replays", "Fights", "Opponents", "Recordings", "Settings"},
                REPLAYS_TAB, new FightsPage(), new OpponentsPage(), new RecordingsPage(), new ReplayPage());
    }

    /** Opens the page on a tab (from the overview's quick actions). */
    static void open(MenuScreen s, int t) { ((FightLogsPage) Pages.FIGHT_LOGS).openAt(s, t); }
}
