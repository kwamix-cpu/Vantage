package vantage.ui.pages;

import net.minecraft.client.Minecraft;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.replay.Replay3D;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

import java.util.ArrayList;
import java.util.List;
import vantage.compat.Mc;

/** Every saved fight: watch it in 3D, on the map, or as a shareable page. */
public final class FightsPage extends Page {
    private static final String[] FILTERS = {"All", "Wins", "Losses", "This session"};
    private static int filter;
    /** 1.3.3-beta.19: fights grouped in a folder per player, or one list. */
    private static final String[] VIEWS = {"By player", "All fights"};
    private static final String[] SORTS = {"Recent", "Most fights", "A-Z"};
    private static int view, sort, kitSel;
    private static String query = "";
    /** Player folders that are open (group keys), kept while the game runs. */
    private static final java.util.Set<String> OPEN = new java.util.HashSet<>();
    private static boolean confirmClear;

    @Override public String title() { return "Fights"; }

    @Override public Theme.Icon icon() { return Theme.Icon.FILM; }

    @Override public String subtitle() { return "Your fights, in a folder per player · click a result to correct it, right-click to delete"; }

    static void watch3d(MenuScreen s, FightRecord f) {
        String why = Replay3D.open(f, s);
        if (why != null) s.toast(why);
    }

    /** The 3D replay with the coach talking you through it. */
    static void watchCoached(MenuScreen s, FightRecord f) {
        String why = Replay3D.openCoached(f, s);
        if (why != null) s.toast(why);
    }

    /** Copies a link to this fight on the stats page. */
    static void page(MenuScreen s, FightRecord f) {
        if (vantage.share.ShareLinks.share(vantage.share.ShareLinks.fight(f), "Fight")) s.toast("Link copied. Paste it anywhere.");
    }

    /** The kits your saved fights were tagged with, in the coach's order: the kit filter's chips. */
    private static List<vantage.coach.CoachMode> kitsPlayed() {
        List<vantage.coach.CoachMode> out = new ArrayList<>();
        for (vantage.coach.CoachMode m : vantage.coach.CoachMode.values())
            for (FightRecord f : Store.fights()) if (m.name().equals(f.mode)) { out.add(m); break; }
        return out;
    }

    /** One player's folder: every fight against them (newest first), under the name they had in the newest one. */
    record Group(String key, String name, List<FightRecord> fights, int wins, int losses, long last) {}

    private static String groupKey(FightRecord f) {
        return f.opponentUuid != null && !f.opponentUuid.isBlank() ? f.opponentUuid : f.opponent.toLowerCase(java.util.Locale.ROOT);
    }

    private static List<Group> groups(List<FightRecord> list) {
        java.util.LinkedHashMap<String, List<FightRecord>> by = new java.util.LinkedHashMap<>();
        for (FightRecord f : list) by.computeIfAbsent(groupKey(f), k -> new ArrayList<>()).add(f);
        List<Group> out = new ArrayList<>();
        for (var e : by.entrySet()) {
            List<FightRecord> fs = e.getValue();
            int w = 0, lo = 0;
            long last = 0;
            for (FightRecord f : fs) {
                if (f.result == FightRecord.WIN) w++;
                if (f.result == FightRecord.LOSS) lo++;
                last = Math.max(last, f.start);
            }
            out.add(new Group(e.getKey(), fs.get(0).opponent, fs, w, lo, last));
        }
        switch (sort) {
            case 1 -> out.sort((a, b) -> b.fights().size() != a.fights().size() ? b.fights().size() - a.fights().size() : Long.compare(b.last(), a.last()));
            case 2 -> out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
            default -> out.sort((a, b) -> Long.compare(b.last(), a.last()));
        }
        return out;
    }

    private static boolean shown(FightRecord f) {
        if (!query.isBlank() && !f.opponent.toLowerCase(java.util.Locale.ROOT).contains(query.toLowerCase(java.util.Locale.ROOT).trim())) return false;
        if (kitSel > 0) {
            List<vantage.coach.CoachMode> kits = kitsPlayed();
            if (kitSel <= kits.size() && !kits.get(kitSel - 1).name().equals(f.mode)) return false;
        }
        return switch (filter) {
            case 1 -> f.result == FightRecord.WIN;
            case 2 -> f.result == FightRecord.LOSS;
            case 3 -> f.start >= Store.SESSION_START;
            default -> true;
        };
    }

    @Override public void build(MenuScreen s, Layout l) {
        // view and search, then result and sort, then the kits you've played
        l.row(new Widgets.Chips(VIEWS, () -> view, i -> { view = i; s.requestRebuild(); }),
                new Widgets.TextBox("fights.search", "Search players", () -> query, q -> { query = q; s.requestRebuild(); }));
        if (view == 0) l.row(new Widgets.Chips(FILTERS, () -> filter, i -> { filter = i; s.requestRebuild(); }),
                new Widgets.Chips(SORTS, () -> sort, i -> { sort = i; s.requestRebuild(); }));
        else l.add(new Widgets.Chips(FILTERS, () -> filter, i -> { filter = i; s.requestRebuild(); }));
        List<vantage.coach.CoachMode> kits = kitsPlayed();
        if (kitSel > kits.size()) kitSel = 0;
        if (kits.size() > 1) {
            String[] names = new String[kits.size() + 1];
            names[0] = "All kits";
            for (int i = 0; i < kits.size(); i++) names[i + 1] = kits.get(i).label;
            l.add(new Widgets.Chips(names, () -> kitSel, i -> { kitSel = i; s.requestRebuild(); }));
        }
        l.gap(4);
        if (view == 0) { byPlayer(s, l); return; }
        List<FightRecord> list = new ArrayList<>();
        for (FightRecord f : Store.fights()) if (shown(f)) list.add(f);
        int[] r = Store.record(filter == 3);
        // wide: Manage on top and the fights two to a row; else Manage beside the list when there's room
        boolean wide = l.fullWidth() >= 600;
        boolean side = !wide && !Store.fights().isEmpty() && l.fullWidth() >= 360;
        Layout main = l, tools = l;
        Layout[] cols = null;
        if (side) {
            cols = l.split(0.74f);
            main = cols[0];
            tools = cols[1];
        }
        if (wide && !Store.fights().isEmpty()) manageWide(s, l);
        main.card(list.size() + (list.size() == 1 ? " fight" : " fights"), r[0] + "W " + r[1] + "L");
        if (list.isEmpty()) main.add(new Widgets.Note(() -> filter == 0 ? "No fights yet. Hit a player to start one." : "No fights match this filter."));
        int max = Math.min(100, list.size());
        if (wide) {
            for (int i = 0; i < max; i += 2)
                main.row(new FightRow(list.get(i), s, true), i + 1 < max ? new FightRow(list.get(i + 1), s, true) : new Layout.Spacer(34));
        } else {
            for (int i = 0; i < max; i++) main.add(new FightRow(list.get(i), s, true));
        }
        if (list.size() > max) main.add(new Widgets.Note(() -> "Showing the latest 100."));
        main.end();

        if (!wide && !Store.fights().isEmpty()) {
            Runnable deleteAll = () -> {
                if (!confirmClear) { confirmClear = true; s.requestRebuild(); return; }
                confirmClear = false;
                Store.clearFights();
                s.toast("Every fight was deleted.");
                s.requestRebuild();
            };
            Runnable shareAll = () -> {
                if (vantage.share.ShareLinks.share(vantage.share.ShareLinks.stats(filter == 3), "Stats")) s.toast("Stats link copied.");
            };
            if (side) {
                // compact column beside the list: one button each, always next to your fights
                tools.card("Manage");
                tools.add(new Widgets.Button("Share stats", Theme.Icon.PAGE, true, shareAll));
                tools.add(new Widgets.Note(() -> "Copies a link with every fight shown here."));
                tools.add(new Widgets.Button(() -> confirmClear ? "Sure? Click again" : "Delete all", Theme.Icon.TRASH, false,
                        () -> true, deleteAll));
                tools.add(new Widgets.Note(() -> "Right-click a fight to delete just that one."));
                tools.end();
            } else {
                tools.card("Manage");
                tools.add(new Widgets.ActionRow("Delete every fight", "Removes all saved fights and their replays. Opponents are kept.",
                        confirmClear ? "Sure?" : "Delete", false, deleteAll));
                tools.add(new Widgets.ActionRow("Share all stats", "Copies a link to your stats page with every fight shown here",
                        "Copy link", false, shareAll));
                tools.end();
            }
        }
        if (cols != null) l.join(cols);
    }

    /** Wide page: share and delete side by side above the list. */
    private static void manageWide(MenuScreen s, Layout l) {
        l.card("Manage", "right-click a fight to delete just that one");
        l.row(new Widgets.Button("Share stats", Theme.Icon.PAGE, true, () -> {
                    if (vantage.share.ShareLinks.share(vantage.share.ShareLinks.stats(filter == 3), "Stats")) s.toast("Stats link copied.");
                }),
                new Widgets.Button(() -> confirmClear ? "Sure? Click again" : "Delete all", Theme.Icon.TRASH, false, () -> true, () -> {
                    if (!confirmClear) { confirmClear = true; s.requestRebuild(); return; }
                    confirmClear = false;
                    Store.clearFights();
                    s.toast("Every fight was deleted.");
                    s.requestRebuild();
                }));
        l.end();
    }

    /** Fights in a folder per player: click a folder to open it and see every fight against them. */
    private static void byPlayer(MenuScreen s, Layout l) {
        List<FightRecord> list = new ArrayList<>();
        for (FightRecord f : Store.fights()) if (shown(f)) list.add(f);
        List<Group> gs = groups(list);
        boolean wide = l.wide();
        if (wide && !Store.fights().isEmpty()) manageWide(s, l);
        int w = 0, lo = 0;
        for (FightRecord f : list) { if (f.result == FightRecord.WIN) w++; if (f.result == FightRecord.LOSS) lo++; }
        l.card(gs.size() + (gs.size() == 1 ? " player" : " players") + " · " + list.size() + (list.size() == 1 ? " fight" : " fights"),
                w + "W " + lo + "L · click a player to open their fights");
        if (gs.isEmpty()) l.add(new Widgets.Note(() -> Store.fights().isEmpty() ? "No fights yet. Hit a player to start one."
                : !query.isBlank() ? "No player matches \"" + query.trim() + "\"." : "No fights match this filter."));
        for (Group g : gs) {
            boolean open = OPEN.contains(g.key()) || gs.size() == 1;
            l.add(new Folder(g, open, s));
            if (!open) continue;
            int max = Math.min(50, g.fights().size());
            if (wide) {
                for (int i = 0; i < max; i += 2)
                    l.row(new FightRow(g.fights().get(i), s, true), i + 1 < max ? new FightRow(g.fights().get(i + 1), s, true) : new Layout.Spacer(34));
            } else {
                for (int i = 0; i < max; i++) l.add(new FightRow(g.fights().get(i), s, true));
            }
            if (g.fights().size() > max) l.add(new Widgets.Note(() -> "Showing the latest 50 against " + g.name() + "."));
            l.gap(4);
        }
        l.end();
    }

    /** A player's folder: their initial, name, fights, record and when you last fought; click to open or close. */
    static final class Folder extends Widget {
        final Group g;
        final boolean open;
        final MenuScreen s;

        Folder(Group g, boolean open, MenuScreen s) {
            super(28);
            this.g = g;
            this.open = open;
            this.s = s;
        }

        @Override public void render(Ctx c) {
            Theme.card(c.g, x, y, w, h, hoverColor(c, open ? Theme.ROW_HOVER : Theme.ROW, Theme.ROW_HOVER), hover > 0.5f);
            int rec = g.wins() > g.losses() ? Theme.GOOD : g.wins() < g.losses() ? Theme.BAD : Theme.LABEL;
            Theme.leftEdge(c.g, x, y, w, h, 2, open ? Theme.accent() : rec);
            Theme.text(c.g, c.font, open ? "\u25bc" : "\u25b6", x + 8, y + 10, Theme.LABEL);
            // a badge with their first letter, tinted by your record against them
            Theme.box(c.g, x + 20, y + 5, 18, 18, Theme.fade(rec, 0.3f));
            String init = g.name().isEmpty() ? "?" : g.name().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
            Theme.centered(c.g, c.font, init, x + 29, y + 10, Theme.TEXT);
            int n = g.fights().size();
            Theme.text(c.g, c.font, Theme.fit(c.font, g.name(), w / 2 - 50), x + 46, y + 5, Theme.TEXT);
            java.util.Set<String> kits = new java.util.LinkedHashSet<>();
            for (FightRecord f : g.fights()) { String k = kitLabel(f); if (k != null) kits.add(k); }
            String sub = n + (n == 1 ? " fight" : " fights") + (kits.isEmpty() ? "" : " \u00b7 " + String.join(", ", kits));
            Theme.text(c.g, c.font, Theme.fit(c.font, sub, w / 2 - 50), x + 46, y + 16, Theme.DIM);
            String record = g.wins() + "W " + g.losses() + "L";
            Theme.right(c.g, c.font, record, x + w - 8, y + 5, rec);
            Theme.right(c.g, c.font, "last " + Theme.ago(g.last()), x + w - 8, y + 16, Theme.fade(Theme.DIM, 0.8f));
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            if (open) OPEN.remove(g.key()); else OPEN.add(g.key());
            clickSound();
            s.requestRebuild();
            return true;
        }

        @Override public String tooltip(Ctx c) { return open ? "Click to close" : "Click to see every fight against " + g.name(); }
    }

    /** The gamemode the fight was tagged with, or null for older fights. */
    static String kitLabel(FightRecord f) {
        if (f.mode == null) return null;
        try { return vantage.coach.CoachMode.valueOf(f.mode).label; } catch (IllegalArgumentException e) { return null; }
    }

    /** The coach's line under a fight: why you lost, or what to work on. */
    static String note(FightRecord f) {
        if (f.review != null && !f.review.isBlank()) return "Why: " + f.review;
        if (f.workOn != null && !f.workOn.isBlank()) return "Work on: " + f.workOn;
        return null;
    }

    /** One fight: result, opponent, key stats, and replay buttons. */
    static final class FightRow extends Widget {
        private static final int WIDE_BW = 46, SLIM_BW = 18;
        final FightRecord f;
        final MenuScreen s;
        final boolean deletable;
        private final vantage.ui.Fmt reachFmt = new vantage.ui.Fmt();

        FightRow(FightRecord f, MenuScreen s, boolean deletable) {
            super(note(f) != null ? 46 : 34);
            this.f = f;
            this.s = s;
            this.deletable = deletable;
        }

        /** Narrow rows (list beside the Manage column) get icon-only buttons; the tooltips still say what they do. */
        private boolean slim() { return w < 340; }

        private int bw() { return slim() ? SLIM_BW : WIDE_BW; }

        private int bx(int i) { return x + w - 6 - (3 - i) * (bw() + 3); }

        @Override public void render(Ctx c) {
            Theme.card(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER), hover > 0.5f);
            Theme.leftEdge(c.g, x, y, w, h, 2, f.resultColor());
            boolean resHot = Theme.inside(c.mx, c.my, x + 6, y + 5, 40, 12);
            Theme.box(c.g, x + 6, y + 5, 40, 12, Theme.fade(f.resultColor(), resHot ? 0.45f : 0.25f));
            Theme.centered(c.g, c.font, f.resultText(), x + 26, y + 7, f.resultColor());
            int tx = x + 52, maxW = bx(0) - tx - 6;
            String kit = kitLabel(f);
            String ago = Theme.ago(f.start);
            // the name keeps clear of the "10m ago" on its right
            Theme.text(c.g, c.font, Theme.fit(c.font, f.opponent + (kit == null ? "" : " \u00b7 " + kit), maxW - Theme.width(c.font, ago) - 6), tx, y + 6, Theme.TEXT);
            String stats = slim()
                    ? f.hitsDealt + " hits · " + (f.accuracy() < 0 ? "-" : f.accuracy() + "%") + " · "
                    + reachFmt.of("%.2f", f.reachAvg) + " reach · " + Theme.clock(f.durationMs)
                    : f.hitsDealt + " hits · " + (f.accuracy() < 0 ? "-" : f.accuracy() + "%") + " acc · "
                    + reachFmt.of("%.2f", f.reachAvg) + " reach · " + f.bestCombo + " combo · " + Theme.clock(f.durationMs);
            Theme.text(c.g, c.font, Theme.fit(c.font, stats, maxW), tx, y + 19, Theme.DIM);
            String note = note(f);
            if (note != null) {
                Theme.text(c.g, c.font, Theme.fit(c.font, note, w - (tx - x) - 8), tx, y + 32,
                        f.review != null && !f.review.isBlank() ? Theme.WARN : Theme.INFO);
            }
            Theme.right(c.g, c.font, ago, bx(0) - 6, y + 6, Theme.fade(Theme.DIM, 0.8f));
            button(c, 0, "Coach", Theme.Icon.BULB, f.has3d());
            button(c, 1, "3D", Theme.Icon.PLAY, f.has3d());
            button(c, 2, "Link", Theme.Icon.PAGE, true);
        }

        private void button(Ctx c, int i, String text, Theme.Icon icon, boolean enabled) {
            int bx = bx(i), by = y + 9, BW = bw();
            boolean hot = enabled && Theme.inside(c.mx, c.my, bx, by, BW, 16);
            int bg = !enabled ? Theme.fade(Theme.CONTROL, 0.5f) : i == 0 ? (hot ? Theme.lighten(Theme.accent()) : Theme.accent()) : hot ? Theme.lighten(Theme.CONTROL) : Theme.CONTROL;
            Theme.box(c.g, bx, by, BW, 16, bg);
            int col = enabled ? Theme.TEXT : Theme.OFF;
            if (slim()) {
                Theme.icon(c.g, icon, bx + (BW - 8) / 2, by + 4, col);
            } else {
                Theme.icon(c.g, icon, bx + 5, by + 4, col);
                Theme.text(c.g, c.font, text, bx + 15, by + 4, col);
            }
        }

        @Override public boolean click(Ctx c, int b) {
            if (b == 1 && deletable) {
                int i = Store.fights().indexOf(f);
                if (i >= 0) {
                    Store.removeFight(i);
                    s.toast("Deleted the fight against " + f.opponent + ".");
                    s.requestRebuild();
                }
                return true;
            }
            if (b != 0) return false;
            if (Theme.inside(c.mx, c.my, x + 6, y + 5, 40, 12)) {
                f.cycleResult();
                Store.touch();
                clickSound();
                return true;
            }
            int by = y + 9, BW = bw();
            if (Theme.inside(c.mx, c.my, bx(0), by, BW, 16) && f.has3d()) { clickSound(); watchCoached(s, f); return true; }
            if (Theme.inside(c.mx, c.my, bx(1), by, BW, 16) && f.has3d()) { clickSound(); watch3d(s, f); return true; }
            if (Theme.inside(c.mx, c.my, bx(2), by, BW, 16)) { clickSound(); page(s, f); return true; }
            return false;
        }

        @Override public String tooltip(Ctx c) {
            int by = y + 9, BW = bw();
            if (Theme.inside(c.mx, c.my, x + 6, y + 5, 40, 12)) return "Click to correct the result (ended, win, loss)";
            if (Theme.inside(c.mx, c.my, bx(0), by, BW, 16))
                return f.has3d() ? "Coach replay: the 3D replay with every coach tip, mistake and good play on the timeline" : "This fight was recorded before 3D replays existed";
            if (Theme.inside(c.mx, c.my, bx(1), by, BW, 16))
                return f.has3d() ? "Watch the fight in 3D, in the world" : "This fight was recorded before 3D replays existed";
            if (Theme.inside(c.mx, c.my, bx(2), by, BW, 16)) return "Copy a link to this fight's stats page to send to friends";
            if (note(f) != null && c.my >= y + 30) {
                String t = "";
                if (f.review != null && !f.review.isBlank()) t += "Why you lost: " + f.review;
                if (f.workOn != null && !f.workOn.isBlank()) t += (t.isEmpty() ? "" : "\n") + "Work on: " + f.workOn;
                return t;
            }
            return null;
        }
    }
}
