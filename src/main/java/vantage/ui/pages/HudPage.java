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

    @Override public String subtitle() { return "Flip a switch to show or hide · click a card for its settings"; }

    private static final List<HudModule> FIGHT = List.of(Hud.PANEL, Hud.SUMMARY, Hud.DIRECTION, Hud.COMBO);
    private static final List<HudModule> HITS = List.of(Hud.HIT, Hud.REACH, Hud.HITREG, Hud.CPS);
    private static final List<HudModule> COACHING = List.of(Hud.COACH, Hud.HITMAP, Hud.AIMANGLE, Hud.PROFILE);
    private static final List<HudModule> STATUS = List.of(Hud.KEYS, Hud.ARMOR, Hud.EFFECTS, Hud.FPS);
    private static final List<HudModule> WORLD = List.of(Hud.COORDS, Hud.SPEED, Hud.DAY, Hud.SPRINT);
    private static final List<HudModule> INFO = List.of(Hud.CLOCK, Hud.PLAYTIME, Hud.SERVER, Hud.MEMORY);

    @Override public void build(MenuScreen s, Layout l) {
        int on = 0;
        for (HudModule m : Hud.MODULES) if (m.enabled.on()) on++;
        // Edit layout and Reset layout sit at the bottom of the sidebar, on every page
        section(s, l, "During a fight", on + " of " + Hud.MODULES.size() + " shown", FIGHT);
        section(s, l, "Hits and input", null, HITS);
        section(s, l, "Coaching", null, COACHING);
        section(s, l, "Keys and status", null, STATUS);
        section(s, l, "World and movement", null, WORLD);
        section(s, l, "Info", null, INFO);

        // anything not in a group above (a module added later) still gets a card
        List<HudModule> rest = new ArrayList<>(Hud.MODULES);
        rest.removeAll(FIGHT);
        rest.removeAll(HITS);
        rest.removeAll(COACHING);
        rest.removeAll(STATUS);
        rest.removeAll(WORLD);
        rest.removeAll(INFO);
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
     * A module card, like the mockup's HUD module tiles: the module's icon, name and an on/off switch along
     * the top, and a live preview of what it draws under them. Click the switch to show or hide it, anywhere
     * else for its settings.
     */
    static final class Tile extends Widget {
        static final int HEAD_H = 20, PREVIEW_H = 52;
        final HudModule m;
        final MenuScreen s;
        /** Switch position, kept across rebuilds so it still slides after a toggle. */
        static final java.util.Map<HudModule, Float> ANIM = new java.util.HashMap<>();
        float anim;

        Tile(HudModule m, MenuScreen s) {
            super(HEAD_H + PREVIEW_H);
            this.m = m;
            this.s = s;
            this.anim = ANIM.getOrDefault(m, m.enabled.on() ? 1f : 0f);
        }

        int switchX() { return x + w - 8 - 24; }

        boolean overSwitch(Ctx c) { return Theme.inside(c.mx, c.my, switchX() - 4, y, 32, HEAD_H); }

        @Override public void render(Ctx c) {
            boolean on = m.enabled.on(), hot = over(c), swHot = overSwitch(c);
            anim += ((on ? 1 : 0) - anim) * Math.min(1, c.dt * 14);
            ANIM.put(m, anim);

            Theme.card(c.g, x, y, w, h, hot && !swHot ? Theme.ROW_HOVER : Theme.ROW, hot);
            // the preview sits in a darker well under the title row
            int px = x + 6, py = y + HEAD_H, pw = w - 12, ph = PREVIEW_H - 6;
            Theme.box(c.g, px, py, pw, ph, 0x40000000);
            preview(c, px, py, pw, ph);
            if (anim < 0.99f) Theme.box(c.g, px, py, pw, ph, Theme.alpha(0x0C1219, Math.round((1 - anim) * 140)));

            Theme.icon(c.g, m.icon(), x + 7, y + 6, on ? Theme.accentSoft() : Theme.DIM);
            Theme.text(c.g, c.font, Theme.fit(c.font, m.name, w - 56), x + 19, y + 6, on ? Theme.TEXT : Theme.LABEL);
            Widgets.switchKnob(c.g, switchX(), y + 4, anim, true);
            if (hot && !swHot) Theme.icon(c.g, Theme.Icon.GEAR, x + w - 14, y + h - 14, Theme.LABEL);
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
            if (overSwitch(c)) { m.enabled.toggle(); s.requestRebuild(); }
            else s.open(new ModulePage(m));
            return true;
        }

        @Override public String tooltip(Ctx c) {
            return overSwitch(c) ? (m.enabled.on() ? "Click to hide " : "Click to show ") + m.name.toLowerCase() : m.description + " · click for settings";
        }
    }
}
