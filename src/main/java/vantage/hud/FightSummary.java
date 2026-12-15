package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.config.ChoiceOption;
import vantage.config.IntOption;
import vantage.data.FightRecord;
import vantage.ui.Theme;
import vantage.compat.Gfx;

/** The result card shown when a fight ends. */
public final class FightSummary extends HudModule {
    static final int W = 246;
    final IntOption duration = own(new IntOption("hud.summary.duration", "Shown for", "How long the card stays", 7000, 2000, 20000, 500, v -> String.format("%.1f s", v / 1000.0)));
    final ChoiceOption size = own(new ChoiceOption("hud.summary.rows", "Detail", "How many stats the card shows", 1, "Compact", "Full"));
    private FightRecord demo;

    FightSummary() {
        super("summary", "Fight summary", "A card with the result and key stats when a fight ends", true, 1, 0, 34, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.PAGE; }

    /** Space between a label and its value, and the column insets used in draw(). */
    private static final int GAP = 6, PAD_L = 2, PAD_R = 6;

    /** Wide enough that no label touches its value, for whatever the values are. */
    @Override public int width(Font f) {
        int w = W;
        if (HudEvents.summary != null) w = Math.max(w, fit(f, cellsOf(HudEvents.summary)));
        return Math.max(w, fit(f, cellsOf(demo())));
    }

    private static int fit(Font f, String[][] cells) {
        int total = 12;
        for (int c : colWidths(f, cells)) total += c;
        return total;
    }

    /** Each column's width: its widest label plus value, plus the gap and insets. */
    private static int[] colWidths(Font f, String[][] cells) {
        int[] cw = new int[3];
        for (String[] row : cells)
            for (int cc = 0; cc < 3; cc++)
                cw[cc] = Math.max(cw[cc], PAD_L + Theme.width(f, row[cc * 2]) + GAP + Theme.width(f, row[cc * 2 + 1]) + PAD_R);
        return cw;
    }

    /** A finished fight's cells don't change, so they're made once per fight (and once for the sample). */
    private FightRecord cellsFor, demoCellsFor;
    private String[][] cellsCache, demoCells;

    private String[][] cellsOf(FightRecord r) {
        if (r == demo) {
            if (demoCellsFor != r) { demoCells = cells(r); demoCellsFor = r; }
            return demoCells;
        }
        if (r != cellsFor) { cellsCache = cells(r); cellsFor = r; }
        return cellsCache;
    }

    private static String[][] cells(FightRecord r) {
        int acc = r.accuracy();
        return new String[][] {
                {"Acc", acc < 0 ? "-" : acc + "%", "Reach", String.format("%.2f", r.reachAvg), "Combo", String.valueOf(r.bestCombo)},
                {"Crits", String.valueOf(r.crits), "3-Block", String.valueOf(r.threeBlock), "Taken", String.valueOf(r.taken)},
                {"Resets", r.resetsOk + "/" + r.resetsTried, "Interval", r.intervalAvg == 0 ? "-" : r.intervalAvg + " ms",
                        "Miss", r.missReachAvg == 0 ? "-" : String.format("%.2f", r.missReachAvg)},
                {"Sprint", String.valueOf(r.sprints), "Dmg", r.dmgHits == 0 ? "-" : String.format("%.0f/%.0f", r.damageDealt / 2.0, r.damageTaken / 2.0),
                        "Reg", Theme.pct(r.regOk, r.regOk + r.regFail)}};
    }

    /** "+15 TR", "+15 TR, Promotion series 1-0" (or "Placement 3/10", "Placed LT3") for the fight's kit, or "". */
    private static String rrText(FightRecord r, boolean preview) {
        if (preview) return "+15 TR";
        try {
            vantage.coach.CoachMode kit = vantage.coach.Profile.kitOf(r);
            if (kit == null) return "";
            if (vantage.coach.Profile.freeHit(r)) return "Free hit, not ranked";
            if (r.result != FightRecord.WIN && r.result != FightRecord.LOSS) return "Not ranked";
            vantage.coach.Rank.Change c = vantage.coach.Rank.changeFor(r.start, kit);
            if (c == null) return "";
            if (c.move == 2 || c.placement > 0) return vantage.coach.Rank.changeText(c);
            return vantage.coach.Rank.changeText(c) + (c.move == 1 ? " \u25b2" : c.move == -1 ? " \u25bc" : "");
        } catch (Throwable t) {
            return "";
        }
    }

    @Override public int height(Font f) { return size.i() == 0 ? 52 : 78; }

    @Override public boolean active() {
        long age = System.currentTimeMillis() - HudEvents.summaryAt;
        return HudEvents.summary != null && age >= 0 && age <= duration.i();
    }

    private FightRecord demo() {
        if (demo == null) {
            FightRecord r = new FightRecord();
            r.opponent = "Opponent";
            r.result = FightRecord.WIN;
            r.durationMs = 11000;
            r.hitsDealt = 16; r.swings = 20; r.reachAvg = 2.66; r.reachMax = 2.98;
            r.crits = 4; r.threeBlock = 6; r.sprints = 4; r.bestCombo = 14; r.taken = 1;
            r.resetsOk = 1; r.resetsTried = 1; r.intervalAvg = 512; r.missReachAvg = 3.08; r.overReach = 1;
            r.regOk = 15; r.regFail = 1;
            r.dmgHits = 16; r.damageDealt = 31; r.damageTaken = 4;
            demo = r;
        }
        return demo;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        FightRecord r = p ? demo() : HudEvents.summary;
        if (r == null) return;
        float a = 1f;
        if (!p) {
            long age = System.currentTimeMillis() - HudEvents.summaryAt, total = duration.i();
            a = age < 200 ? age / 200f : age > total - 500 ? (total - age) / 500f : 1f;
            if (a < 0.05f) return;
        }
        int w = width(f), h = height(f);
        if (background.on()) {
            Theme.box(g, 0, 0, w, h, Theme.fade(Theme.alpha(0x14171E, Math.round(opacity.i() * 2.55f)), a));
            shine(g, 0, 0, w, h, a * opacity.i() / 100f);
        }
        Theme.topEdge(g, 0, 0, w, h, 2, Theme.fade(r.resultColor(), a));
        String res = r.resultText();
        text(g, f, res, 8, 7, Theme.fade(r.resultColor(), a));
        int nx = 8 + Theme.width(f, res) + 5;
        text(g, f, "vs", nx, 7, Theme.fade(Theme.DIM, a));
        text(g, f, r.opponent, nx + Theme.width(f, "vs "), 7, Theme.fade(Theme.TEXT, a));
        String clock = Theme.clock(r.durationMs);
        right(g, f, clock, w - 8, 7, Theme.fade(Theme.DIM, a));
        // the rank points this fight gave or took (1.3.5)
        String rrs = rrText(r, p);
        if (!rrs.isEmpty()) {
            int rc = rrs.startsWith("+") ? Theme.GOOD : rrs.startsWith("-") ? Theme.BAD : Theme.DIM;
            right(g, f, rrs, w - 8 - Theme.width(f, clock) - 8, 7, Theme.fade(rc, a));
        }
        g.fill(1, 19, w - 1, 20, Theme.fade(Theme.LINE, a));

        String[][] cells = cellsOf(r);
        int[][] colors = {
                {Theme.GOOD, Theme.TEXT, highlight()},
                {Theme.TEXT, Theme.WARN, Theme.TEXT},
                {Theme.GOOD, Theme.TEXT, r.overReach > 0 ? Theme.WARN : Theme.TEXT},
                {Theme.TEXT, Theme.TEXT, Theme.TEXT}};
        int rowsShown = size.i() == 0 ? 2 : 4;
        // Columns share out the spare width evenly, but never get narrower than their content
        int[] cw = colWidths(f, cells);
        int spare = Math.max(0, w - fit(f, cells));
        int[] colX = new int[4];
        colX[0] = 6;
        for (int cc = 0; cc < 3; cc++) colX[cc + 1] = colX[cc] + cw[cc] + spare / 3 + (cc < spare % 3 ? 1 : 0);
        for (int rr = 0; rr < rowsShown; rr++) {
            int yy = 25 + rr * 13;
            for (int cc = 0; cc < 3; cc++) {
                text(g, f, cells[rr][cc * 2], colX[cc] + PAD_L, yy, Theme.fade(Theme.LABEL, a));
                right(g, f, cells[rr][cc * 2 + 1], colX[cc + 1] - PAD_R, yy, Theme.fade(colors[rr][cc], a));
            }
        }
        for (int cc = 1; cc < 3; cc++) {
            int dx = colX[cc] - 2;
            g.fill(dx, 24, dx + 1, h - 5, Theme.fade(Theme.LINE, a));
        }
    }
}
