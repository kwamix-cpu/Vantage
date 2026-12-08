package vantage.ui.pages;

import net.minecraft.client.gui.Font;
import vantage.hud.Hud;
import vantage.hud.HudEditorScreen;
import vantage.hud.HudModule;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

import java.util.ArrayList;
import java.util.List;
import vantage.compat.Mc;

/**
 * The HUD: layout actions on top, then every module as a card with a live preview of what it draws,
 * grouped by what it's for. Click the switch to show or hide a module, anywhere else for its settings.
 */
public final class HudPage extends Page {
    @Override public String title() { return "HUD"; }

    @Override public Theme.Icon icon() { return Theme.Icon.HUD; }

    @Override public String subtitle() { return "Click a card for its settings · hover for what it does"; }

    private static final List<HudModule> FIGHT = List.of(Hud.PANEL, Hud.SUMMARY, Hud.DIRECTION, Hud.COMBO);
    private static final List<HudModule> HITS = List.of(Hud.HIT, Hud.REACH, Hud.HITREG, Hud.CPS);

    @Override public void build(MenuScreen s, Layout l) {
        int on = 0;
        for (HudModule m : Hud.MODULES) if (m.enabled.on()) on++;
        l.card("Layout", on + " of " + Hud.MODULES.size() + " shown");
        l.row(new Widgets.Button("Edit layout", Theme.Icon.MOVE, true, () -> Mc.setScreen(new HudEditorScreen(s))),
                new Widgets.Button("Reset layout", Theme.Icon.RESET, false, () -> { Hud.resetAllLayouts(); s.toast("Every module is back in its starting place."); }));
        l.end();

        section(s, l, "During a fight", FIGHT);
        section(s, l, "Hits and input", HITS);

        // anything not in a group above (a module added later) still gets a card
        List<HudModule> rest = new ArrayList<>(Hud.MODULES);
        rest.removeAll(FIGHT);
        rest.removeAll(HITS);
        if (!rest.isEmpty()) section(s, l, "More", rest);
    }

    private static void section(MenuScreen s, Layout l, String title, List<HudModule> modules) {
        l.card(title);
        List<Widget> tiles = new ArrayList<>();
        for (HudModule m : modules) tiles.add(new Tile(m, s));
        l.grid(2, tiles);
        l.end();
    }

    /** A module: a live preview on a little "screen", then its icon, name, size and placement, and a switch. */
    static final class Tile extends Widget {
        static final int PREVIEW_H = 46;
        final HudModule m;
        final MenuScreen s;
        /** Switch positions, kept across rebuilds so the switch still slides after a toggle. */
        static final java.util.Map<HudModule, Float> ANIM = new java.util.HashMap<>();
        float anim;

        Tile(HudModule m, MenuScreen s) {
            super(PREVIEW_H + 34);
            this.m = m;
            this.s = s;
            this.anim = ANIM.getOrDefault(m, m.enabled.on() ? 1f : 0f);
        }

        int switchX() { return x + w - 32; }
        int infoY() { return y + PREVIEW_H + 8; }

        @Override public void render(Ctx c) {
            boolean on = m.enabled.on(), hot = over(c);
            anim += ((on ? 1 : 0) - anim) * Math.min(1, c.dt * 16);
            ANIM.put(m, anim);
            int hl = m.highlight();

            // card
            Theme.box(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER));
            Theme.gloss(c.g, x, y, w, h);
            if (anim > 0.01f) Theme.topEdge(c.g, x, y, w, h, 2, Theme.fade(hl, anim));

            // preview "screen"
            int px = x + 5, py = y + 5, pw = w - 10, ph = PREVIEW_H;
            Theme.box(c.g, px, py, pw, ph, 0x70000000);
            Theme.boxPart(c.g, px, py, pw, ph, Theme.fade(hl, 0.10f), px, py, px + pw, py + ph / 2);
            preview(c, px, py, pw, ph);
            if (anim < 0.99f) {
                Theme.box(c.g, px, py, pw, ph, Theme.alpha(0x0B0D12, Math.round((1 - anim) * 170)));
                if (!on) Theme.centered(c.g, c.font, "Hidden", px + pw / 2, py + ph / 2 - 4, Theme.DIM);
            }

            // icon badge, name, size and anchor
            int iy = infoY();
            Theme.box(c.g, x + 6, iy, 18, 18, on ? Theme.fade(hl, 0.25f) : Theme.CONTROL);
            Theme.icon(c.g, m.icon(), x + 11, iy + 5, on ? hl : Theme.DIM);
            Theme.text(c.g, c.font, Theme.fit(c.font, m.name, switchX() - x - 36), x + 30, iy, on ? Theme.TEXT : Theme.LABEL);
            Theme.text(c.g, c.font, m.scale.i() + "% · " + HudModule.ANCHORS[m.anchor.i()].toLowerCase(), x + 30, iy + 10, Theme.DIM);

            // switch, and a gear that lights up on hover
            int sy = iy + 3;
            Theme.pill(c.g, switchX(), sy, 24, 12, Theme.mix(Theme.OFF, Theme.accent(), anim));
            Theme.pill(c.g, switchX() + 2 + Math.round(anim * 12), sy + 2, 8, 8, Theme.TEXT);
            if (hot && !overSwitch(c)) Theme.icon(c.g, Theme.Icon.GEAR, px + pw - 11, py + 3, Theme.LABEL);
        }

        /** The module's own drawing, scaled down to fit and centred. Never lets a drawing error break the menu. */
        private void preview(Ctx c, int px, int py, int pw, int ph) {
            Font f = c.font;
            int mw, mh;
            try {
                mw = Math.max(1, m.width(f));
                mh = Math.max(1, m.height(f));
            } catch (RuntimeException e) {
                return;
            }
            float sc = Math.min(1f, Math.min((pw - 8) / (float) mw, (ph - 8) / (float) mh));
            float dx = px + (pw - mw * sc) / 2f, dy = py + (ph - mh * sc) / 2f;
            c.g.push();
            c.g.translate(Math.round(dx), Math.round(dy));
            c.g.scale(sc, sc);
            try {
                m.draw(c.g, f, true);
            } catch (RuntimeException e) {
                // a module that needs the game world for its preview: just leave the screen empty
            } finally {
                c.g.pop();
            }
        }

        boolean overSwitch(Ctx c) { return Theme.inside(c.mx, c.my, switchX() - 4, infoY() - 1, 32, 20); }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            clickSound();
            if (overSwitch(c)) { m.enabled.toggle(); s.requestRebuild(); }
            else s.open(new ModulePage(m));
            return true;
        }

        @Override public String tooltip(Ctx c) { return m.description; }
    }
}
