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
    private static boolean confirmClear;

    @Override public String title() { return "Fights"; }

    @Override public Theme.Icon icon() { return Theme.Icon.FILM; }

    @Override public String subtitle() { return "Your saved fights · click a result to correct it, right-click to delete"; }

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

    private static boolean shown(FightRecord f) {
        return switch (filter) {
            case 1 -> f.result == FightRecord.WIN;
            case 2 -> f.result == FightRecord.LOSS;
            case 3 -> f.start >= Store.SESSION_START;
            default -> true;
        };
    }

    @Override public void build(MenuScreen s, Layout l) {
        l.add(new Widgets.Chips(FILTERS, () -> filter, i -> { filter = i; s.requestRebuild(); }));
        l.gap(4);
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
            Theme.box(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER));
            Theme.leftEdge(c.g, x, y, w, h, 2, f.resultColor());
            boolean resHot = Theme.inside(c.mx, c.my, x + 6, y + 5, 40, 12);
            Theme.box(c.g, x + 6, y + 5, 40, 12, Theme.fade(f.resultColor(), resHot ? 0.45f : 0.25f));
            Theme.centered(c.g, c.font, f.resultText(), x + 26, y + 7, f.resultColor());
            int tx = x + 52, maxW = bx(0) - tx - 6;
            String kit = kitLabel(f);
            Theme.text(c.g, c.font, Theme.fit(c.font, f.opponent + (kit == null ? "" : " \u00b7 " + kit), maxW), tx, y + 6, Theme.TEXT);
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
            Theme.right(c.g, c.font, Theme.ago(f.start), bx(0) - 6, y + 6, Theme.fade(Theme.DIM, 0.8f));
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
