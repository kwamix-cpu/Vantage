package vantage.ui.pages;

import net.minecraft.client.Minecraft;
import vantage.config.Option;
import vantage.hud.HudEditorScreen;
import vantage.hud.HudModule;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;
import vantage.compat.Mc;

/** Settings for one HUD module: its own options, then size, look and placement. */
public final class ModulePage extends Page {
    private final HudModule m;

    public ModulePage(HudModule m) { this.m = m; }

    @Override public String title() { return m.name; }

    @Override public Theme.Icon icon() { return m.icon(); }

    @Override public String subtitle() { return m.description; }

    @Override public void build(MenuScreen s, Layout l) {
        l.card(null);
        l.add(Widgets.option(m.enabled));
        l.end();

        if (!m.ownOptions().isEmpty()) {
            l.card("What it shows");
            for (Option<?> o : m.ownOptions()) l.add(Widgets.option(o));
            l.end();
        }

        l.card("Look");
        l.add(Widgets.option(m.scale));
        l.add(Widgets.option(m.color));
        l.add(Widgets.option(m.background));
        l.add(Widgets.option(m.opacity));
        l.add(Widgets.option(m.shadow));
        l.end();

        l.card("Placement");
        l.add(Widgets.option(m.anchor));
        l.row(new Widgets.Button("Move on screen", Theme.Icon.MOVE, true, () -> Mc.setScreen(new HudEditorScreen(s))),
                new Widgets.Button("Reset placement", Theme.Icon.RESET, false, () -> { m.resetLayout(); s.toast(m.name + " is back in its starting place."); }));
        l.end();
    }
}
