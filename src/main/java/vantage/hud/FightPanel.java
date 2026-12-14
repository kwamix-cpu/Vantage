package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.combat.FightTracker;
import vantage.combat.HitReg;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.config.IntOption;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;
import vantage.compat.Gfx;

/** The scoreboard-style panel with live stats for the current fight. */
public final class FightPanel extends HudModule {
    private record Row(String label, String value, int color) {}

    static final String[] ROWS = {"Hits", "Reach", "Combo", "Streak", "Crits", "Sprint", "3-Block", "Resets",
            "Interval", "Taken", "Aim", "Miss reach", "Hit reg", "Direction", "Advantage",
            "Momentum", "First hits", "Deflects", "Their resets", "Their crits", "Knockback", "Ping", "Damage", "Sweeps"};
    static final String[] ROW_DESC = {"Hits / swings and accuracy", "Average and best reach of your hits",
            "Hits in a row without being hit", "Hits in a row without missing", "Critical hits and their share",
            "Sprint hits and their share", "Hits from 3 blocks or more", "Jump resets that worked / tried",
            "Average time between your hits", "Hits you took", "Where your hits landed (centre, edge, high, low)",
            "Distance of swings that missed, and how many were out of reach", "Hits the server registered",
            "Whether the opponent is coming at you or backing off", "Who is winning the exchange",
            "Who hit last: you (hit first again), even (slight hit select) or them (hit after their hit)",
            "Exchanges where you landed the first hit", "Sprint hits right after their hit",
            "Your hits they jump reset", "Their hits on you that were crits", "How far your hits push them, on average",
            "Your ping and theirs, from the tab list",
            "Hearts you've dealt (worked out from your weapon, charge and crits against their armour) and hearts you've lost",
            "Sweep hits: charged sword hits from the ground without sprinting or a crit, the weakest knockback"};
    static final boolean[] ROW_DEFAULT = {true, true, true, true, true, true, true, true, true, true, true, true, false, true, true,
            true, false, false, false, false, false, false, true, false};
    public static final String[] LAYOUTS = {"Detailed", "Compact", "Two columns"};
    public static final String[] WHEN = {"During fights", "Fights + 5 s after", "Always"};
    public static final String[] VALUE_COLOURS = {"By stat", "Highlight colour", "White"};

    final IntOption widthOpt = own(new IntOption("hud.panel.width", "Width", "How wide the panel is", 168, 130, 260, 2, v -> v + " px"));
    final BoolOption header = own(new BoolOption("hud.panel.header", "Header", "Opponent name and fight clock at the top", true));
    final ChoiceOption layout = own(new ChoiceOption("hud.panel.layout", "Layout",
            "Detailed: label and value per row. Compact: short labels, tighter rows. Two columns: rows side by side", 0, LAYOUTS));
    final ChoiceOption when = own(new ChoiceOption("hud.panel.when", "Show", "When the panel is on screen", 0, WHEN));
    final IntOption spacing = own(new IntOption("hud.panel.spacing", "Row spacing", "Space between rows", 10, 9, 14, 1, v -> v + " px"));
    final ChoiceOption valueColours = own(new ChoiceOption("hud.panel.colours", "Value colour",
            "By stat: each stat has its own colour (good, warning, bad). Or one colour for all values", 0, VALUE_COLOURS));
    final BoolOption clock = own(new BoolOption("hud.panel.clock", "Fight clock", "The fight timer in the header", true));
    final BoolOption kit = own(new BoolOption("hud.panel.kit", "Gamemode in header", "Show the coach gamemode under the opponent's name", false));
    final BoolOption dividers = own(new BoolOption("hud.panel.dividers", "Row lines", "Faint lines between rows", false));
    final BoolOption[] rows = new BoolOption[ROWS.length];
    private long lastActive;
    private final vantage.ui.Fmt reachFmt = new vantage.ui.Fmt(), missFmt = new vantage.ui.Fmt(), kbFmt = new vantage.ui.Fmt();

    FightPanel() {
        super("panel", "Fight panel", "Live stats for the fight you're in", true, 0, 6, 6, true, 0);
        for (int i = 0; i < ROWS.length; i++) {
            rows[i] = own(new BoolOption("hud.panel.row." + ROWS[i].toLowerCase().replace(' ', '_').replace("-", ""),
                    ROWS[i], ROW_DESC[i], ROW_DEFAULT[i]));
        }
    }

    @Override public Theme.Icon icon() { return Theme.Icon.LIST; }

    private String lastName = "-";

    @Override public boolean active() {
        long now = System.currentTimeMillis();
        if (FightTracker.active()) lastActive = now;
        return switch (when.i()) {
            case 2 -> true;
            case 1 -> FightTracker.active() || now - lastActive < 5000;
            default -> FightTracker.active();
        };
    }

    private boolean compact() { return layout.i() == 1; }

    private boolean twoCols() { return layout.i() == 2; }

    private int sp() { return compact() ? Math.max(9, spacing.i() - 1) : spacing.i(); }

    private static String shortLabel(String l) {
        return switch (l) {
            case "Interval" -> "Gap";
            case "Miss reach" -> "Miss";
            case "Hit reg" -> "Reg";
            case "Momentum" -> "Mom";
            case "First hits" -> "1st";
            case "Deflects" -> "Defl";
            case "Their resets" -> "Their JR";
            case "Their crits" -> "Their crit";
            case "Knockback" -> "KB";
            default -> l;
        };
    }

    private int valueColour(int c) {
        return switch (valueColours.i()) {
            case 1 -> highlight();
            case 2 -> Theme.TEXT;
            default -> c;
        };
    }

    @Override public int width(Font f) { return widthOpt.i(); }

    @Override public int height(Font f) {
        int n = 0;
        for (BoolOption r : rows) if (r.on()) n++;
        int adv = rows[14].on() ? 1 : 0;
        n -= adv;
        int lines = twoCols() ? (n + 1) / 2 : n;
        return (header.on() ? (kit.on() ? 29 : 19) : 4) + (lines + adv) * sp() + 2;
    }

    private List<Row> rows(boolean p) {
        List<Row> out = new ArrayList<>();
        int hits = p ? 8 : FightTracker.hits, swings = p ? 10 : FightTracker.swings;
        int crits = p ? 2 : FightTracker.crits, sprints = p ? 2 : FightTracker.sprints, three = p ? 3 : FightTracker.threeBlock;
        int hl = Theme.mix(highlight(), 0xFFFFFFFF, 0.35f);
        if (rows[0].on()) out.add(new Row("Hits", hits + "/" + swings + " · " + Theme.pct(hits, swings), Theme.HITS));
        if (rows[1].on()) out.add(new Row("Reach", reachFmt.of("%.2f · %.2f", p ? 2.66 : FightTracker.reachAvg(), p ? 2.98 : FightTracker.reachMax), hl));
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
            out.add(new Row("Miss reach", avg == 0 ? "-" : missFmt.of("%.2f · %d over", avg, over), over > 0 ? Theme.WARN : Theme.LABEL));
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
        if (rows[15].on()) {
            int m = p ? 1 : vantage.coach.Coach.moState();
            out.add(new Row("Momentum", m == 1 ? "YOURS" : m == 2 ? "THEIRS" : "EVEN", m == 1 ? Theme.GOOD : m == 2 ? Theme.BAD : Theme.LABEL));
        }
        if (rows[16].on()) {
            int w2 = p ? 3 : vantage.coach.Coach.exchangesWon(), l2 = p ? 1 : vantage.coach.Coach.exchangesLost();
            out.add(new Row("First hits", w2 + l2 == 0 ? "-" : w2 + "/" + (w2 + l2) + " · " + Theme.pct(w2, w2 + l2), w2 >= l2 ? Theme.GOOD : Theme.WARN));
        }
        if (rows[17].on()) out.add(new Row("Deflects", String.valueOf(p ? 2 : vantage.coach.Coach.deflects()), hl));
        if (rows[18].on()) {
            int r2 = p ? 2 : vantage.coach.Coach.oppJumpResets(), c2 = p ? 6 : vantage.coach.Coach.oppResetChances();
            out.add(new Row("Their resets", c2 == 0 ? "-" : r2 + "/" + c2 + " · " + Theme.pct(r2, c2), Theme.accentSoft()));
        }
        if (rows[19].on()) {
            int oc = p ? 1 : vantage.coach.Coach.oppCrits(), tk = p ? 3 : FightTracker.taken;
            out.add(new Row("Their crits", oc + " · " + Theme.pct(oc, tk), oc >= 3 ? Theme.WARN : Theme.LABEL));
        }
        if (rows[20].on()) {
            double kb = p ? 1.8 : vantage.coach.Coach.kbRead();
            out.add(new Row("Knockback", kb < 0 ? "-" : kbFmt.of("%.1f blocks", Math.max(0, kb)), hl));
        }
        if (rows[21].on()) {
            String ping = p ? "12 · 48 ms" : pings();
            out.add(new Row("Ping", ping, Theme.LABEL));
        }
        if (rows[22].on()) {
            double dealt = p ? 14.6 : FightTracker.damageDealt, lost = p ? 9.0 : FightTracker.damageTaken;
            out.add(new Row("Damage", String.format("%.1f · %.1f \u2764", dealt / 2.0, lost / 2.0), dealt >= lost ? Theme.GOOD : Theme.WARN));
        }
        if (rows[23].on()) {
            int sw = p ? 1 : FightTracker.sweeps;
            out.add(new Row("Sweeps", sw + " · " + Theme.pct(sw, hits), Theme.PINK));
        }
        return out;
    }

    private static String pings() {
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            var c = mc.getConnection();
            var t = FightTracker.target();
            if (c == null || mc.player == null) return "-";
            var me = c.getPlayerInfo(mc.player.getUUID());
            var them = t == null ? null : c.getPlayerInfo(t.getUUID());
            return (me == null ? "-" : String.valueOf(me.getLatency())) + " · " + (them == null ? "-" : them.getLatency()) + " ms";
        } catch (Throwable e) {
            return "-";
        }
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        int w = width(f), h = height(f);
        panel(g, w, h, true);
        int y = 4;
        if (header.on()) {
            // Shown "always" or for 5 s after a fight there may be no opponent: keep the last name (1.3.4-beta.3)
            var opp = FightTracker.opponent;
            if (opp != null && opp.name != null) lastName = opp.name;
            String name = p ? "Opponent" : lastName;
            text(g, f, "vs", 6, 5, Theme.DIM);
            text(g, f, Theme.fit(f, name, w - 60), 6 + Theme.width(f, "vs "), 5, Theme.TEXT);
            if (clock.on() && (p || FightTracker.active())) {
                String time = Theme.clock(p ? 4000 : FightTracker.elapsed());
                right(g, f, time, w - 6, 5, Theme.TEXT);
                boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
                Theme.box(g, w - 12 - Theme.width(f, time), 7, 4, 4, blink ? Theme.BAD : Theme.fade(Theme.BAD, 0.35f));
            }
            int line = 16;
            if (kit.on()) {
                text(g, f, Theme.fit(f, vantage.coach.Coach.mode().label, w - 12), 6, 15, Theme.DIM);
                line = 26;
            }
            g.fill(1, line, w - 1, line + 1, Theme.LINE);
            y = line + 4;
        }
        List<Row> rs = rows(p);
        int sp = sp();
        if (twoCols()) {
            int colW = (w - 12) / 2;
            for (int i = 0; i < rs.size(); i++) {
                Row r = rs.get(i);
                int cx = 6 + (i % 2) * (colW + 2), yy = y + (i / 2) * sp;
                String lab = shortLabel(r.label());
                text(g, f, lab, cx, yy, Theme.LABEL);
                right(g, f, Theme.fit(f, r.value(), colW - Theme.width(f, lab) - 6), cx + colW - 2, yy, valueColour(r.color()));
            }
            y += ((rs.size() + 1) / 2) * sp;
        } else {
            for (int i = 0; i < rs.size(); i++) {
                Row r = rs.get(i);
                String lab = compact() ? shortLabel(r.label()) : r.label();
                text(g, f, lab, 6, y, Theme.LABEL);
                right(g, f, Theme.fit(f, r.value(), w - 18 - Theme.width(f, lab)), w - 6, y, valueColour(r.color()));
                if (dividers.on() && i < rs.size() - 1) g.fill(6, y + sp - 2, w - 6, y + sp - 1, Theme.fade(Theme.LINE, 0.5f));
                y += sp;
            }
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
