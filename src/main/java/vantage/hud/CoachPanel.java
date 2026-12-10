package vantage.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.world.entity.player.Player;
import vantage.coach.Coach;
import vantage.coach.CoachMode;
import vantage.combat.FightTracker;
import vantage.compat.Gfx;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.config.Prefs;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;

/**
 * Live coaching, in its own panel: prompts about what you've just seen (heals, pearls, totem pops, mace
 * drops), warnings (edges, void, third players, when to back off), and what each side has used.
 */
public final class CoachPanel extends HudModule {
    final IntOption widthOpt = own(new IntOption("hud.coach.width", "Width", "How wide the panel is", 200, 150, 320, 2, v -> v + " px"));
    final BoolOption resources = own(new BoolOption("hud.coach.resources", "Resource rows",
            "What you've seen the opponent use this fight, and what you have left", true));
    final BoolOption idle = own(new BoolOption("hud.coach.idle", "Show between fights",
            "Keep the panel up with your mode and tally when no one is near", false));

    private record Line(String text, int color, float alpha, boolean prompt, boolean first) {}

    CoachPanel() {
        super("coach", "Coach", "Live gamesense prompts: reads, warnings, and why you lost", true, 5, -6, 0, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public boolean active() { return idle.on() || Coach.busy(); }

    @Override public int width(Font f) { return widthOpt.i(); }

    private List<Line> lines(Font f, boolean p) {
        List<Line> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        int textW = width(f) - 16;
        List<Coach.Prompt> prompts = p ? Coach.demoPrompts() : Coach.prompts();
        for (Coach.Prompt pr : prompts) {
            float a = p ? 1 : pr.alpha(now);
            if (a <= 0.02f) continue;
            List<String> wrapped = Theme.wrap(f, pr.text(), textW);
            for (int i = 0; i < wrapped.size() && i < 3; i++) out.add(new Line(wrapped.get(i), pr.color(), a, true, i == 0));
        }
        if (!resources.on()) return out;
        CoachMode m = Coach.mode();
        boolean fight = p || FightTracker.active();
        if (fight && m == CoachMode.SWORD) swordRows(out, p);
        if (fight) {
            Player opp = p ? null : FightTracker.target();
            Coach.Reads r = p ? demoReads() : Coach.reads(opp);
            if (m.heals()) out.add(row("Their heals", r == null ? "none seen" : heals(r.fGaps, r.fPots, r.fSplashes, m)));
            if (m.has(CoachMode.Flag.TOTEM)) out.add(row("Their pops", r == null ? "0" : String.valueOf(r.fPops)));
            if (m.has(CoachMode.Flag.PEARL)) {
                String pearl = r == null || r.lastPearlAt == 0 ? "not seen"
                        : (now - r.lastPearlAt) / 1000 + " s ago" + (r.fPearls > 1 ? " · " + r.fPearls + " used" : "");
                out.add(row("Their pearl", pearl));
            }
        }
        StringBuilder mine = new StringBuilder();
        int gaps = p ? 6 : Coach.myGaps, pots = p ? 0 : Coach.myPots, splash = p ? 0 : Coach.mySplashes;
        if (m.has(CoachMode.Flag.GAP)) mine.append(gaps).append(" gap");
        if (m.has(CoachMode.Flag.SPLASH)) append(mine, splash + " pot");
        else if (m.has(CoachMode.Flag.DRINK) && pots > 0) append(mine, pots + " drink");
        if (m.has(CoachMode.Flag.TOTEM)) append(mine, (p ? 3 : Coach.myTotems) + " totem");
        if (m.has(CoachMode.Flag.PEARL)) append(mine, (p ? 8 : Coach.myPearls) + " pearl");
        int armor = p ? 82 : Coach.myArmorPct;
        if (armor >= 0) append(mine, "armour " + armor + "%");
        if (mine.length() > 0) out.add(new Line("You|" + mine, armor >= 0 && armor < Prefs.Coach.LOW_ARMOR.i() ? Theme.WARN : Theme.TEXT, 1, false, false));
        int allies = p ? 0 : Coach.allies;
        if (allies > 0) out.add(row("Teammates near", String.valueOf(allies)));
        String tally = Coach.focusTally();
        if (tally != null) out.add(new Line("Session|" + tally, highlight() == 0 ? Theme.accent() : highlight(), 1, false, false));
        return out;
    }

    /** Your mechanics this fight: spacing, reach, crits, jump resets, momentum. */
    private static void swordRows(List<Line> out, boolean p) {
        double sp = p ? 2.9 : Coach.spacing;
        int pct = p ? 64 : Coach.spacingPct();
        String spText = (sp < 0 ? "-" : String.format("%.1f", sp)) + (pct >= 0 ? " · " + pct + "% in range" : "");
        int spColor = sp < 0 ? Theme.LABEL : sp < Coach.SPACE_CLOSE ? Theme.WARN : sp <= Coach.SPACE_FAR ? Theme.GOOD : Theme.LABEL;
        out.add(new Line("Spacing|" + spText, spColor, 1, false, false));

        int hits = p ? 9 : FightTracker.hits;
        double reach = p ? 2.84 : FightTracker.reachAvg();
        out.add(new Line("Reach|" + (hits == 0 ? "-" : String.format("%.2f", reach)),
                hits == 0 ? Theme.LABEL : reach < 2.5 ? Theme.WARN : Theme.TEXT, 1, false, false));

        int crits = p ? 3 : FightTracker.crits;
        out.add(new Line("Crits|" + crits + " · " + Theme.pct(crits, hits), Theme.TEXT, 1, false, false));

        int ok = p ? 2 : FightTracker.resetsOk, tried = p ? 3 : FightTracker.resetsTried;
        String rs = tried == 0 ? "none yet" : ok + "/" + tried;
        vantage.combat.JumpResets.Attempt last = p ? null : HudEvents.lastReset;
        if (last != null && System.currentTimeMillis() - HudEvents.lastResetAt < 3000) {
            rs += " · " + (last.deltaMs() > 0 ? "+" : "") + last.deltaMs() + "ms";
        }
        out.add(new Line("Resets|" + rs, tried == 0 ? Theme.LABEL : ok * 2 >= tried ? Theme.GOOD : Theme.WARN, 1, false, false));

        int combo = p ? 4 : FightTracker.combo, best = p ? 6 : FightTracker.bestCombo;
        out.add(new Line("Combo|" + combo + " · best " + best, combo >= 3 ? Theme.GOOD : Theme.TEXT, 1, false, false));

        int mom = p ? 2 : Coach.momentum();
        String who = mom > 0 ? "YOU +" + mom : mom < 0 ? "THEM +" + (-mom) : "EVEN";
        out.add(new Line("Momentum|" + who, mom > 0 ? Theme.GOOD : mom < 0 ? Theme.BAD : Theme.LABEL, 1, false, false));
    }

    private static void append(StringBuilder sb, String s) {
        if (sb.length() > 0) sb.append(" · ");
        sb.append(s);
    }

    private static String heals(int gaps, int pots, int splashes, CoachMode m) {
        StringBuilder sb = new StringBuilder();
        if (m.has(CoachMode.Flag.GAP)) sb.append(gaps).append(" gap");
        if (m.has(CoachMode.Flag.SPLASH)) append(sb, splashes + " pot");
        if (pots > 0) append(sb, pots + " drink");
        return sb.length() == 0 ? "none seen" : sb.toString();
    }

    private static Line row(String label, String value) { return new Line(label + "|" + value, Theme.TEXT, 1, false, false); }

    private static Coach.Reads demoReads() {
        Coach.Reads r = new Coach.Reads();
        r.fGaps = 2;
        r.fSplashes = 3;
        r.fPops = 1;
        r.fPearls = 1;
        r.lastPearlAt = System.currentTimeMillis() - 6000;
        return r;
    }

    /** In the editor and menu the panel shows sample lines, so it's measured with them there. */
    @Override public int height(Font f) {
        var screen = vantage.compat.Mc.screen();
        boolean p = screen instanceof HudEditorScreen || screen instanceof vantage.ui.MenuScreen;
        return height(f, p);
    }

    /** The editor previews with sample lines, so give it room for them. */
    private int height(Font f, boolean p) {
        return 19 + Math.max(1, lines(f, p).size()) * 10 + 3;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        List<Line> ls = lines(f, p);
        int w = width(f), h = height(f, p);
        panel(g, w, h, true);
        text(g, f, "Coach", 6, 5, Theme.TEXT);
        String mode = Coach.mode().label;
        if (Prefs.Coach.FOCUS.i() != 0) mode += " · " + Coach.focusName();
        right(g, f, Theme.fit(f, mode, w - 50), w - 6, 5, Theme.DIM);
        g.fill(1, 16, w - 1, 17, Theme.LINE);
        int y = 20;
        if (ls.isEmpty()) {
            text(g, f, Theme.fit(f, Coach.mode().summary, w - 12), 6, y, Theme.DIM);
            return;
        }
        for (Line l : ls) {
            int pipe = l.text().indexOf('|');
            if (!l.prompt() && pipe >= 0) {
                String label = l.text().substring(0, pipe), value = l.text().substring(pipe + 1);
                text(g, f, label, 6, y, Theme.LABEL);
                right(g, f, Theme.fit(f, value, w - 18 - f.width(label)), w - 6, y, l.color());
            } else {
                g.fill(4, y - 1, 6, y + 9, Theme.fade(l.color(), l.alpha()));
                text(g, f, l.text(), 10, y, Theme.fade(l.first() ? l.color() : Theme.mix(l.color(), Theme.TEXT, 0.5f), l.alpha()));
            }
            y += 10;
        }
    }
}
