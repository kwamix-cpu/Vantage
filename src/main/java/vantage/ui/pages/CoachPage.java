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
        l.card("Gamemode", "pick what you're playing");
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
        l.add(new Widgets.Note(() -> "Live coaching for " + m.label + ": " + covered(m) + "."));
        l.end();

        grouped(l, "Techniques", m.label, m.techniques);
        grouped(l, "Advice", m.covers(Coach.T_MECH) ? "live by distance and situation; hit stats come after the fight" : "what the coach tells you in the moment", m.advice);
        grouped(l, "Strategy", "how to approach the mode", m.strategy);

        // only the switches that matter in this mode
        l.card("Live prompts", "only what you could see or hear");
        if (m.covers(Coach.T_READS)) l.add(Widgets.option(Prefs.Coach.READS));
        if (m.covers(Coach.T_ENGAGE)) l.add(Widgets.option(Prefs.Coach.ENGAGE));
        if (m.covers(Coach.T_EDGE)) l.add(Widgets.option(Prefs.Coach.EDGES));
        if (m.covers(Coach.T_THIRD)) l.add(Widgets.option(Prefs.Coach.THIRD));
        if (m.covers(Coach.T_DISENGAGE)) l.add(Widgets.option(Prefs.Coach.DISENGAGE));
        l.add(Widgets.option(Prefs.Coach.REVIEW));
        l.add(Widgets.option(Prefs.Coach.SOUND));
        if (m.covers(Coach.T_ENGAGE) || m.covers(Coach.T_DISENGAGE)) l.add(Widgets.option(Prefs.Coach.LOW_HEALTH));
        if (m.covers(Coach.T_ENGAGE)) l.add(Widgets.option(Prefs.Coach.LOW_ARMOR));
        if (m.covers(Coach.T_THIRD)) l.add(Widgets.option(Prefs.Coach.THIRD_RANGE));
        l.end();

        l.card("Adapts to you", "learns from what you do");
        l.add(Widgets.option(Prefs.Coach.ADAPT));
        l.add(new Widgets.Note(() -> "After each tip the coach checks if you did it and if the fight went better. "
                + "Tips you've got show less, tips you skip come back sooner and go in your work-on, and tips for your weakest "
                + "Profile skills come first. Fights start with a line on your weakest skill."));
        java.util.List<String> learned = vantage.coach.Adapt.summary();
        if (learned.isEmpty()) l.add(new Widgets.Note(() -> "Nothing learned yet: it needs a tip to come up a few times."));
        for (String t : learned) l.add(new Bullet(t));
        l.add(new Widgets.Button("Forget what it learned", Theme.Icon.RESET, false, () -> {
            vantage.coach.Adapt.reset();
            s.toast("The coach forgot what it learned about you.");
            s.requestRebuild();
        }));
        l.end();

        l.card("Fair play");
        l.add(new Widgets.Note(() -> "The coach never reads anything hidden: no inventories, no other players' health. "
                + "It uses what you see them do, players in view or close enough to hear, "
                + "the blocks around you and the tab list, plus your own health, armour and items."));
        l.end();
    }

    /** A card of "Group|text" entries, each group under its own heading. */
    private static void grouped(Layout l, String title, String right, String[] entries) {
        l.card(title, right);
        String group = null;
        for (String t : entries) {
            int bar = t.indexOf('|');
            String g = bar < 0 ? "" : t.substring(0, bar), text = bar < 0 ? t : t.substring(bar + 1);
            if (!g.isEmpty() && !g.equals(group)) {
                if (group != null) l.gap(4);
                l.add(new Heading(g));
                group = g;
            }
            l.add(new Bullet(text));
        }
        l.end();
    }

    private static String covered(CoachMode m) {
        java.util.List<String> on = new java.util.ArrayList<>();
        if (m.covers(Coach.T_MECH)) on.add("combos, crits, resets, spacing, strafing and aim");
        if (m.covers(Coach.T_READS)) on.add("what they use");
        if (m.covers(Coach.T_ENGAGE)) on.add("whether a fight is in your favour");
        if (m.covers(Coach.T_EDGE)) on.add("edges and void");
        if (m.covers(Coach.T_THIRD)) on.add("third players");
        if (m.covers(Coach.T_DISENGAGE)) on.add("when to back off");
        on.add("why you lost");
        return String.join(", ", on);
    }

    /** A group name above its techniques. */
    static final class Heading extends vantage.ui.Widget {
        final String text;

        Heading(String text) {
            super(13);
            this.text = text;
        }

        @Override public void render(Ctx c) {
            Theme.text(c.g, c.font, text, x + 2, y + 3, Theme.accentSoft());
        }
    }

    /** One wrapped bullet line. */
    static final class Bullet extends vantage.ui.Widget {
        final String text;

        Bullet(String text) {
            super(12);
            this.text = text;
        }

        @Override public void measure(net.minecraft.client.gui.Font f) {
            h = Math.max(1, Theme.wrap(f, text, w - 14).size()) * 10 + 2;
        }

        @Override public void render(Ctx c) {
            java.util.List<String> lines = Theme.wrap(c.font, text, w - 14);
            Theme.text(c.g, c.font, "\u2022", x + 3, y + 1, Theme.DIM);
            for (int i = 0; i < lines.size(); i++) Theme.text(c.g, c.font, lines.get(i), x + 12, y + 1 + i * 10, Theme.LABEL);
        }
    }
}
