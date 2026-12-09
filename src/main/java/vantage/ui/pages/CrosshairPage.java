package vantage.ui.pages;

import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.crosshair.Crosshair;
import vantage.crosshair.CrosshairShapes;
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
        l.add(Widgets.option(Prefs.Crosshair.STATE_COLORS));
        l.add(Widgets.option(Prefs.Crosshair.DEFAULT_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.ON_PLAYER_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.CRIT_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.CRIT_ON_PLAYER_COLOR));
        l.add(Widgets.option(Prefs.Crosshair.TARGET_MOBS));
        l.end();

        l.card("Shape and size");
        l.add(Widgets.option(Prefs.Crosshair.SHAPE));
        l.add(Widgets.option(Prefs.Crosshair.SIZE));
        l.add(Widgets.option(Prefs.Crosshair.GAP));
        l.add(Widgets.option(Prefs.Crosshair.THICKNESS));
        l.add(Widgets.option(Prefs.Crosshair.CENTER_DOT));
        l.add(Widgets.option(Prefs.Crosshair.SCALE_WITH_GUI));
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

    /** The crosshair in each of its four states, side by side, enlarged when it fits. */
    static final class Preview extends Widget {
        static final String[] LABELS = {"Default", "On a player", "Crit ready", "Crit on a player"};

        Preview() { super(70); }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, Theme.ROW);
            int cell = w / 4;
            CrosshairShapes.Spans spans = Crosshair.spans(1, Prefs.Crosshair.GAP.i(), 0, 0);
            int extent = 1;
            for (int[] r : spans.outline()) extent = Math.max(extent, Math.max(Math.max(-r[0], r[2]), Math.max(-r[1], r[3])));
            for (int[] r : spans.fill()) extent = Math.max(extent, Math.max(Math.max(-r[0], r[2]), Math.max(-r[1], r[3])));
            int room = Math.min(cell, h - 14) / 2 - 3;
            float zoom = Math.min(2f, room / (float) extent);
            Crosshair.State[] states = Crosshair.State.values();
            for (int i = 0; i < 4; i++) {
                int cx = x + cell * i + cell / 2;
                int cy = y + 4 + (h - 14) / 2;
                c.g.push();
                c.g.translate(cx, cy);
                c.g.scale(zoom, zoom);
                Crosshair.paint(c.g, spans, Prefs.Crosshair.ENABLED.on() ? Crosshair.withOpacity(Crosshair.colour(states[i])) : Theme.DIM);
                c.g.pop();
                Theme.small(c.g, c.font, LABELS[i], cx - c.font.width(LABELS[i]) * 3 / 8, y + h - 10, Theme.DIM);
            }
        }
    }
}
