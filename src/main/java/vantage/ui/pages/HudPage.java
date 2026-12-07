package vantage.ui.pages;

import net.minecraft.client.Minecraft;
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

/** Every HUD module as a tile: switch it on or off, or open its settings. */
public final class HudPage extends Page {
    @Override public String title() { return "HUD"; }

    @Override public Theme.Icon icon() { return Theme.Icon.HUD; }

    @Override public String subtitle() { return "Click a module for its settings"; }

    @Override public void build(MenuScreen s, Layout l) {
        l.row(new Widgets.Button("Edit layout", Theme.Icon.MOVE, true, () -> Mc.setScreen(new HudEditorScreen(s))),
                new Widgets.Button("Reset layout", Theme.Icon.RESET, false, () -> { Hud.resetAllLayouts(); s.toast("Every module is back in its starting place."); }));
        l.gap(4);
        List<Widget> tiles = new ArrayList<>();
        for (HudModule m : Hud.MODULES) tiles.add(new Tile(m, s));
        l.grid(2, tiles);
    }

    /** A module: icon, name, description, on/off switch; click anywhere else for its settings. */
    static final class Tile extends Widget {
        final HudModule m;
        final MenuScreen s;
        float anim;

        Tile(HudModule m, MenuScreen s) {
            super(46);
            this.m = m;
            this.s = s;
            this.anim = m.enabled.on() ? 1 : 0;
        }

        java.util.List<String> lines = java.util.List.of();

        @Override public void measure(net.minecraft.client.gui.Font f) {
            lines = Theme.wrap(f, m.description, w - 70);
            h = 34 + lines.size() * 10;
        }

        int switchX() { return x + w - 32; }

        @Override public void render(Ctx c) {
            Theme.box(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER));
            boolean on = m.enabled.on();
            anim += ((on ? 1 : 0) - anim) * Math.min(1, c.dt * 16);
            Theme.box(c.g, x + 8, y + 8, 16, 16, on ? Theme.fade(m.highlight(), 0.25f) : Theme.CONTROL);
            Theme.icon(c.g, m.icon(), x + 12, y + 12, on ? m.highlight() : Theme.DIM);
            Theme.text(c.g, c.font, m.name, x + 30, y + 9, on ? Theme.TEXT : Theme.LABEL);
            for (int i = 0; i < lines.size(); i++) Theme.text(c.g, c.font, lines.get(i), x + 30, y + 20 + i * 10, Theme.DIM);
            Theme.text(c.g, c.font, m.scale.i() + "% · " + HudModule.ANCHORS[m.anchor.i()].toLowerCase(), x + 30, y + 22 + lines.size() * 10,
                    Theme.fade(Theme.DIM, 0.8f));
            Theme.box(c.g, switchX(), y + 9, 24, 12, Theme.mix(Theme.OFF, Theme.accent(), anim));
            Theme.box(c.g, switchX() + 2 + Math.round(anim * 12), y + 11, 8, 8, Theme.TEXT);
            Theme.icon(c.g, Theme.Icon.GEAR, x + w - 20, y + h - 14, over(c) ? Theme.LABEL : Theme.OFF);
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            clickSound();
            if (Theme.inside(c.mx, c.my, switchX() - 4, y + 4, 32, 20)) m.enabled.toggle();
            else s.open(new ModulePage(m));
            return true;
        }

    }
}
