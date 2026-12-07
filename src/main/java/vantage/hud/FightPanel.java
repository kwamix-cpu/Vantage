package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.combat.FightTracker;
import vantage.combat.HitReg;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;
import vantage.compat.Gfx;

/** The scoreboard-style panel with live stats for the current fight. */
public final class FightPanel extends HudModule {
    private record Row(String label, String value, int color) {}

    static final String[] ROWS = {"Hits", "Reach", "Combo", "Streak", "Crits", "Sprint", "3-Block", "Resets",
            "Interval", "Taken", "Aim", "Miss reach", "Hit reg", "Direction", "Advantage"};
    static final String[] ROW_DESC = {"Hits / swings and accuracy", "Average and best reach of your hits",
            "Hits in a row without being hit", "Hits in a row without missing", "Critical hits and their share",
            "Sprint hits and their share", "Hits from 3 blocks or more", "Jump resets that worked / tried",
            "Average time between your hits", "Hits you took", "Where your hits landed (center, edge, high, low)",
            "Distance of swings that missed, and how many were out of reach", "Hits the server registered (BetterHitReg)",
            "Whether the opponent is coming at you or backing off", "Who is winning the exchange"};

    final IntOption widthOpt = own(new IntOption("hud.panel.width", "Width", "How wide the panel is", 168, 130, 260, 2, v -> v + " px"));
    final BoolOption header = own(new BoolOption("hud.panel.header", "Header", "Opponent name and fight clock at the top", true));
    final BoolOption[] rows = new BoolOption[ROWS.length];

    FightPanel() {
        super("panel", "Fight panel", "Live stats for the fight you're in", true, 0, 6, 6, true, 0);
        for (int i = 0; i < ROWS.length; i++) {
            rows[i] = own(new BoolOption("hud.panel.row." + ROWS[i].toLowerCase().replace(' ', '_').replace("-", ""),
                    ROWS[i], ROW_DESC[i], i != 12));
        }
    }

    @Override public Theme.Icon icon() { return Theme.Icon.LIST; }

    @Override public boolean active() { return FightTracker.active(); }

    @Override public int width(Font f) { return widthOpt.i(); }

    @Override public int height(Font f) {
        int n = 0;
        for (BoolOption r : rows) if (r.on()) n++;
        return (header.on() ? 19 : 4) + n * 10 + 2;
    }

    private List<Row> rows(boolean p) {
        List<Row> out = new ArrayList<>();
        int hits = p ? 8 : FightTracker.hits, swings = p ? 10 : FightTracker.swings;
        int crits = p ? 2 : FightTracker.crits, sprints = p ? 2 : FightTracker.sprints, three = p ? 3 : FightTracker.threeBlock;
        int hl = Theme.mix(highlight(), 0xFFFFFFFF, 0.35f);
        if (rows[0].on()) out.add(new Row("Hits", hits + "/" + swings + " · " + Theme.pct(hits, swings), Theme.HITS));
        if (rows[1].on()) out.add(new Row("Reach", String.format("%.2f · %.2f", p ? 2.66 : FightTracker.reachAvg(), p ? 2.98 : FightTracker.reachMax), hl));
        if (rows[2].on()) out.add(new Row("Combo", (p ? 7 : FightTracker.combo) + " · best " + (p ? 7 : FightTracker.bestCombo), hl));
        if (rows[3].on()) out.add(new Row("Streak", (p ? 7 : FightTracker.streak) + " · best " + (p ? 7 : FightTracker.bestStreak), hl));
        if (rows[4].on()) out.add(new Row("Crits", crits + " · " + Theme.pct(crits, hits), Theme.PINK));
        if (rows[5].on()) out.add(new Row("Sprint", sprints + " · " + Theme.pct(sprints, hits), Theme.PINK));
        if (rows[6].on()) out.add(new Row("3-Block", three + " · " + Theme.pct(three, hits), Theme.PINK));
        if (rows[7].on()) {
            int ok = p ? 1 : FightTracker.resetsOk, tried = p ? 1 : FightTracker.resetsTried;
            String text = ok + "/" + tried + " · " + Theme.pct(ok, tried);
            int color = tried == 0 ? Theme.LABEL : Theme.GOOD;
            // the last attempt's timing for a few seconds: "+42 ms", red when early or late
            vantage.combat.JumpResets.Attempt last = p ? new vantage.combat.JumpResets.Attempt(42, vantage.combat.JumpResets.Result.OK) : HudEvents.lastReset;
            if (last != null && (p || System.currentTimeMillis() - HudEvents.lastResetAt < 3000)) {
                text += " · " + (last.deltaMs() > 0 ? "+" : "") + last.deltaMs() + "ms";
                if (last.result() != vantage.combat.JumpResets.Result.OK) color = Theme.BAD;
            }
            out.add(new Row("Resets", text, color));
        }
        if (rows[8].on()) {
            int iv = p ? 501 : FightTracker.intervalAvg();
            out.add(new Row("Interval", iv == 0 ? "-" : iv + " ms", hl));
        }
        if (rows[9].on()) out.add(new Row("Taken", String.valueOf(p ? 0 : FightTracker.taken), Theme.TEXT));
        if (rows[10].on()) {
            int[] a = p ? new int[]{5, 1, 1, 1} : FightTracker.aim;
            out.add(new Row("Aim", "C" + a[0] + " E" + a[1] + " H" + a[2] + " L" + a[3], hl));
        }
        if (rows[11].on()) {
            double avg = p ? 3.12 : FightTracker.missReachAvg();
            int over = p ? 1 : FightTracker.overReach;
            out.add(new Row("Miss reach", avg == 0 ? "-" : String.format("%.2f · %d over", avg, over), over > 0 ? Theme.WARN : Theme.LABEL));
        }
        if (rows[12].on()) {
            int ok = p ? 9 : HitReg.ok, tried = p ? 10 : HitReg.ok + HitReg.fail, d = p ? 84 : HitReg.delayAvg();
            int col = tried == 0 ? Theme.LABEL : ok * 10 >= tried * 9 ? Theme.GOOD : ok * 10 >= tried * 7 ? Theme.WARN : Theme.BAD;
            out.add(new Row("Hit reg", tried == 0 ? "-" : ok + "/" + tried + " · " + Theme.pct(ok, tried) + (d > 0 ? " · " + d + "ms" : ""), col));
        }
        if (rows[13].on()) {
            FightTracker.Direction d = p ? FightTracker.Direction.FORWARD : FightTracker.direction;
            out.add(new Row("Them", DirectionLight.word(d), DirectionLight.color(d)));
        }
        return out;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        int w = width(f), h = height(f);
        panel(g, w, h, true);
        int y = 4;
        if (header.on()) {
            String name = p ? "Opponent" : FightTracker.opponent.name;
            text(g, f, "vs", 6, 5, Theme.DIM);
            text(g, f, Theme.fit(f, name, w - 60), 6 + f.width("vs "), 5, Theme.TEXT);
            String time = Theme.clock(p ? 4000 : FightTracker.elapsed());
            right(g, f, time, w - 6, 5, Theme.TEXT);
            boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
            Theme.box(g, w - 12 - f.width(time), 7, 4, 4, blink ? Theme.BAD : Theme.fade(Theme.BAD, 0.35f));
            g.fill(1, 16, w - 1, 17, Theme.LINE);
            y = 20;
        }
        for (Row r : rows(p)) {
            text(g, f, r.label(), 6, y, Theme.LABEL);
            right(g, f, Theme.fit(f, r.value(), w - 60), w - 6, y, r.color());
            y += 10;
        }
        if (rows[14].on()) {
            double adv = p ? 0.6 : FightTracker.advantage();
            String who = adv > 0.05 ? "YOU" : adv < -0.05 ? "THEM" : "EVEN";
            int whoColor = adv > 0.05 ? Theme.GOOD : adv < -0.05 ? Theme.BAD : Theme.LABEL;
            text(g, f, "Advantage", 6, y, Theme.LABEL);
            int barW = 40, bx = w - 6 - barW;
            right(g, f, who, bx - 6, y, whoColor);
            g.fill(bx, y + 3, bx + barW, y + 5, Theme.OFF);
            int mid = bx + barW / 2, len = (int) Math.round(Math.abs(adv) * barW / 2.0);
            if (adv > 0) g.fill(mid, y + 3, mid + len, y + 5, Theme.GOOD);
            else if (adv < 0) g.fill(mid - len, y + 3, mid, y + 5, Theme.BAD);
            g.fill(mid, y + 2, mid + 1, y + 6, Theme.TEXT);
        }
    }
}
