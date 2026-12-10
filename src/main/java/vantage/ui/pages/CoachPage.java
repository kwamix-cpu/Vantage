package vantage.ui.pages;

import vantage.coach.Coach;
import vantage.coach.CoachMode;
import vantage.config.Prefs;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Live coaching: your gamemode, one habit to focus on, and which prompts show. */
public final class CoachPage extends Page {
    @Override public String title() { return "Coach"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public String subtitle() { return "Live gamesense prompts from what you can see and hear"; }

    @Override public void build(MenuScreen s, Layout l) {
        CoachMode[] modes = CoachMode.values();
        l.card("Gamemode", CoachMode.current().label);
        // a few chips per row so every mode fits at any menu size
        int per = 4;
        for (int start = 0; start < modes.length; start += per) {
            int from = start, n = Math.min(per, modes.length - start);
            String[] names = new String[n];
            for (int i = 0; i < n; i++) names[i] = modes[from + i].label;
            l.add(new Widgets.Chips(names, () -> Prefs.Coach.MODE.i() - from,
                    i -> { Prefs.Coach.MODE.set(from + i); s.requestRebuild(); }));
            l.gap(3);
        }
        CoachMode m = CoachMode.current();
        l.add(new Widgets.Note(() -> m.summary));
        for (String tip : m.tips) l.add(new Widgets.Note(() -> "• " + tip));
        l.end();

        l.card("Focus this session", Coach.focusTally());
        String[] focus = Prefs.Coach.FOCUS_NAMES;
        for (int start = 0; start < focus.length; start += 3) {
            int from = start, n = Math.min(3, focus.length - start);
            String[] names = new String[n];
            System.arraycopy(focus, from, names, 0, n);
            l.add(new Widgets.Chips(names, () -> Prefs.Coach.FOCUS.i() - from,
                    i -> { Prefs.Coach.FOCUS.set(from + i); s.requestRebuild(); }));
            l.gap(3);
        }
        l.add(new Widgets.Note(() -> "Fixing everything at once fixes nothing. Pick one habit: only its prompts show, "
                + "and the panel keeps a tally for this session."));
        l.end();

        l.card("Prompts", "only what you could see or hear");
        l.add(Widgets.option(Prefs.Coach.READS));
        l.add(Widgets.option(Prefs.Coach.ENGAGE));
        l.add(Widgets.option(Prefs.Coach.EDGES));
        l.add(Widgets.option(Prefs.Coach.THIRD));
        l.add(Widgets.option(Prefs.Coach.DISENGAGE));
        l.add(Widgets.option(Prefs.Coach.REVIEW));
        l.add(Widgets.option(Prefs.Coach.SOUND));
        l.end();

        l.card("Thresholds");
        l.add(Widgets.option(Prefs.Coach.LOW_HEALTH));
        l.add(Widgets.option(Prefs.Coach.LOW_ARMOR));
        l.add(Widgets.option(Prefs.Coach.THIRD_RANGE));
        l.end();

        l.card("Fair play");
        l.add(new Widgets.Note(() -> "The coach never reads anything hidden: no inventories, no other players' health. "
                + "It counts heals, pops and pearls you saw them use, players in view or close enough to hear, "
                + "the blocks around you and the tab list, plus your own health, armour and items."));
        l.end();
    }
}
