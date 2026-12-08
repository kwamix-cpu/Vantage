package vantage.ui.pages;

import vantage.combat.BetterHitReg;
import vantage.combat.HitReg;
import vantage.config.Prefs;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** BetterHitReg: sends your hits without delay, and shows how many of them the server accepted. */
public final class HitRegPage extends Page {
    @Override public String title() { return "BetterHitReg"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public String subtitle() { return "Faster hit packets and hit-registration stats"; }

    private static String[] session() {
        int judged = HitReg.sOk + HitReg.sFail;
        return new String[]{
                "Registered", HitReg.pct(HitReg.sOk, judged),
                "Ghost hits", String.valueOf(HitReg.sFail),
                "Avg delay", HitReg.sOk == 0 ? "-" : HitReg.sDelayAvg() + " ms",
                "Last delay", HitReg.lastDelay < 0 ? "-" : HitReg.lastDelay + " ms",
                "In cooldown", String.valueOf(HitReg.sCooldown),
                "Hits judged", String.valueOf(judged)};
    }

    private static String[] lastFight() {
        FightRecord f = Store.latest();
        if (f == null) return new String[]{"Registered", "-", "Ghost hits", "-", "Avg delay", "-"};
        int judged = f.regOk + f.regFail;
        return new String[]{
                "Registered", HitReg.pct(f.regOk, judged),
                "Ghost hits", String.valueOf(f.regFail),
                "Avg delay", f.regOk == 0 ? "-" : f.regDelay + " ms",
                "In cooldown", String.valueOf(f.regCooldown),
                "Opponent", f.opponent,
                "When", Theme.ago(f.start)};
    }

    @Override public void build(MenuScreen s, Layout l) {
        l.card("Connection");
        l.add(Widgets.option(Prefs.HitReg.TCP_NODELAY));
        l.add(new Widgets.InfoRow("Status", "Whether it is active on your current connection", BetterHitReg::status,
                BetterHitReg::color));
        l.add(new Widgets.Note(() -> "How it works: Nagle's algorithm holds small packets back for a moment so it can bundle "
                + "them together, and attack packets are tiny. Minecraft already asks for it to be off, but only best effort, "
                + "and proxy or network mods can turn it back on. BetterHitReg turns it off when you join and checks your "
                + "connection every second, so each hit leaves the moment the game sends it. The game still sends attacks "
                + "on its 20-per-second tick, so a click can wait up to 50 ms before it is sent; that part is vanilla."));
        l.end();

        int[] good = {Theme.GOOD, Theme.BAD, Theme.INFO, Theme.INFO, Theme.WARN, Theme.LABEL};
        l.row(new Widgets.StatGrid("This session", HitRegPage::session, good),
                new Widgets.StatGrid("Last fight", HitRegPage::lastFight, good));
        l.gap(6);

        l.card("How it's measured");
        l.add(new Widgets.Note(() -> "A hit counts as registered when the server answers it with the opponent's hurt "
                + "animation. Hits thrown while they were still in their half-second hit cooldown are counted apart, "
                + "because the server ignores those by design."));
        l.add(new Widgets.ActionRow("Reset session stats", "Start counting again from zero", "Reset", false, () -> {
            HitReg.resetSession();
            s.toast("Session hit-registration stats reset.");
        }));
        l.end();
    }
}
