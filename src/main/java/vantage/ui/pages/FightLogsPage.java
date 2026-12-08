package vantage.ui.pages;

import vantage.data.Store;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Everything you've logged: your saved fights, and the opponents you've met. */
public final class FightLogsPage extends Page {
    static final int FIGHTS = 0, OPPONENTS = 1;
    private static int tab = FIGHTS;
    private static final Page FIGHTS_TAB = new FightsPage(), OPPONENTS_TAB = new OpponentsPage();

    @Override public String title() { return "Fight Logs"; }

    @Override public Theme.Icon icon() { return Theme.Icon.FILM; }

    @Override public String subtitle() { return (tab == FIGHTS ? FIGHTS_TAB : OPPONENTS_TAB).subtitle(); }

    /** Opens the page on a tab (from the overview's quick actions). */
    static void open(MenuScreen s, int t) {
        tab = t;
        s.open(Pages.FIGHT_LOGS);
    }

    @Override public void build(MenuScreen s, Layout l) {
        String[] tabs = {"Fights (" + Store.fights().size() + ")", "Opponents (" + Store.opponentCount() + ")"};
        l.add(new Widgets.Chips(tabs, () -> tab, i -> { tab = i; s.requestRebuild(); }));
        l.gap(6);
        (tab == FIGHTS ? FIGHTS_TAB : OPPONENTS_TAB).build(s, l);
    }
}
