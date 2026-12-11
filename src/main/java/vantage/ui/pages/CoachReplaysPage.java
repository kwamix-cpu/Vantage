package vantage.ui.pages;

import vantage.coach.CoachMode;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;

/** The coached 3D replays of your recent fights, in the sidebar so they're one click away. */
public final class CoachReplaysPage extends Page {
    @Override public String title() { return "Coach Replays"; }

    @Override public Theme.Icon icon() { return Theme.Icon.PLAY; }

    @Override public String subtitle() { return "Watch your fights back with the coach talking you through them"; }

    @Override public int preferredWidth() { return 880; }

    @Override public int preferredHeight() { return 470; }

    @Override public void build(MenuScreen s, Layout l) {
        CoachPage.replays(s, l, CoachMode.current());
    }
}
