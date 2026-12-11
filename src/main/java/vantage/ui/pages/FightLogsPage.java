package vantage.ui.pages;

import vantage.data.Store;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Everything you've logged: your saved fights, the opponents you've met, and your gameplay recordings. */
public final class FightLogsPage extends Page {
    static final int FIGHTS = 0, OPPONENTS = 1, RECORDINGS = 2;
    private static int tab = FIGHTS;
    private static final Page FIGHTS_TAB = new FightsPage(), OPPONENTS_TAB = new OpponentsPage(), RECORDINGS_TAB = new RecordingsPage();

    private static Page current() { return tab == FIGHTS ? FIGHTS_TAB : tab == OPPONENTS ? OPPONENTS_TAB : RECORDINGS_TAB; }

    @Override public String title() { return "Fight Logs"; }

    @Override public Theme.Icon icon() { return Theme.Icon.FILM; }

    /** Wide like Coach, Crosshair and Profile, so fights and opponents sit two to a row. */
    @Override public int preferredWidth() { return 880; }

    @Override public int preferredHeight() { return 470; }

    @Override public String subtitle() { return current().subtitle(); }

    /** Opens the page on a tab (from the overview's quick actions). */
    static void open(MenuScreen s, int t) {
        tab = t;
        s.open(Pages.FIGHT_LOGS);
    }

    @Override public void build(MenuScreen s, Layout l) {
        String[] tabs = {"Fights (" + Store.fights().size() + ")", "Opponents (" + Store.opponentCount() + ")",
                "Recordings (" + vantage.session.SessionFiles.list().size() + ")"};
        l.add(new Widgets.Chips(tabs, () -> tab, i -> { tab = i; s.requestRebuild(); }));
        l.gap(6);
        current().build(s, l);
    }
}
