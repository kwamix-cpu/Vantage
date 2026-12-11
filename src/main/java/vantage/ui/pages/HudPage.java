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
 * The HUD: every module as a card with a live preview of what it draws,
 * grouped by what it's for. Click the switch to show or hide a module, anywhere else for its settings.
 */
public final class HudPage extends Page {
    @Override public String title() { return "HUD"; }

    @Override public Theme.Icon icon() { return Theme.Icon.HUD; }

    @Override public String subtitle() { return "Click a bar to show or hide · click a card for its settings"; }

    private static final List<HudModule> FIGHT = List.of(Hud.PANEL, Hud.SUMMARY, Hud.DIRECTION, Hud.COMBO);
    private static final List<HudModule> HITS = List.of(Hud.HIT, Hud.REACH, Hud.HITREG, Hud.CPS);
    private static final List<HudModule> COACHING = List.of(Hud.COACH, Hud.HITMAP, Hud.AIMANGLE, Hud.PROFILE);

    @Override public void build(MenuScreen s, Layout l) {
        int on = 0;
        for (HudModule m : Hud.MODULES) if (m.enabled.on()) on++;
        // Edit layout and Reset layout sit at the bottom of the sidebar, on every page
        section(s, l, "During a fight", on + " of " + Hud.MODULES.size() + " shown", FIGHT);
        section(s, l, "Hits and input", null, HITS);
        section(s, l, "Coaching", null, COACHING);

        // anything not in a group above (a module added later) still gets a card
        List<HudModule> rest = new ArrayList<>(Hud.MODULES);
        rest.removeAll(FIGHT);
        rest.removeAll(HITS);
        rest.removeAll(COACHING);
        if (!rest.isEmpty()) section(s, l, "More", null, rest);
    }

    private static void section(MenuScreen s, Layout l, String title, String right, List<HudModule> modules) {
        l.card(title, right);
        List<Widget> tiles = new ArrayList<>();
        for (HudModule m : modules) tiles.add(new Tile(m, s));
        // four across at the full menu size, so each group (four modules) is one row
        l.grid(l.width() >= 560 ? 4 : l.width() >= 390 ? 3 : 2, tiles);
        l.end();
    }

    /**
     * A module card: a live preview of what it draws on top, and a bar along the bottom with its name that
     * fills with the accent colour when it's shown. Click the bar to show or hide it, the preview for settings.
     */
    static final class Tile extends Widget {
        static final int PREVIEW_H = 52, BAR_H = 20;
        final HudModule m;
        final MenuScreen s;
        /** Bar fill, kept across rebuilds so it still fades after a toggle. */
        static final java.util.Map<HudModule, Float> ANIM = new java.util.HashMap<>();
        float anim;

        Tile(HudModule m, MenuScreen s) {
            super(PREVIEW_H + BAR_H);
            this.m = m;
            this.s = s;
            this.anim = ANIM.getOrDefault(m, m.enabled.on() ? 1f : 0f);
        }

        int barY() { return y + h - BAR_H; }

        boolean overBar(Ctx c) { return Theme.inside(c.mx, c.my, x, barY(), w, BAR_H); }

        @Override public void render(Ctx c) {
            boolean on = m.enabled.on(), hot = over(c), barHot = overBar(c);
            anim += ((on ? 1 : 0) - anim) * Math.min(1, c.dt * 14);
            ANIM.put(m, anim);
            int by = barY();

            // the card, lighter towards the top
            Theme.box(c.g, x, y, w, h, hot && !barHot ? Theme.ROW_HOVER : Theme.ROW);
            Theme.boxPart(c.g, x, y, w, h, 0x0AFFFFFF, x, y, x + w, y + PREVIEW_H / 2);
            Theme.boxPart(c.g, x, y, w, h, 0x08FFFFFF, x, y, x + w, y + PREVIEW_H / 4);
            preview(c, x, y, w, PREVIEW_H);
            if (anim < 0.99f) Theme.boxPart(c.g, x, y, w, h, Theme.alpha(0x11171C, Math.round((1 - anim) * 150)), x, y, x + w, by);
            if (hot && !barHot) Theme.icon(c.g, Theme.Icon.GEAR, x + w - 12, y + 4, Theme.LABEL);

            // the bar: accent when shown, grey when hidden
            int off = barHot ? Theme.lighten(Theme.CONTROL) : Theme.CONTROL;
            int onCol = barHot ? Theme.lighten(Theme.accent()) : Theme.accent();
            Theme.boxPart(c.g, x, y, w, h, Theme.mix(off, onCol, anim), x, by, x + w, y + h);
            if (anim > 0.5f) Theme.boxPart(c.g, x, y, w, h, 0x10FFFFFF, x, by, x + w, by + BAR_H / 2);
            Theme.icon(c.g, m.icon(), x + 6, by + 6, on ? 0xFFFFFFFF : Theme.DIM);
            Theme.text(c.g, c.font, Theme.fit(c.font, m.name, w - 22), x + 18, by + 6, on ? 0xFFFFFFFF : Theme.LABEL);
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
            float sc = Math.min(1f, Math.min((pw - 10) / (float) mw, (ph - 10) / (float) mh));
            float dx = px + (pw - mw * sc) / 2f, dy = py + (ph - mh * sc) / 2f;
            c.g.push();
            c.g.translate(Math.round(dx), Math.round(dy));
            c.g.scale(sc, sc);
            try {
                m.draw(c.g, f, true);
            } catch (RuntimeException e) {
                // a module that needs the game world for its preview: just leave it empty
            } finally {
                c.g.pop();
            }
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            clickSound();
            if (overBar(c)) { m.enabled.toggle(); s.requestRebuild(); }
            else s.open(new ModulePage(m));
            return true;
        }

        @Override public String tooltip(Ctx c) {
            return overBar(c) ? (m.enabled.on() ? "Click to hide " : "Click to show ") + m.name.toLowerCase() : m.description + " · click for settings";
        }
    }
}
