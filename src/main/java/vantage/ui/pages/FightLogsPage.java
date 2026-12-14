package vantage.ui.pages;

import vantage.data.Store;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Everything you've logged: your saved fights, the opponents you've met, and your gameplay recordings. */
public final class FightLogsPage extends Page {
    static final int FIGHTS = 0, OPPONENTS = 1, RECORDINGS = 2, REPLAYS = 3;
    /** The tabs left to right: Fights, Replays, Opponents, Recordings. */
    private static final int[] ORDER = {FIGHTS, REPLAYS, OPPONENTS, RECORDINGS};
    private static int tab = FIGHTS;
    private static final Page FIGHTS_TAB = new FightsPage(), OPPONENTS_TAB = new OpponentsPage(), RECORDINGS_TAB = new RecordingsPage();

    private static Page current() { return tab == FIGHTS ? FIGHTS_TAB : tab == OPPONENTS ? OPPONENTS_TAB : RECORDINGS_TAB; }

    @Override public String title() { return "Fight Logs"; }

    @Override public Theme.Icon icon() { return Theme.Icon.FILM; }

    @Override public String subtitle() {
        return tab == REPLAYS ? "Watch your fights back in 3D, with your metrics, the rounds and the coach's insights" : current().subtitle();
    }

    /** Opens the page on a tab (from the overview's quick actions). */
    static void open(MenuScreen s, int t) {
        tab = t;
        s.open(Pages.FIGHT_LOGS);
    }

    @Override public void build(MenuScreen s, Layout l) {
        int replays = 0;
        for (vantage.data.FightRecord f : Store.fights()) if (f.has3d()) replays++;
        String[] tabs = {"Fights (" + Store.fights().size() + ")", "Replays (" + replays + ")", "Opponents (" + Store.opponentCount() + ")",
                "Recordings (" + vantage.session.SessionFiles.list().size() + ")"};
        l.add(new Widgets.Chips(tabs, () -> java.util.stream.IntStream.range(0, ORDER.length).filter(i -> ORDER[i] == tab).findFirst().orElse(0),
                i -> { tab = ORDER[i]; s.requestRebuild(); }));
        l.gap(6);
        if (tab == REPLAYS) CoachPage.replays(s, l);
        else current().build(s, l);
    }
}
