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

    /** Room for three columns on screens that have it, so the page barely scrolls. */
    @Override public int preferredWidth() { return 880; }

    @Override public int preferredHeight() { return 470; }

    @Override public void build(MenuScreen s, Layout l) {
        // the switch and the four-state preview across the top
        l.card(null);
        l.add(Widgets.compact(Prefs.Crosshair.ENABLED));
        l.add(new Preview());
        l.end();

        // below: three columns when the menu is wide enough, else two
        boolean three = l.width() >= 600;
        Layout[] cols = l.split(three ? 0.34f : 0.5f);
        Layout draw = cols[0], look, shape;
        if (three) {
            Layout[] rest = cols[1].split(0.5f);
            look = rest[0];
            shape = rest[1];
        } else {
            look = cols[0];
            shape = cols[1];
        }

        draw.card("Draw your own", "right-click erases");
        draw.add(new DrawGrid());
        draw.row(new Widgets.Button("Use drawing", Theme.Icon.BRUSH, true, () -> {
                    Prefs.Crosshair.SHAPE.set(CUSTOM);
                    s.toast("Your crosshair is now the one you drew.");
                }),
                new Widgets.Button("Copy shape", Theme.Icon.PAGE, false, () -> {
                    if (Prefs.Crosshair.SHAPE.i() == CUSTOM) return;
                    CustomGrid.copyFrom(Crosshair.spans(1, Prefs.Crosshair.GAP.i(), 0, 0));
                    Prefs.Crosshair.CUSTOM_PIXEL.set(1);
                    Prefs.Crosshair.SHAPE.set(CUSTOM);
                    s.toast("Copied. Edit it in the grid.");
                }));
        draw.row(new Widgets.Button("Reset", Theme.Icon.RESET, false, () -> Prefs.Crosshair.CUSTOM_GRID.reset()),
                new Widgets.Button("Clear", Theme.Icon.TRASH, false, CustomGrid::clear));
        draw.add(Widgets.compact(Prefs.Crosshair.CUSTOM_PIXEL));
        draw.add(Widgets.compact(Prefs.Crosshair.CUSTOM_MIRROR));
        draw.end();

        // three columns: the outline sits under the drawing; two: at the end of the shape column
        if (three) outline(draw);

        look.card("Colours", "click to pick any colour");
        look.add(Widgets.compact(Prefs.Crosshair.OPACITY));
        look.add(Widgets.compact(Prefs.Crosshair.DEFAULT_COLOR));
        look.add(Widgets.compact(Prefs.Crosshair.ON_PLAYER_COLOR));
        look.add(Widgets.compact(Prefs.Crosshair.CRIT_COLOR));
        look.add(Widgets.compact(Prefs.Crosshair.CRIT_ON_PLAYER_COLOR));
        look.add(Widgets.compact(Prefs.Crosshair.TARGET_MOBS));
        look.end();

        look.card("Hit flash");
        look.add(Widgets.compact(Prefs.Crosshair.HIT_FLASH));
        look.add(Widgets.compact(Prefs.Crosshair.FLASH_STYLE));
        look.add(Widgets.compact(Prefs.Crosshair.FLASH_COLOR));
        look.add(Widgets.compact(Prefs.Crosshair.FLASH_MS));
        look.end();

        shape.card("Shape and size");
        shape.add(Widgets.compact(Prefs.Crosshair.SHAPE));
        shape.add(Widgets.compact(Prefs.Crosshair.SIZE));
        shape.add(Widgets.compact(Prefs.Crosshair.VERTICAL_SIZE));
        shape.add(Widgets.compact(Prefs.Crosshair.GAP));
        shape.add(Widgets.compact(Prefs.Crosshair.THICKNESS));
        shape.add(Widgets.compact(Prefs.Crosshair.CENTER_DOT));
        shape.add(Widgets.compact(Prefs.Crosshair.SCALE_WITH_GUI));
        shape.end();

        shape.card("Arms", "Cross, T, Circle + cross");
        shape.row(new ArmToggle("Top", Prefs.Crosshair.ARM_TOP), new ArmToggle("Bottom", Prefs.Crosshair.ARM_BOTTOM),
                new ArmToggle("Left", Prefs.Crosshair.ARM_LEFT), new ArmToggle("Right", Prefs.Crosshair.ARM_RIGHT));
        shape.end();

        if (!three) outline(shape);

        shape.card("Vanilla");
        shape.add(Widgets.compact(Prefs.Crosshair.ATTACK_INDICATOR));
        shape.row(new Widgets.Button("Reset crosshair", Theme.Icon.RESET, false, () -> {
            Settings.resetAll("crosshair.");
            s.toast("The crosshair is back to its default look.");
        }));
        shape.end();

        if (three) {
            cols[1].join(look, shape);
            l.join(cols[0], cols[1]);
        } else {
            l.join(cols[0], cols[1]);
        }

        // the colour and sound of each hit tier: the hit flash above, hit indicators and hit sounds all use them
        hitTiers(l);
    }

    /** Hit tiers, side by side when there's room. Lived on the Combat page before 1.3.2-beta.21. */
    static void hitTiers(Layout l) {
        l.card("Hit colours and sounds", "click a colour or sound to change it");
        l.add(Widgets.compact(Prefs.Combat.HIT_SOUNDS));
        java.util.List<Widget> rows = new java.util.ArrayList<>();
        for (vantage.combat.HitQuality q : vantage.combat.HitQuality.values()) rows.add(new CombatPage.TierRow(q));
        l.grid(l.width() >= 600 ? 2 : 1, rows);
        l.add(new Widgets.Note(() -> "Used by the crosshair's hit flash (Flash colour: Hit tier), the Hit indicator HUD and hit sounds."));
        l.end();
    }

    private static void outline(Layout l) {
        l.card("Outline");
        l.add(Widgets.compact(Prefs.Crosshair.OUTLINE));
        l.add(Widgets.compact(Prefs.Crosshair.OUTLINE_COLOR));
        l.add(Widgets.compact(Prefs.Crosshair.OUTLINE_OPACITY));
        l.end();
    }

    /** A small on/off pill for one arm, four to a row. */
    static final class ArmToggle extends Widget {
        final String label;
        final BoolOption o;

        ArmToggle(String label, BoolOption o) {
            super(18);
            this.label = label;
            this.o = o;
        }

        @Override public void render(Ctx c) {
            boolean on = o.on(), hot = over(c);
            Theme.pill(c.g, x, y, w, h, on ? (hot ? Theme.lighten(Theme.accent()) : Theme.accent()) : hot ? Theme.ROW_HOVER : Theme.CONTROL);
            if (on) Theme.gloss(c.g, x, y, w, h);
            Theme.centered(c.g, c.font, label, x + w / 2, y + 5, on ? Theme.TEXT : Theme.DIM);
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            o.toggle();
            clickSound();
            return true;
        }

        @Override public String tooltip(Ctx c) { return label + " arm: " + (o.on() ? "on" : "off") + ". Click to switch."; }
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

        @Override public void measure(net.minecraft.client.gui.Font f) { h = cell() * CustomGrid.N + 8; }

        int cell() { return Math.max(4, Math.min(8, (w - 8) / CustomGrid.N)); }

        int gx() { return x + (w - cell() * CustomGrid.N) / 2; }

        int gy() { return y + 4; }

        @Override public void render(Ctx c) {
            int n = CustomGrid.N, cs = cell(), gx = gx(), gy = gy();
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            // the empty board is one texture (441 separate squares every frame made the page stutter);
            // only the filled squares are drawn on top
            int size = n * cs;
            c.g.blit(board(cs), gx, gy, size, size, 0, 0, size, size, size, size, 0xFFFFFFFF);
            boolean[] cells = CustomGrid.cells();
            int col = Crosshair.colour(Crosshair.State.DEFAULT) | 0xFF000000;
            int hx = (c.mx - gx) / cs, hy = (c.my - gy) / cs;
            boolean hot = c.mx >= gx && c.my >= gy && hx < n && hy < n;
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    if (!cells[j * n + i]) continue;
                    int px = gx + i * cs, py = gy + j * cs;
                    c.g.fill(px, py, px + cs - 1, py + cs - 1, col);
                }
            }
            if (hot) c.g.outline(gx + hx * cs - 1, gy + hy * cs - 1, cs + 1, cs + 1, Theme.accent());
        }

        private static final java.util.Map<Integer, net.minecraft.resources.Identifier> BOARDS = new java.util.HashMap<>();

        /** The empty drawing board for squares cs pixels apart: checkered squares, centre lines, 1 px gaps. */
        static net.minecraft.resources.Identifier board(int cs) {
            return BOARDS.computeIfAbsent(cs, k -> {
                int n = CustomGrid.N, size = n * cs;
                int[] argb = new int[size * size];
                for (int y = 0; y < size; y++)
                    for (int x = 0; x < size; x++) {
                        int i = x / cs, j = y / cs;
                        boolean gap = x % cs == cs - 1 || y % cs == cs - 1;
                        argb[y * size + x] = gap ? 0xFF101418
                                : (i == n / 2 || j == n / 2) ? 0xFF1E262D : ((i + j) % 2 == 0 ? 0xFF161C21 : 0xFF13181C);
                    }
                return vantage.compat.Gfx.texture("crosshair_board_" + cs, size, size, argb);
            });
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

        static final int BOTTOM = 30; // label and switch under each crosshair
        /** Smoothed switch positions, for the slide animation. */
        final float[] anim = new float[4];

        Preview() {
            super(84);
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
                Theme.smallCentered(c.g, c.font, label, cx, y + h - BOTTOM + 4, on ? Theme.LABEL : Theme.DIM);
                if (i == 0) {
                    String always = "Always on";
                    Theme.smallCentered(c.g, c.font, always, cx, switchY() + 3, Theme.DIM);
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
