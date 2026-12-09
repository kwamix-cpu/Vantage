package vantage.ui.pages;

import vantage.config.BoolOption;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.crosshair.Crosshair;
import vantage.crosshair.CrosshairShapes;
import vantage.crosshair.CustomGrid;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

/** The crit-aware custom crosshair: a live preview of its four states, then colours, shape and outline. */
public final class CrosshairPage extends Page {
    @Override public String title() { return "Crosshair"; }

    @Override public Theme.Icon icon() { return Theme.Icon.CROSSHAIR; }

    @Override public String subtitle() { return "Changes colour on a player in reach and when your next hit would crit"; }

    @Override public void build(MenuScreen s, Layout l) {
        l.card(null);
        l.add(Widgets.option(Prefs.Crosshair.ENABLED));
        l.add(new Preview());
        l.end();

        l.card("Colours", "click a colour to pick any colour");
        l.add(Widgets.option(Prefs.Crosshair.OPACITY));
        l.add(Widgets.option(Prefs.Crosshair.DEFAULT_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.ON_PLAYER_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.CRIT_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.CRIT_ON_PLAYER_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.TARGET_MOBS));
        l.end();

        l.card("Shape and size");
        l.add(Widgets.option(Prefs.Crosshair.SHAPE));
        l.add(Widgets.option(Prefs.Crosshair.SIZE));
        l.add(Widgets.option(Prefs.Crosshair.VERTICAL_SIZE));
        l.add(Widgets.option(Prefs.Crosshair.GAP));
        l.add(Widgets.option(Prefs.Crosshair.THICKNESS));
        l.add(Widgets.option(Prefs.Crosshair.CENTER_DOT));
        l.add(Widgets.option(Prefs.Crosshair.SCALE_WITH_GUI));
        l.end();

        l.card("Draw your own", "left-click paints, right-click erases");
        l.add(new DrawGrid());
        l.row(new Widgets.Button("Use drawing", Theme.Icon.BRUSH, true, () -> {
                    Prefs.Crosshair.SHAPE.set(CUSTOM);
                    s.toast("Your crosshair is now the one you drew.");
                }),
                new Widgets.Button("Copy shape", Theme.Icon.PAGE, false, () -> {
                    if (Prefs.Crosshair.SHAPE.i() == CUSTOM) return;
                    CustomGrid.copyFrom(Crosshair.spans(1, Prefs.Crosshair.GAP.i(), 0, 0));
                    Prefs.Crosshair.CUSTOM_PIXEL.set(1);
                    Prefs.Crosshair.SHAPE.set(CUSTOM);
                    s.toast("Copied. Edit it in the grid.");
                }),
                new Widgets.Button("Reset", Theme.Icon.RESET, false, () -> Prefs.Crosshair.CUSTOM_GRID.reset()),
                new Widgets.Button("Clear", Theme.Icon.TRASH, false, CustomGrid::clear));
        l.add(Widgets.option(Prefs.Crosshair.CUSTOM_PIXEL));
        l.add(Widgets.option(Prefs.Crosshair.CUSTOM_MIRROR));
        l.end();

        l.card("Arms", "Cross, T and Circle + cross");
        l.add(Widgets.option(Prefs.Crosshair.ARM_TOP));
        l.add(Widgets.option(Prefs.Crosshair.ARM_BOTTOM));
        l.add(Widgets.option(Prefs.Crosshair.ARM_LEFT));
        l.add(Widgets.option(Prefs.Crosshair.ARM_RIGHT));
        l.end();

        l.card("Outline");
        l.add(Widgets.option(Prefs.Crosshair.OUTLINE));
        l.add(Widgets.option(Prefs.Crosshair.OUTLINE_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.OUTLINE_OPACITY));
        l.end();

        l.card("Hit flash");
        l.add(Widgets.option(Prefs.Crosshair.HIT_FLASH));
        l.add(Widgets.option(Prefs.Crosshair.FLASH_STYLE));
        l.add(Widgets.option(Prefs.Crosshair.FLASH_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.FLASH_MS));
        l.end();

        l.card("Vanilla");
        l.add(Widgets.option(Prefs.Crosshair.ATTACK_INDICATOR));
        l.row(new Widgets.Button("Reset crosshair", Theme.Icon.RESET, false, () -> {
            Settings.resetAll("crosshair.");
            s.toast("The crosshair is back to its default look.");
        }));
        l.end();
    }

    /** Index of the Custom shape in the Shape setting. */
    static final int CUSTOM = CrosshairShapes.CrosshairShape.CUSTOM.ordinal();

    /**
     * The drawing grid: one square per pixel of your crosshair, with guide lines through the centre.
     * Painting switches the crosshair to your drawing. Drag to paint or erase many squares.
     */
    static final class DrawGrid extends Widget {
        /** What a drag does: paint (true) or erase (false), decided by the click that started it. */
        boolean paint;
        int lastX = -1, lastY = -1;

        DrawGrid() { super(CustomGrid.N * 8 + 8); }

        int cell() { return Math.max(4, Math.min(8, (w - 8) / CustomGrid.N)); }

        int gx() { return x + (w - cell() * CustomGrid.N) / 2; }

        int gy() { return y + 4; }

        @Override public void render(Ctx c) {
            int n = CustomGrid.N, cs = cell(), gx = gx(), gy = gy();
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            c.g.fill(gx, gy, gx + n * cs, gy + n * cs, 0xFF101418);
            boolean[] cells = CustomGrid.cells();
            int col = Crosshair.colour(Crosshair.State.DEFAULT) | 0xFF000000;
            int hx = (c.mx - gx) / cs, hy = (c.my - gy) / cs;
            boolean hot = c.mx >= gx && c.my >= gy && hx < n && hy < n;
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    int px = gx + i * cs, py = gy + j * cs;
                    int bg = (i == n / 2 || j == n / 2) ? 0xFF1E262D : ((i + j) % 2 == 0 ? 0xFF161C21 : 0xFF13181C);
                    c.g.fill(px, py, px + cs - 1, py + cs - 1, cells[j * n + i] ? col : bg);
                }
            }
            if (hot) c.g.outline(gx + hx * cs - 1, gy + hy * cs - 1, cs + 1, cs + 1, Theme.accent());
        }

        @Override public boolean click(Ctx c, int b) {
            int[] at = at(c);
            if (at == null || (b != 0 && b != 1)) return false;
            paint = b == 0 && !CustomGrid.cells()[at[1] * CustomGrid.N + at[0]];
            lastX = lastY = -1;
            apply(at);
            return true;
        }

        @Override public void drag(Ctx c) {
            int[] at = at(c);
            if (at != null) apply(at);
        }

        @Override public void release(Ctx c) { lastX = lastY = -1; }

        void apply(int[] at) {
            if (at[0] == lastX && at[1] == lastY) return;
            lastX = at[0];
            lastY = at[1];
            CustomGrid.set(at[0], at[1], paint);
            if (Prefs.Crosshair.SHAPE.i() != CUSTOM) Prefs.Crosshair.SHAPE.set(CUSTOM);
        }

        int[] at(Ctx c) {
            int cs = cell(), gx = gx(), gy = gy();
            if (c.mx < gx || c.my < gy) return null;
            int i = (c.mx - gx) / cs, j = (c.my - gy) / cs;
            return i < CustomGrid.N && j < CustomGrid.N ? new int[]{i, j} : null;
        }

        @Override public String tooltip(Ctx c) {
            return at(c) != null ? "Left-click paints (or erases a filled square), right-click erases. Drag for more." : null;
        }
    }

    /**
     * The crosshair in each of its four states, side by side, enlarged when it fits, each with an on/off
     * switch under it (clicking anywhere in a state's column flips it too). An off state shows, dimmed,
     * what you'd see instead.
     */
    static final class Preview extends Widget {
        static final String[] LABELS = {"Default", "On a player", "Crit ready", "Crit on a player"};

        static final int BOTTOM = 32; // label and switch under each crosshair
        /** Smoothed switch positions, for the slide animation. */
        final float[] anim = new float[4];

        Preview() {
            super(92);
            for (int i = 1; i < 4; i++) anim[i] = option(i).on() ? 1f : 0f;
        }

        static BoolOption option(int i) {
            return i == 1 ? Prefs.Crosshair.ON_PLAYER : i == 2 ? Prefs.Crosshair.CRIT : i == 3 ? Prefs.Crosshair.CRIT_ON_PLAYER : null;
        }

        int switchX(int i) { return x + (w / 4) * i + (w / 4) / 2 - 12; }

        int switchY() { return y + h - 16; }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int cell = w / 4;
            CrosshairShapes.Spans spans = Crosshair.spans(1, Prefs.Crosshair.GAP.i(), 0, 0);
            int extent = 1;
            for (int[] r : spans.outline()) extent = Math.max(extent, Math.max(Math.max(-r[0], r[2]), Math.max(-r[1], r[3])));
            for (int[] r : spans.fill()) extent = Math.max(extent, Math.max(Math.max(-r[0], r[2]), Math.max(-r[1], r[3])));
            int room = Math.min(cell, h - BOTTOM) / 2 - 3;
            float zoom = Math.min(2f, room / (float) extent);
            Crosshair.State[] states = Crosshair.State.values();
            for (int i = 0; i < 4; i++) {
                int cx = x + cell * i + cell / 2;
                int cy = y + 3 + (h - BOTTOM) / 2;
                c.g.push();
                c.g.translate(cx, cy);
                c.g.scale(zoom, zoom);
                boolean on = Crosshair.enabled(states[i]);
                int col = Crosshair.withOpacity(Crosshair.colour(Crosshair.shown(states[i])));
                if (!on) col = Theme.fade(col, 0.35f);
                if (!Prefs.Crosshair.ENABLED.on()) col = Theme.DIM;
                Crosshair.paint(c.g, spans, col);
                c.g.pop();
                String label = LABELS[i];
                Theme.small(c.g, c.font, label, cx - c.font.width(label) * 3 / 8, y + h - BOTTOM + 4, on ? Theme.LABEL : Theme.DIM);
                if (i == 0) {
                    String always = "Always on";
                    Theme.small(c.g, c.font, always, cx - c.font.width(always) * 3 / 8, switchY() + 3, Theme.DIM);
                } else {
                    float target = on ? 1f : 0f;
                    anim[i] = Prefs.Appearance.ANIMATIONS.on() ? anim[i] + (target - anim[i]) * Math.min(1f, c.dt * 14f) : target;
                    Widgets.switchKnob(c.g, switchX(i), switchY(), anim[i], Prefs.Crosshair.ENABLED.on());
                }
            }
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            int i = Math.min(3, (c.mx - x) / Math.max(1, w / 4));
            BoolOption o = option(i);
            if (o == null) return false;
            o.toggle();
            clickSound();
            return true;
        }

        @Override public String tooltip(Ctx c) {
            int i = Math.min(3, (c.mx - x) / Math.max(1, w / 4));
            if (i == 0) return "The colour when nothing else applies";
            return option(i).on() ? "On: click to turn this colour off" : "Off: click to turn this colour on";
        }
    }
}
