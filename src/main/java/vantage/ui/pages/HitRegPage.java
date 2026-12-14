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

/** Optimizer (BetterHitReg before 1.3): keeps vanilla's TCP_NODELAY on, and shows how many of them the server accepted. */
public final class HitRegPage extends Page {
    @Override public String title() { return "Optimizer"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public String subtitle() { return "Keeps vanilla's network setting on, and shows which hits registered"; }

    private static String[] session() {
        int judged = HitReg.sOk + HitReg.sFail;
        return new String[]{
                "Registered", HitReg.pct(HitReg.sOk, judged),
                "Ghost hits", String.valueOf(HitReg.sFail),
                "Avg delay", HitReg.sOk == 0 ? "-" : HitReg.sDelayAvg() + " ms",
                "Best delay", HitReg.sBest < 0 ? "-" : HitReg.sBest + " ms",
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
        // two columns: the connection and fairness on the left, the numbers and how they're measured on the right
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Connection");
        a.add(Widgets.option(Prefs.HitReg.TCP_NODELAY));
        a.add(new Widgets.InfoRow("Status", "Whether it is active on your current connection", BetterHitReg::status,
                BetterHitReg::color));
        a.add(new Widgets.InfoRow("Hit timing", "How your hits are being confirmed on this server",
                () -> HitReg.precise() ? "Exact, to the ms" : "By hurt animation",
                () -> HitReg.precise() ? Theme.GOOD : Theme.LABEL));
        a.add(new Widgets.Note(() -> "What it does: vanilla Minecraft already turns Nagle's algorithm off (TCP_NODELAY) on "
                + "your connection, so small packets like attacks aren't held back to be bundled. It only tries once, though, "
                + "and a proxy or network mod can turn it back on. The Optimizer looks at your own socket every second and puts "
                + "vanilla's setting back if it changed. It also marks your game packets as low-delay traffic, so routers "
                + "that support it (QoS) send them ahead of downloads and streams on the same line; others ignore it."));
        a.end();

        a.card("Is it fair? Can it flag an anticheat?");
        a.add(new Widgets.Note(() -> "It does not change anything the server sees or judges. Your packets, their order, "
                + "timing, reach, click speed and hitboxes are all exactly vanilla. It does not resend hits, fake hits, "
                + "delay or speed up the game, or touch the server's hit registration. The game still sends attacks on its "
                + "normal 20-per-second tick."));
        a.add(new Widgets.Note(() -> "TCP_NODELAY is a setting on your own computer's side of the connection, and it's "
                + "the same one the unmodded game uses. The server can't see it, so there's nothing for an anticheat to "
                + "flag, and it gives no advantage over a vanilla player whose connection is working normally."));
        a.add(new Widgets.Note(() -> "The registration stats below only read what the server already sent (its damage "
                + "events, or the opponent's hurt animation) and never send anything."));
        a.add(new Widgets.Note(() -> "Server rules still come first: some servers ban client mods by name or only allow "
                + "approved ones. If a server you play on is strict, check its allowed-mods list, or switch this off. The stats "
                + "and replays keep working without it."));
        a.end();

        int[] good = {Theme.GOOD, Theme.BAD, Theme.INFO, Theme.INFO, Theme.WARN, Theme.LABEL};
        if (l.wide()) {
            // a column is too narrow for both grids side by side, so they stack
            b.add(new Widgets.StatGrid("This session", HitRegPage::session, good));
            b.add(new Widgets.StatGrid("Last fight", HitRegPage::lastFight, good));
        } else {
            b.row(new Widgets.StatGrid("This session", HitRegPage::session, good),
                    new Widgets.StatGrid("Last fight", HitRegPage::lastFight, good));
        }
        b.gap(6);

        b.card("How it's measured");
        b.add(new Widgets.Note(() -> "A hit counts as registered when the server sends back the damage event for it, "
                + "and only if that event says you dealt it, so a teammate hitting the same player doesn't count as yours. "
                + "The delay is timed from the moment your attack was sent to the moment the answer arrived off the network, "
                + "to the millisecond."));
        b.add(new Widgets.Note(() -> "Hits thrown while the opponent will still be in their half-second hit cooldown when "
                + "your attack reaches the server are counted apart, because the server ignores those by design. That's "
                + "worked out from your measured delay, not from the hurt animation on your screen, which shows up a ping late. "
                + "Every hit still waits for the server's answer, so one the server takes anyway counts as registered. "
                + "How long to wait before calling a hit a ghost hit also follows your measured delay, and an answer "
                + "that comes in late (a server lag spike) still turns the ghost hit back into a registered one."));
        b.add(new Widgets.Note(() -> "Servers that send no damage events (some old servers behind a version proxy) fall "
                + "back to watching the opponent's hurt animation, checked every game tick."));
        b.add(new Widgets.ActionRow("Reset session stats", "Start counting again from zero", "Reset", false, () -> {
            HitReg.resetSession();
            s.toast("Session hit-registration stats reset.");
        }));
        l.join(a, b);
    }
}
