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
    @Override public boolean showsFights() { return true; }

    private static final String[] TABS = {"Overview", "Techniques", "Advice", "Strategy", "Settings"};
    private static int tab;
    /** Advice groups shown open; the rest are folded to their heading. */
    private static final java.util.Set<String> OPEN = new java.util.HashSet<>();

    @Override public String title() { return "Coach"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BULB; }

    @Override public String subtitle() { return "Live gamesense coaching from what you can see and hear"; }

    /** Three columns when the menu is wide enough, else two. */
    private static int columns(Layout l) { return l.width() >= 600 ? 3 : 2; }

    /** n columns side by side; build into each, then call {@link #joinCols}. */
    private static Layout[] cols(Layout l, int n) {
        if (n == 2) return l.split(0.5f);
        Layout[] a = l.split(0.34f);
        Layout[] b = a[1].split(0.5f);
        return new Layout[]{a[0], b[0], b[1], a[1]};
    }

    private static void joinCols(Layout l, Layout[] c) {
        if (c.length == 4) {
            c[3].join(c[1], c[2]);
            l.join(c[0], c[3]);
        } else {
            l.join(c[0], c[1]);
        }
    }

    /** The kit this page views; only the "Coach me in" button changes the coaching (1.3.3-beta.15). */
    private static CoachMode viewing;
    private static int viewOpens = -1, viewSwitches = -1;

    private static CoachMode viewing() {
        int sw = vantage.coach.ModeDetect.switches();
        if (viewing == null || viewOpens != MenuScreen.opens || viewSwitches != sw) {
            viewOpens = MenuScreen.opens;
            viewSwitches = sw;
            viewing = CoachMode.current();
        }
        return viewing;
    }

    @Override public void build(MenuScreen s, Layout l) {
        CoachMode m = viewing();
        // the tabs first
        l.add(new Widgets.Chips(TABS, () -> tab, i -> { tab = i; s.requestRebuild(); }));
        l.gap(6);
        gamemode(s, l, m);
        switch (tab) {
            case 1 -> grouped(s, l, "Techniques", m.label + " · " + m.techniques().length, m.techniques(), false);
            case 2 -> grouped(s, l, "Advice", m.covers(Coach.T_MECH) ? "live, by distance and situation" : "what the coach tells you", m.advice(), true);
            case 3 -> grouped(s, l, "Strategy", "how to approach " + m.label, m.strategy(), false);
            case 4 -> settings(s, l, m);
            default -> overview(s, l, m);
        }
    }

    private static void gamemode(MenuScreen s, Layout l, CoachMode m) {
        CoachMode[] modes = CoachMode.values();
        CoachMode playing = CoachMode.current();
        l.card("Gamemode", m == playing ? m.label + " · coaching now" : "viewing " + m.label + " · coaching " + playing.label);
        int per = l.width() >= 600 ? 6 : 4;
        for (int start = 0; start < modes.length; start += per) {
            int from = start, n = Math.min(per, modes.length - start);
            String[] names = new String[n];
            for (int i = 0; i < n; i++) names[i] = modes[from + i].label;
            l.add(new Widgets.Chips(names, () -> viewing().ordinal() - from,
                    i -> { viewing = modes[from + i]; s.requestRebuild(); }));
            l.gap(3);
        }
        if (m != playing) {
            l.add(new Widgets.ActionRow("Coach me in " + m.label, "You're viewing it. The coach stays on " + playing.label + " until you pick this"
                    + (Prefs.Coach.AUTO_MODE.on() ? " or your kit changes" : ""), "Pick", true,
                    () -> { vantage.coach.ModeDetect.manualPick(m.ordinal()); viewing = m; s.requestRebuild(); }));
        }
        l.add(Widgets.option(Prefs.Coach.AUTO_MODE));
        l.add(new Widgets.Note(() -> {
            if (!Prefs.Coach.AUTO_MODE.on()) return m.summary;
            CoachMode d = vantage.coach.ModeDetect.detected();
            return (d == null ? "Your kit doesn't look like a mode yet; it switches when you get one. "
                    : "Your kit looks like " + d.label + ". ") + m.summary;
        }));
        l.end();
    }

    private static void overview(MenuScreen s, Layout root, CoachMode m) {
        Layout[] c = cols(root, 2);
        Layout l = c[0];
        // the coached replay of your latest fight, first thing on the page
        vantage.data.FightRecord last = latestRecorded(m);
        l.card("Coach replay", last == null ? "no recorded fights yet" : "your latest fight, talked through");
        if (last == null) {
            l.add(new Widgets.Note(() -> "Have a fight and watch it back here: every tip the coach gave, your mistakes and good plays, on the timeline."));
        } else {
            vantage.replay.CoachReplay cr = vantage.replay.CoachReplay.build(last);
            l.add(new Widgets.ActionRow(last.resultText() + "  vs " + last.opponent, Theme.ago(last.start) + " · " + summary(cr), "Watch", true, () -> {
                String why = vantage.replay.Replay3D.openCoached(last, s);
                if (why != null) s.toast(why);
            }));
        }
        l.add(new Widgets.ActionRow("All replays", "Every recorded fight, in Fight Logs", "Open", false, () -> FightLogsPage.open(s, FightLogsPage.REPLAYS)));
        l.end();

        // what's live for this mode, and how much there is to read
        l.card("Coaching for " + m.label, m.techniques().length + " techniques · " + m.advice().length + " tips · " + m.strategy().length + " plans");
        l.add(new Widgets.Note(() -> "Live: " + covered(m) + "."));
        l.add(new Widgets.ActionRow("Techniques", "What to practise in " + m.label + ", grouped", "Open", false, () -> { tab = 1; s.requestRebuild(); }));
        l.add(new Widgets.ActionRow("Advice", "Every tip the coach can give, and when", "Open", false, () -> { tab = 2; s.requestRebuild(); }));
        l.add(new Widgets.ActionRow("Strategy", "How to approach the mode", "Open", false, () -> { tab = 3; s.requestRebuild(); }));
        l.end();

        // your profile in this kit, at a glance
        vantage.coach.Profile.Snapshot snap = vantage.coach.Profile.snapshot(m);
        int nf = snap.count();
        l.card("Your " + m.label + " tier", nf == 0 ? "no fights yet" : nf + (nf == 1 ? " fight" : " fights"));
        if (nf == 0) {
            l.add(new Widgets.Note(() -> "Fight with " + m.label + " picked here and your grades fill in."));
        } else {
            // the same numbers as the Profile page and the after-fight line
            int[] sc = snap.sc;
            int overall = snap.overall, fHi = snap.best, fLo = snap.weakest;
            String lastTen = snap.recentOverall < 0 ? "-" : vantage.coach.Profile.tier(snap.recentOverall) + " · " + snap.recentOverall
                    + (snap.hasTrend() ? " " + vantage.coach.Profile.trend(snap.recentOverall, snap.beforeOverall) : "");
            l.add(new Widgets.StatGrid("At a glance", () -> new String[]{
                    m.label + " Tier", vantage.coach.Profile.tier(overall) + (overall < 0 ? "" : " · " + overall),
                    "Last " + Math.min(vantage.coach.Profile.WINDOW, nf), lastTen,
                    "Best", fHi < 0 ? "-" : vantage.coach.Profile.SKILLS[fHi] + " " + vantage.coach.Profile.tier(sc[fHi]),
                    "Weakest", fLo < 0 ? "-" : vantage.coach.Profile.SKILLS[fLo] + " " + vantage.coach.Profile.tier(sc[fLo])},
                    0, 0, Theme.GOOD, Theme.WARN).cols(2));
            l.add(new Widgets.ActionRow("Tier Ranking", "Grades, trends, hit map, heatmap and distances", "Open", false, () -> s.open(Pages.PROFILE)));
        }
        l.end();

        // what the coach has learned about you
        l.end();
        l = c[1];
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
        joinCols(root, c);
    }

    private static void hudRow(MenuScreen s, Layout l, vantage.hud.HudModule mod) {
        l.add(Widgets.option(mod.enabled));
        String what = mod == vantage.hud.Hud.COACH ? "Layout, tips shown, tip time, tip kinds, colours"
                : mod == vantage.hud.Hud.PANEL ? "Layout, rows, when it shows, colours"
                : mod == vantage.hud.Hud.HITMAP ? "Dots, hide after, live crosshair, fade"
                : mod == vantage.hud.Hud.AIMANGLE ? "Top-down view, crosshair offset, hide after" : mod.description;
        l.add(new Widgets.ActionRow("   " + mod.name + " settings", what, "Edit", false, () -> s.open(new ModulePage(mod))));
    }

    /** The newest fight with a 3D recording, in this kit if there is one, or null. */
    static vantage.data.FightRecord latestRecorded(CoachMode m) {
        java.util.List<vantage.data.FightRecord> l = recorded(m, 1);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Up to max recent fights with a 3D recording, newest first: this kit's, or any kit's when it has none. */
    static java.util.List<vantage.data.FightRecord> recorded(CoachMode m, int max) {
        java.util.List<vantage.data.FightRecord> list = new java.util.ArrayList<>();
        for (vantage.data.FightRecord f : vantage.coach.Profile.recent(m)) if (f.has3d() && list.size() < max) list.add(f);
        if (list.isEmpty()) {
            java.util.List<vantage.data.FightRecord> all = vantage.data.Store.fights();
            for (vantage.data.FightRecord f : all) if (f.has3d()) list.add(f);
            list.sort((a, b) -> Long.compare(b.start, a.start));
            if (list.size() > max) list = new java.util.ArrayList<>(list.subList(0, max));
        }
        return list;
    }

    /** "2 mistakes · 3 good · 5 tips" for a coach replay. */
    static String summary(vantage.replay.CoachReplay cr) {
        int bad = cr.count(vantage.replay.CoachReplay.BAD), good = cr.count(vantage.replay.CoachReplay.GOOD), tips = cr.count(vantage.replay.CoachReplay.TIP);
        return bad + (bad == 1 ? " mistake" : " mistakes") + " · " + good + " good" + (tips > 0 ? " · " + tips + (tips == 1 ? " coach tip" : " coach tips") : "");
    }

    /**
     * Fight Logs' Replays tab: every fight with a 3D recording, newest first, each opening the replay viewer
     * (the fight in 3D with your metrics, the rounds against that player and the coach's insights).
     */
    static void replays(MenuScreen s, Layout root) {
        Layout[] c = cols(root, 2);
        Layout l = c[0];
        java.util.List<vantage.data.FightRecord> list = new java.util.ArrayList<>();
        for (vantage.data.FightRecord f : vantage.data.Store.fights()) if (f.has3d()) list.add(f);
        list.sort((a, b) -> Long.compare(b.start, a.start));
        int max = Math.min(40, list.size());
        l.card(list.isEmpty() ? "No replays yet" : list.size() + (list.size() == 1 ? " replay" : " replays"), "newest first");
        if (list.isEmpty()) l.add(new Widgets.Note(() -> "Fights record for the replay as you play. Have a fight and it shows up here."));
        for (int i = 0; i < max; i++) {
            vantage.data.FightRecord f = list.get(i);
            String kit = FightsPage.kitLabel(f);
            String desc = Theme.ago(f.start) + " · " + f.hitsDealt + " hits · " + Theme.clock(f.durationMs) + " · " + summary(vantage.replay.CoachReplay.build(f));
            l.add(new Widgets.ActionRow(f.resultText() + "  vs " + f.opponent + (kit == null ? "" : " · " + kit), desc, "Watch", i == 0, () -> FightsPage.watch3d(s, f)));
        }
        if (list.size() > max) l.add(new Widgets.Note(() -> "Showing the latest " + max + ". Older fights are in the Fights tab."));
        l.end();

        l = c[1];
        l.card("The replay viewer", "one place for your replays");
        l.add(new Bullet("3D Replay: the fight plays in the world with both players' trails (you cyan, them violet), the distance between you, health, and a timeline with the hits, combos, low health, ghost hits and the kill marked."));
        l.add(new Bullet("Left: every round against that player in a row, with the result, hits, health left and a map of how you both moved. Click one to watch it. Under it, a read of the opponent: strafing, aggression, resets, crits and reach."));
        l.add(new Bullet("Right: aim tracking over the fight, clicks per second, hit registration, your reach spread, w-tap timing and jump resets, and what the coach noticed up to that moment."));
        l.add(new Bullet("Tabs along the top: Combat Metrics adds more numbers, Movement Tracks shows the whole path from above with the distance over time, and Coach Insights talks you through every tip, mistake and good play."));
        l.add(new Bullet("On Coach Insights it pauses on key mistakes so you can look around (P carries on). J and L jump between moments, M turns pausing on or off, ? shows every key."));
        l.add(Widgets.option(Prefs.Coach.REPLAY_PAUSE));
        l.add(new Widgets.ActionRow("Replay settings", "Recording, camera, trails, MP4 videos", "Open", false, () -> s.open(Pages.REPLAY)));
        l.end();
        l.card("Fair play");
        l.add(new Widgets.Note(() -> "Everything comes from what your client recorded in the fight: positions, looks, swings, hits and distances. Health is recorded from 1.3.4-beta.8 on; older fights show hits instead."));
        l.end();
        joinCols(root, c);
    }

    private static void settings(MenuScreen s, Layout root, CoachMode m) {
        int n = columns(root);
        Layout[] c = cols(root, n);
        Layout l = c[0];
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

        l = c[1];
        l.card("After the fight");
        l.add(Widgets.option(Prefs.Coach.REVIEW));
        l.add(Widgets.option(Prefs.Coach.CHAT));
        l.add(new Widgets.Note(() -> "Why you lost, up to three things to work on with the numbers, what you did best, "
                + (m.covers(Coach.T_MECH) ? "a breakdown of the fight and your tier, " : "") + "on the Coach panel and in Fights (and in chat if you turn that on)."));
        l.end();

        l.card("Adapts to you", "learns from what you do");
        l.add(Widgets.option(Prefs.Coach.ADAPT));
        l.add(new Widgets.Note(() -> "After each tip the coach checks if you did it and if the fight went better. "
                + "Tips you've got show less, tips you skip come back sooner and go in your work-on, and tips for your weakest "
                + "Tier Ranking skills come first. Fights start with a line on your weakest skill."));
        l.add(new Widgets.ActionRow("Forget what it learned", "Start the coach fresh", "Reset", false, () -> {
            vantage.coach.Adapt.reset();
            s.toast("The coach forgot what it learned about you.");
            s.requestRebuild();
        }));
        l.end();

        if (n == 3) l = c[2];
        l.card("Fair play");
        l.add(new Widgets.Note(() -> "The coach never reads anything hidden: no inventories, no other players' health. "
                + "It uses what you see them do, players in view or close enough to hear, "
                + "the blocks around you and the tab list, plus your own health, armour and items."));
        l.end();
        joinCols(root, c);
    }

    /** "Group|text" entries, each group under its own heading, spread over columns in order so the page barely scrolls. */
    private static void grouped(MenuScreen s, Layout l, String title, String right, String[] entries, boolean foldable) {
        // the groups, in order, with their entries
        java.util.Map<String, java.util.List<String>> groups = new java.util.LinkedHashMap<>();
        for (String t : entries) {
            int bar = t.indexOf('|');
            groups.computeIfAbsent(bar < 0 ? "" : t.substring(0, bar), k -> new java.util.ArrayList<>()).add(bar < 0 ? t : t.substring(bar + 1));
        }
        boolean folds = foldable && groups.size() > 1;
        l.card(title, right);
        if (folds) {
            l.add(new Widgets.Note(() -> "Click a group to open or close it."));
            l.add(new Widgets.ActionRow("All groups", OPEN.containsAll(groups.keySet()) ? "All open" : "Open every group at once",
                    OPEN.containsAll(groups.keySet()) ? "Close all" : "Open all", false, () -> {
                        if (OPEN.containsAll(groups.keySet())) OPEN.removeAll(groups.keySet());
                        else OPEN.addAll(groups.keySet());
                        s.requestRebuild();
                    }));
        }
        l.end();

        // fill columns in order, each up to an even share of the lines
        int n = columns(l);
        java.util.List<String> names = new java.util.ArrayList<>(groups.keySet());
        int[] size = new int[names.size()];
        int total = 0;
        for (int i = 0; i < size.length; i++) {
            String g = names.get(i);
            boolean open = !folds || OPEN.contains(g);
            size[i] = (g.isEmpty() ? 0 : 2) + (open ? groups.get(g).size() * 2 : 0);
            total += size[i];
        }
        // a single ungrouped list is split evenly by lines instead
        if (names.size() == 1) {
            java.util.List<String> all = groups.get(names.get(0));
            Layout[] c = cols(l, n);
            int per = (all.size() + n - 1) / n;
            for (int k = 0; k < n; k++) {
                Layout col = c[k];
                col.card(null);
                if (!names.get(0).isEmpty() && k == 0) col.add(new Heading(names.get(0)));
                for (int i = k * per; i < Math.min(all.size(), (k + 1) * per); i++) col.add(new Bullet(all.get(i)));
                col.end();
            }
            joinCols(l, c);
            return;
        }
        Layout[] c = cols(l, n);
        int k = 0, used = 0, share = (total + n - 1) / n;
        for (int i = 0; i < names.size(); i++) {
            if (k < n - 1 && used > 0 && used + size[i] / 2 > share) {
                c[k].end();
                k++;
                used = 0;
            }
            Layout col = c[k];
            if (used == 0) col.card(null);
            String g = names.get(i);
            boolean open = !folds || OPEN.contains(g);
            if (!g.isEmpty()) {
                Runnable toggle = folds ? () -> { if (!OPEN.remove(g)) OPEN.add(g); s.requestRebuild(); } : null;
                col.add(new Heading(g, folds ? groups.get(g).size() : -1, open, toggle));
            }
            if (open) {
                for (String t : groups.get(g)) col.add(new Bullet(t));
                col.gap(3);
            }
            used += size[i];
        }
        joinCols(l, c);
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
