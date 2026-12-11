package vantage.ui;

import vantage.config.Option;
import vantage.hud.Hud;
import vantage.hud.HudModule;
import vantage.ui.pages.ModulePage;
import vantage.ui.pages.Pages;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the menu shows while something is typed in the search box: every setting whose name or description
 * matches, grouped by the page it lives on, as the same working rows (switches, sliders, pickers) as there.
 */
final class SearchPage extends Page {
    private final String query;
    private int found;

    SearchPage(String query) { this.query = query.trim(); }

    @Override public String title() { return "Search"; }

    @Override public Theme.Icon icon() { return Theme.Icon.SEARCH; }

    @Override public String subtitle() {
        return found == 0 ? "Nothing matches \"" + query + "\"" : found + (found == 1 ? " setting matches" : " settings match") + " \"" + query + "\" · Esc clears";
    }

    @Override public void build(MenuScreen s, Layout l) {
        String q = query.toLowerCase(Locale.ROOT);
        found = 0;
        List<Page> sources = new ArrayList<>(Pages.main());
        for (HudModule m : Hud.MODULES) sources.add(new ModulePage(m));
        java.util.Set<Option<?>> seen = new java.util.HashSet<>();
        for (Page p : sources) {
            List<Widget> rows = new ArrayList<>();
            try {
                List<Widget> all = new ArrayList<>();
                p.build(s, new Layout(all, net.minecraft.client.Minecraft.getInstance().font, 0, 0, l.width()));
                for (Widget w : all) {
                    if (!(w instanceof Widgets.LabelRow r) || r.option == null || !seen.add(r.option)) continue;
                    Option<?> o = r.option;
                    if (o.label.toLowerCase(Locale.ROOT).contains(q) || o.description.toLowerCase(Locale.ROOT).contains(q)
                            || p.title().toLowerCase(Locale.ROOT).contains(q)) rows.add(w);
                }
            } catch (RuntimeException e) {
                continue;   // a page that can't be built here (it needs the game world) just isn't searched
            }
            if (rows.isEmpty()) continue;
            found += rows.size();
            boolean module = p instanceof ModulePage;
            l.card(module ? "HUD › " + p.title() : p.title(), rows.size() + (rows.size() == 1 ? " match" : " matches"));
            for (Widget w : rows) {
                // descriptions stay visible: they're often what matched
                if (w instanceof Widgets.LabelRow r) r.compact = false;
                l.add(w);
            }
            l.end();
        }
        if (found == 0) {
            l.card(null);
            l.add(new Widgets.Note(() -> "No setting is called that. Try a shorter word, like \"reach\", \"colour\" or \"coach\"."));
            l.end();
        }
    }
}
