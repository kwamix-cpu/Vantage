package vantage.ui.pages;

import vantage.coach.Coach;
import vantage.coach.CoachMode;
import vantage.config.Prefs;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** Live coaching: your gamemode, what the coach covers and has learned, and every coaching setting, in tabs. */
public final class CoachPage extends Page {
    private static final String[] TABS = {"Overview", "Techniques", "Advice", "Strategy", "Settings"};
    private static int tab;
    /** Advice groups shown open; the rest are folded to their heading. */
    private static final java.util.Set<String> OPEN = new java.util.HashSet<>();

    @Override public String title() { return "Coach"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public String subtitle() { return "Live gamesense coaching from what you can see and hear"; }

    @Override public void build(MenuScreen s, Layout l) {
        CoachMode m = CoachMode.current();
        gamemode(s, l, m);
        l.add(new Widgets.Chips(TABS, () -> tab, i -> { tab = i; s.requestRebuild(); }));
        l.gap(6);
        switch (tab) {
            case 1 -> grouped(s, l, "Techniques", m.label + " · " + m.techniques.length, m.techniques, false);
            case 2 -> grouped(s, l, "Advice", m.covers(Coach.T_MECH) ? "live, by distance and situation" : "what the coach tells you", m.advice, true);
            case 3 -> grouped(s, l, "Strategy", "how to approach " + m.label, m.strategy, false);
            case 4 -> settings(s, l, m);
            default -> overview(s, l, m);
        }
    }

    private static void gamemode(MenuScreen s, Layout l, CoachMode m) {
        CoachMode[] modes = CoachMode.values();
        l.card("Gamemode", m.label);
        int per = 4;
        for (int start = 0; start < modes.length; start += per) {
            int from = start, n = Math.min(per, modes.length - start);
            String[] names = new String[n];
            for (int i = 0; i < n; i++) names[i] = modes[from + i].label;
            l.add(new Widgets.Chips(names, () -> Prefs.Coach.MODE.i() - from,
                    i -> { Prefs.Coach.MODE.set(from + i); s.requestRebuild(); }));
            l.gap(3);
        }
        l.add(new Widgets.Note(() -> m.summary));
        l.end();
    }

    private static void overview(MenuScreen s, Layout l, CoachMode m) {
        // what's live for this mode, and how much there is to read
        l.card("Coaching for " + m.label, m.techniques.length + " techniques · " + m.advice.length + " tips · " + m.strategy.length + " plans");
        l.add(new Widgets.Note(() -> "Live: " + covered(m) + "."));
        l.add(new Widgets.ActionRow("Techniques", "What to practise in " + m.label + ", grouped", "Open", false, () -> { tab = 1; s.requestRebuild(); }));
        l.add(new Widgets.ActionRow("Advice", "Every tip the coach can give, and when", "Open", false, () -> { tab = 2; s.requestRebuild(); }));
        l.add(new Widgets.ActionRow("Strategy", "How to approach the mode", "Open", false, () -> { tab = 3; s.requestRebuild(); }));
        l.end();

        // your profile in this kit, at a glance
        java.util.List<vantage.data.FightRecord> fl = vantage.coach.Profile.recent(m);
        l.card("Your " + m.label + " profile", fl.isEmpty() ? "no fights yet" : "last " + Math.min(10, fl.size()) + " fights");
        if (fl.isEmpty()) {
            l.add(new Widgets.Note(() -> "Fight with " + m.label + " picked here and your grades fill in."));
        } else {
            int[] sc = vantage.coach.Profile.sum(fl, 0, 10).scores();
            int lo = -1, hi = -1;
            for (int i = 0; i < sc.length - 1; i++) {
                if (sc[i] < 0) continue;
                if (lo < 0 || sc[i] < sc[lo]) lo = i;
                if (hi < 0 || sc[i] > sc[hi]) hi = i;
            }
            int overall = vantage.coach.Profile.overall(sc);
            int fLo = lo, fHi = hi;
            l.add(new Widgets.StatGrid("At a glance", () -> new String[]{
                    "Overall", vantage.coach.Profile.grade(overall) + (overall < 0 ? "" : " " + overall),
                    "Best", fHi < 0 ? "-" : vantage.coach.Profile.SKILLS[fHi] + " " + vantage.coach.Profile.grade(sc[fHi]),
                    "Weakest", fLo < 0 ? "-" : vantage.coach.Profile.SKILLS[fLo] + " " + vantage.coach.Profile.grade(sc[fLo])},
                    0, Theme.GOOD, Theme.WARN));
            l.add(new Widgets.ActionRow("Full profile", "Grades, trends, hit map, heatmap and distances", "Open", false, () -> s.open(Pages.PROFILE)));
        }
        l.end();

        // what the coach has learned about you
        l.card("What the coach learned", Prefs.Coach.ADAPT.on() ? "adapting" : "off");
        java.util.List<String> learned = vantage.coach.Adapt.summary();
        if (!Prefs.Coach.ADAPT.on()) l.add(new Widgets.Note(() -> "Adapting is off. Turn it on under Settings."));
        else if (learned.isEmpty()) l.add(new Widgets.Note(() -> "Nothing yet: a tip has to come up a few times before the coach knows if you've got it."));
        for (int i = 0; i < learned.size() && i < 6; i++) l.add(new Bullet(learned.get(i)));
        l.end();

        // the coaching HUD, one click each
        l.card("Coaching HUD", "click to show or hide · Edit for settings");
        hudRow(s, l, vantage.hud.Hud.COACH);
        hudRow(s, l, vantage.hud.Hud.PANEL);
        hudRow(s, l, vantage.hud.Hud.HITMAP);
        hudRow(s, l, vantage.hud.Hud.AIMANGLE);
        l.add(new Widgets.ActionRow("Edit HUD layout", "Move and resize everything on screen", "Edit", true,
                () -> vantage.compat.Mc.setScreen(new vantage.hud.HudEditorScreen(s))));
        l.end();
    }

    private static void hudRow(MenuScreen s, Layout l, vantage.hud.HudModule mod) {
        l.add(Widgets.option(mod.enabled));
        String what = mod == vantage.hud.Hud.COACH ? "Layout, tips shown, tip time, tip kinds, colours"
                : mod == vantage.hud.Hud.PANEL ? "Layout, rows, when it shows, colours"
                : mod == vantage.hud.Hud.HITMAP ? "Dots, hide after, live crosshair, fade"
                : mod == vantage.hud.Hud.AIMANGLE ? "Top-down view, crosshair offset, hide after" : mod.description;
        l.add(new Widgets.ActionRow("   " + mod.name + " settings", what, "Edit", false, () -> s.open(new ModulePage(mod))));
    }

    private static void settings(MenuScreen s, Layout l, CoachMode m) {
        l.card("Live prompts", "only what you could see or hear");
        l.add(Widgets.option(Prefs.Coach.AMOUNT));
        if (m.covers(Coach.T_READS)) l.add(Widgets.option(Prefs.Coach.READS));
        if (m.covers(Coach.T_ENGAGE)) l.add(Widgets.option(Prefs.Coach.ENGAGE));
        if (m.covers(Coach.T_EDGE)) l.add(Widgets.option(Prefs.Coach.EDGES));
        if (m.covers(Coach.T_THIRD)) l.add(Widgets.option(Prefs.Coach.THIRD));
        if (m.covers(Coach.T_DISENGAGE)) l.add(Widgets.option(Prefs.Coach.DISENGAGE));
        l.add(Widgets.option(Prefs.Coach.SOUND));
        if (m.covers(Coach.T_ENGAGE) || m.covers(Coach.T_DISENGAGE)) l.add(Widgets.option(Prefs.Coach.LOW_HEALTH));
        if (m.covers(Coach.T_ENGAGE)) l.add(Widgets.option(Prefs.Coach.LOW_ARMOR));
        if (m.covers(Coach.T_THIRD)) l.add(Widgets.option(Prefs.Coach.THIRD_RANGE));
        l.end();

        l.card("After the fight");
        l.add(Widgets.option(Prefs.Coach.REVIEW));
        l.add(new Widgets.Note(() -> "Why you lost, up to three things to work on with the numbers, what you did best, "
                + (m.covers(Coach.T_MECH) ? "a breakdown of the fight and your profile grade, " : "") + "in chat, on the Coach panel and in Fights."));
        l.end();

        l.card("Adapts to you", "learns from what you do");
        l.add(Widgets.option(Prefs.Coach.ADAPT));
        l.add(new Widgets.Note(() -> "After each tip the coach checks if you did it and if the fight went better. "
                + "Tips you've got show less, tips you skip come back sooner and go in your work-on, and tips for your weakest "
                + "Profile skills come first. Fights start with a line on your weakest skill."));
        l.add(new Widgets.ActionRow("Forget what it learned", "Start the coach fresh", "Reset", false, () -> {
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
    private static void grouped(MenuScreen s, Layout l, String title, String right, String[] entries, boolean foldable) {
        l.card(title, right);
        // count per group, for the folded headings
        java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        for (String t : entries) {
            int bar = t.indexOf('|');
            counts.merge(bar < 0 ? "" : t.substring(0, bar), 1, Integer::sum);
        }
        if (foldable && counts.size() > 1) {
            l.add(new Widgets.Note(() -> "Click a group to open or close it."));
            l.gap(2);
        }
        String group = null;
        boolean open = true;
        for (String t : entries) {
            int bar = t.indexOf('|');
            String g = bar < 0 ? "" : t.substring(0, bar), text = bar < 0 ? t : t.substring(bar + 1);
            if (!g.isEmpty() && !g.equals(group)) {
                if (group != null) l.gap(open ? 4 : 1);
                group = g;
                open = !foldable || OPEN.contains(g);
                String name = g;
                Runnable toggle = foldable ? () -> { if (!OPEN.remove(name)) OPEN.add(name); s.requestRebuild(); } : null;
                l.add(new Heading(g, foldable ? counts.get(g) : -1, open, toggle));
            }
            if (open) l.add(new Bullet(text));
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
        final int count;
        final boolean open;
        final Runnable toggle;

        Heading(String text) { this(text, -1, true, null); }

        Heading(String text, int count, boolean open, Runnable toggle) {
            super(toggle == null ? 13 : 16);
            this.text = text;
            this.count = count;
            this.open = open;
            this.toggle = toggle;
        }

        @Override public void render(Ctx c) {
            if (toggle == null) {
                Theme.text(c.g, c.font, text, x + 2, y + 3, Theme.accentSoft());
                return;
            }
            Theme.box(c.g, x, y, w, h - 2, hoverColor(c, Theme.ROW, Theme.ROW_HOVER));
            Theme.text(c.g, c.font, open ? "\u25be" : "\u25b8", x + 5, y + 3, Theme.DIM);
            Theme.text(c.g, c.font, text, x + 15, y + 3, Theme.accentSoft());
            if (count >= 0) Theme.right(c.g, c.font, count + (count == 1 ? " tip" : " tips"), x + w - 6, y + 3, Theme.DIM);
        }

        @Override public boolean click(Ctx c, int b) {
            if (toggle == null || b != 0) return false;
            clickSound();
            toggle.run();
            return true;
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
