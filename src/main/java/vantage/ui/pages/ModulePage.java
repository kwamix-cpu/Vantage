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

    @Override public String title() { return m.displayName(); }

    @Override public Theme.Icon icon() { return m.icon(); }

    @Override public String subtitle() { return m.description; }

    @Override public void build(MenuScreen s, Layout l) {
        // two columns: on/off and what it shows on the left, look and placement on the right
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card(null);
        a.add(Widgets.option(m.enabled));
        a.end();

        if (!m.ownOptions().isEmpty()) {
            // in the left column, under the on/off switch: added to the page's own layout, these rows ran
            // across both columns from the top and drew over the Look settings
            a.card("What it shows");
            for (Option<?> o : m.ownOptions()) a.add(Widgets.option(o));
            a.end();
        }

        b.card("Look");
        b.add(Widgets.option(m.scale));
        b.add(Widgets.option(m.color));
        b.add(Widgets.option(m.background));
        b.add(Widgets.option(m.opacity));
        b.add(Widgets.option(m.shadow));
        b.end();

        b.card("Placement");
        b.add(Widgets.option(m.anchor));
        b.row(new Widgets.Button("Move on screen", Theme.Icon.MOVE, true, () -> Mc.setScreen(new HudEditorScreen(s))),
                new Widgets.Button("Reset placement", Theme.Icon.RESET, false, () -> { m.resetLayout(); s.toast(m.name + " is back in its starting place."); }));
        l.join(a, b);
    }
}
