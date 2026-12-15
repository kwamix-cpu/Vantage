package vantage.ui.pages;

import vantage.config.Option;
import vantage.config.Prefs;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

/** FPS boosts (1.3.5-beta.19): Vantage's own, and one click to turn down the game's costliest settings. */
final class PerformancePage extends Page {
    private static String result;

    @Override public String title() { return "FPS boost"; }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public void build(MenuScreen s, Layout l) {
        Layout[] c = l.columns();
        Layout a = c[0];
        a.card("FPS boost", "only changes what you see");
        Option<?>[] options = {Prefs.Performance.BACKGROUND_FPS, Prefs.Performance.BACKGROUND_LIMIT,
                Prefs.Performance.ENTITY_CULL, Prefs.Performance.ENTITY_DISTANCE,
                Prefs.Performance.PARTICLE_CULL, Prefs.Performance.PARTICLE_DISTANCE,
                Prefs.Performance.NAMETAG_CULL, Prefs.Performance.NAMETAG_DISTANCE};
        for (Option<?> o : options) a.add(Widgets.option(o));
        a.add(new Widgets.ActionRow("Game settings for FPS", "Clouds and entity shadows off, fewer particles, no biome blend",
                "Apply", true, () -> result = vantage.perf.Performance.applyPreset()));
        a.add(new Widgets.Note(() -> result == null
                ? "Vantage badges cost a little too: turn them off on the Nametags card if you need every frame."
                : result));
        a.end();
        l.join(c);
    }
}
