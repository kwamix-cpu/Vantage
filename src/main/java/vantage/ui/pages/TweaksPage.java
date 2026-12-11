package vantage.ui.pages;

import vantage.config.Prefs;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/**
 * Small game tweaks (1.3.3-beta.22): toggle sprint and sneak, the time and weather you see, the hurt tint,
 * nametags, hitbox colours, chat and the scoreboard.
 */
public final class TweaksPage extends Page {
    @Override public String title() { return "Tweaks"; }

    @Override public Theme.Icon icon() { return Theme.Icon.SUN; }

    @Override public String subtitle() { return "Toggle sprint, time, weather, hurt tint, nametags, hitboxes and chat"; }

    @Override public void build(MenuScreen s, Layout l) {
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Movement", "set keys in Controls");
        a.add(Widgets.option(Prefs.Tweaks.TOGGLE_SPRINT));
        a.add(Widgets.option(Prefs.Tweaks.TOGGLE_SNEAK));
        a.add(Widgets.option(Prefs.Tweaks.SNEAK_OFF_FLYING));
        a.add(new Widgets.Note(() -> "Bind Toggle sprint and Toggle sneak under Vantage in Minecraft's Controls. The Sprint status HUD element shows which one is on."));
        a.end();

        a.card("Time and weather", "only you see it");
        a.add(Widgets.option(Prefs.Tweaks.TIME));
        a.add(Widgets.option(Prefs.Tweaks.TIME_OF_DAY));
        a.add(Widgets.option(Prefs.Tweaks.REAL_TIME));
        a.add(Widgets.option(Prefs.Tweaks.WEATHER));
        a.add(Widgets.option(Prefs.Tweaks.WEATHER_STRENGTH));
        a.end();

        a.card("Chat and scoreboard");
        a.add(Widgets.option(Prefs.Tweaks.STACK_CHAT));
        a.add(Widgets.option(Prefs.Tweaks.HIDE_SCORES));
        a.end();

        b.card("Hurt tint", "the flash when something takes damage");
        b.add(Widgets.option(Prefs.Tweaks.TINT));
        b.add(Widgets.option(Prefs.Tweaks.TINT_COLOR));
        b.add(Widgets.option(Prefs.Tweaks.TINT_OPACITY));
        b.end();

        b.card("Nametags");
        b.add(Widgets.option(Prefs.Tweaks.OWN_NAMETAG));
        b.add(Widgets.option(Prefs.Tweaks.HIDE_NAMETAGS));
        b.end();

        b.card("Hitboxes", "turn them on with F3 + B");
        b.add(Widgets.option(Prefs.Tweaks.HITBOX));
        b.add(Widgets.option(Prefs.Tweaks.HITBOX_COLOR));
        b.add(Widgets.option(Prefs.Tweaks.HITBOX_TARGET));
        b.add(Widgets.option(Prefs.Tweaks.HITBOX_HURT));
        b.add(Widgets.option(Prefs.Tweaks.HITBOX_EYES));
        b.end();
        l.join(a, b);
    }
}
