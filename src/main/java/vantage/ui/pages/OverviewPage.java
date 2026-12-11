package vantage.ui.pages;

import net.minecraft.client.Minecraft;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.hud.HudEditorScreen;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;
import vantage.compat.Mc;

/** At a glance: how you're doing, your last fight, and the things you do most. */
public final class OverviewPage extends Page {
    @Override public String title() { return "Overview"; }

    @Override public Theme.Icon icon() { return Theme.Icon.HOME; }

    @Override public String subtitle() { return "Your fights at a glance"; }

    static String[] stats(boolean session) {
        int n = 0, hits = 0, swings = 0, best = 0, three = 0, resetsOk = 0, resetsTried = 0;
        double reachW = 0;
        for (FightRecord f : Store.fights()) {
            if (session && f.start < Store.SESSION_START) continue;
            n++;
            hits += f.hitsDealt;
            swings += f.swings;
            reachW += f.reachAvg * f.hitsDealt;
            best = Math.max(best, f.bestCombo);
            three += f.threeBlock;
            resetsOk += f.resetsOk;
            resetsTried += f.resetsTried;
        }
        int[] r = Store.record(session);
        return new String[]{
                "Fights", String.valueOf(n),
                "Record", r[0] + "W " + r[1] + "L",
                "Accuracy", Theme.pct(hits, swings),
                "Reach", hits == 0 ? "-" : String.format("%.2f", reachW / hits),
                "Best combo", String.valueOf(best),
                "Resets", Theme.pct(resetsOk, resetsTried)};
    }

    @Override public void build(MenuScreen s, Layout l) {
        int[] colors = {0, Theme.TEXT, Theme.GOOD, 0, Theme.WARN, Theme.GOOD};
        l.row(new Widgets.StatGrid("This session", () -> stats(true), colors),
                new Widgets.StatGrid("All time", () -> stats(false), colors));
        l.gap(6);

        FightRecord last = Store.latest();
        l.card("Last fight", last == null ? null : Theme.ago(last.start));
        if (last == null) {
            l.add(new Widgets.Note(() -> "No fights yet. Hit a player to start one; it's recorded automatically."));
        } else {
            l.add(new FightsPage.FightRow(last, s, false));
            l.row(new Widgets.Button("Coach replay", Theme.Icon.BULB, true, () -> FightsPage.watchCoached(s, last)),
                    new Widgets.Button("Watch in 3D", Theme.Icon.PLAY, false, () -> FightsPage.watch3d(s, last)),
                    new Widgets.Button("Copy link", Theme.Icon.PAGE, false, () -> FightsPage.page(s, last)));
        }
        l.end();

        l.card("Quick actions");
        l.add(new Widgets.ActionRow("Edit HUD layout", "Move and resize everything on screen", "Edit", true,
                () -> Mc.setScreen(new HudEditorScreen(s))));
        l.add(new Widgets.ActionRow("Coach replays", "Your fights replayed with the coach talking you through them", "Open", false, () -> s.open(Pages.COACH_REPLAYS)));
        l.add(new Widgets.ActionRow("All fights", Store.fights().size() + " saved", "Open", false, () -> FightLogsPage.open(s, FightLogsPage.FIGHTS)));
        l.add(new Widgets.ActionRow("Opponents", Store.opponentCount() + " in your notebook", "Open", false, () -> FightLogsPage.open(s, FightLogsPage.OPPONENTS)));
        l.end();
    }
}
