package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.coach.Coach;
import vantage.combat.FightTracker;
import vantage.compat.Gfx;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.config.IntOption;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;

/**
 * Live coaching, in its own panel: the tips for right now. Everything about it can be set: layout, how
 * many tips and lines, how long they stay, which kinds of tip show, colours, header and when it's up.
 */
public final class CoachPanel extends HudModule {
    public static final String[] LAYOUTS = {"Cards", "Compact", "Focus"};
    public static final String[] WHEN = {"While there's a tip", "During fights", "Always"};
    public static final String[] COLOURS = {"By urgency", "Highlight colour", "White"};

    final ChoiceOption layout = own(new ChoiceOption("hud.coach.layout", "Layout",
            "Cards: each tip wrapped with a colour bar. Compact: one line per tip. Focus: only the newest tip, drawn 30% bigger", 0, LAYOUTS));
    final IntOption widthOpt = own(new IntOption("hud.coach.width", "Width", "How wide the panel is", 200, 120, 360, 2, v -> v + " px"));
    final IntOption maxTips = own(new IntOption("hud.coach.max", "Tips shown", "How many tips can be on the panel at once", 3, 1, 4, 1, String::valueOf));
    final IntOption maxLines = own(new IntOption("hud.coach.lines", "Lines per tip", "Longer tips are cut after this many lines (Cards layout)", 3, 1, 5, 1, String::valueOf));
    final IntOption duration = own(new IntOption("hud.coach.duration", "Tip time", "How long a live tip stays up", 55, 25, 150, 5, v -> String.format("%.1f s", v / 10.0)));
    final IntOption spacing = own(new IntOption("hud.coach.spacing", "Line spacing", "Space between lines", 10, 9, 14, 1, v -> v + " px"));
    final ChoiceOption when = own(new ChoiceOption("hud.coach.when", "Show", "When the panel is on screen", 0, WHEN));
    final ChoiceOption colours = own(new ChoiceOption("hud.coach.colours", "Tip colour",
            "By urgency: red danger, yellow warning, green good. Or one colour for everything", 0, COLOURS));
    final BoolOption header = own(new BoolOption("hud.coach.header", "Header", "\"Coach\" and your gamemode at the top", true));
    final BoolOption bar = own(new BoolOption("hud.coach.bar", "Colour bar", "A coloured bar beside each tip", true));
    final BoolOption fadeOut = own(new BoolOption("hud.coach.fade", "Fade tips", "Tips fade in and out instead of popping", true));
    final BoolOption timer = own(new BoolOption("hud.coach.timer", "Time left", "A thin line under each tip that shrinks as it runs out", false));
    final BoolOption newestBold = own(new BoolOption("hud.coach.newest", "Dim older tips", "Older tips are drawn dimmer than the newest", true));
    // which kinds of tip reach the panel
    final BoolOption kUrgent = own(new BoolOption("hud.coach.k.urgent", "Urgent warnings", "Comboed, crit out, low and behind", true));
    final BoolOption kDistance = own(new BoolOption("hud.coach.k.zone", "Distance", "What to do at the distance you're at", true));
    final BoolOption kMomentum = own(new BoolOption("hud.coach.k.momentum", "Momentum and timing", "Who hit last, hit select, deflect, autopilot", true));
    final BoolOption kResets = own(new BoolOption("hud.coach.k.resets", "Jump resets", "When to reset, and how they reset", true));
    final BoolOption kReads = own(new BoolOption("hud.coach.k.reads", "Reads", "Their habits: strafe, rhythm, opener, knockback, heals, pearls", true));
    final BoolOption kShield = own(new BoolOption("hud.coach.k.shield", "Shield, utility and heals", "Disables, your shield, webs, lava, water, when you eat, pot and mend", true));
    final BoolOption kPlans = own(new BoolOption("hud.coach.k.plans", "Fight plan", "Opening, ahead, behind, combos, positioning", true));
    final BoolOption kAfter = own(new BoolOption("hud.coach.k.after", "After the fight", "Why you lost and what to work on", true));
    final BoolOption idle = own(new BoolOption("hud.coach.idle", "Show between fights",
            "Old switch, kept for saved settings: \"Show\" set to Always does the same", false));

    /** The Focus layout draws its one tip this much bigger. */
    private static final float FOCUS = 1.3f;

    private record Line(String text, int color, float alpha, boolean first, float life) {}

    CoachPanel() {
        super("coach", "Coach", "Live advice during fights: what to do right now, and why you lost", true, 5, -6, 0, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    /** How long a live tip stays, from the panel's setting. */
    public long tipMs() { return duration.i() * 100L; }

    /** The most tips kept at once. */
    public int maxTips() { return maxTips.i(); }

    /** Whether a tip family is switched on for the panel. Checked before a tip uses up its cooldown. */
    public boolean allows(String family) {
        if (family.startsWith("review") || family.startsWith("workon")) return kAfter.on();
        if (family.startsWith("urgent:")) return kUrgent.on();
        if (family.equals("zone")) return kDistance.on();
        if (family.startsWith("reset:") || family.startsWith("jr:")) return kResets.on();
        if (family.startsWith("plan:mo:") || family.startsWith("mom:") || family.equals("plan:autopilot") || family.startsWith("plan:deflect")
                || family.startsWith("delay:") || family.equals("plan:falling")) return kMomentum.on();
        if (family.startsWith("shield:") || family.startsWith("util:") || family.startsWith("gap:") || family.startsWith("keys:")
                || family.startsWith("pot:") || family.startsWith("mend:")) return kShield.on();
        if (family.startsWith("style:")) return kReads.on();
        if (family.startsWith("read:") || family.startsWith("air:") || family.startsWith("chase:")) return kReads.on();
        return kPlans.on();
    }

    @Override public boolean active() {
        int w = when.i();
        if (w == 2 || idle.on()) return true;
        if (w == 1) return FightTracker.active() || !Coach.prompts().isEmpty();
        return !Coach.prompts().isEmpty();
    }

    @Override public int width(Font f) { return widthOpt.i(); }

    private int colorOf(int c) {
        return switch (colours.i()) {
            case 1 -> highlight();
            case 2 -> Theme.TEXT;
            default -> c;
        };
    }

    private List<Line> lines(Font f, boolean p) {
        List<Line> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        int lay = layout.i();
        int textW = width(f) - (bar.on() ? 16 : 10);
        if (lay == 2) textW = (int) (textW / FOCUS);
        List<Coach.Prompt> prompts = p ? Coach.demoPrompts() : Coach.prompts();
        int max = lay == 2 ? 1 : maxTips.i(), shown = 0;
        for (Coach.Prompt pr : prompts) {
            if (shown >= max) break;
            float a = p || !fadeOut.on() ? 1 : pr.alpha(now);
            if (!p && pr.alpha(now) <= 0.02f) continue;
            float life = p ? 0.6f : Math.max(0, 1 - (now - pr.at()) / (float) Math.max(1, pr.lifeMs()));
            if (newestBold.on() && shown > 0) a *= 0.7f;
            int col = colorOf(pr.color());
            if (lay == 1) {
                out.add(new Line(Theme.fit(f, pr.text(), textW), col, a, true, life));
            } else {
                List<String> wrapped = Theme.wrap(f, pr.text(), textW);
                int cap = lay == 2 ? 5 : maxLines.i();
                for (int i = 0; i < wrapped.size() && i < cap; i++) {
                    String t = wrapped.get(i);
                    if (i == cap - 1 && wrapped.size() > cap) t = Theme.fit(f, t + " ...", textW);
                    out.add(new Line(t, col, a, i == 0, i == 0 ? life : -1));
                }
            }
            shown++;
        }
        return out;
    }

    /** In the editor and menu the panel shows sample lines, so it's measured with them there. */
    @Override public int height(Font f) {
        var screen = vantage.compat.Mc.screen();
        boolean p = screen instanceof HudEditorScreen || screen instanceof vantage.ui.MenuScreen;
        return height(f, p);
    }

    private int top() { return header.on() ? 20 : 5; }

    private int height(Font f, boolean p) {
        int n = Math.max(1, lines(f, p).size());
        int extra = timer.on() ? Math.min(n, maxTips.i()) * 2 : 0;
        if (layout.i() == 2) return top() + Math.round(n * spacing.i() * FOCUS) + extra + 4;
        return top() + n * spacing.i() + extra + 3;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        List<Line> ls = lines(f, p);
        int w = width(f), h = height(f, p);
        panel(g, w, h, true);
        if (header.on()) {
            text(g, f, "Coach", 6, 5, Theme.TEXT);
            String mode = Coach.mode().label;
            right(g, f, Theme.fit(f, mode, w - 50), w - 6, 5, Theme.DIM);
            g.fill(1, 16, w - 1, 17, Theme.LINE);
        }
        int y = top(), sp = spacing.i(), tx = bar.on() ? 10 : 6;
        if (ls.isEmpty()) {
            text(g, f, Theme.fit(f, FightTracker.active() ? "Watching the fight..." : Coach.mode().summary, w - 12), 6, y, Theme.DIM);
            return;
        }
        if (layout.i() == 2) {
            // one tip, drawn bigger
            Line l0 = ls.get(0);
            int bh = Math.round(ls.size() * sp * FOCUS);
            if (bar.on()) g.fill(4, y - 1, 7, y + bh - 1, Theme.fade(l0.color(), l0.alpha()));
            g.push();
            g.translate(tx + 1, y);
            g.scale(FOCUS, FOCUS);
            for (int i = 0; i < ls.size(); i++) {
                Line l = ls.get(i);
                int col = l.first() ? l.color() : Theme.mix(l.color(), Theme.TEXT, 0.5f);
                text(g, f, l.text(), 0, i * sp, Theme.fade(col, l.alpha()));
            }
            g.pop();
            if (timer.on()) g.fill(tx, y + bh, tx + Math.round((w - tx - 6) * Math.max(0, l0.life())), y + bh + 1, Theme.fade(l0.color(), l0.alpha() * 0.8f));
            return;
        }
        for (int i = 0; i < ls.size(); i++) {
            Line l = ls.get(i);
            if (bar.on()) g.fill(4, y - 1, 6, y + sp - 1, Theme.fade(l.color(), l.alpha()));
            int col = l.first() ? l.color() : Theme.mix(l.color(), Theme.TEXT, 0.5f);
            text(g, f, l.text(), tx, y, Theme.fade(col, l.alpha()));
            y += sp;
            boolean lastOfTip = i == ls.size() - 1 || ls.get(i + 1).first();
            if (timer.on() && lastOfTip) {
                float life = l.life() >= 0 ? l.life() : lifeOf(ls, i);
                g.fill(tx, y - 1, tx + Math.round((w - tx - 6) * life), y, Theme.fade(l.color(), l.alpha() * 0.8f));
                y += 2;
            }
        }
    }

    private static float lifeOf(List<Line> ls, int i) {
        for (int k = i; k >= 0; k--) if (ls.get(k).first()) return Math.max(0, ls.get(k).life());
        return 0;
    }
}
