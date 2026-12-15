package vantage.ui;

import vantage.ui.pages.Pages;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * What the menu shows while something is typed in the search box: every setting whose name, description,
 * section or page matches, grouped by the page it lives on, as the same working rows (switches, sliders,
 * pickers) as there. 1.3.6-beta.20: every tab of Settings and Replays, and every page that opens from a card on
 * the HUD page (Nametags, Time & Weather, Hitboxes...), are searched; plurals and words run together match
 * ("nametags" finds "Nametag size"), every word typed has to match, and a page or section whose name matches
 * gets a button to open it.
 */
final class SearchPage extends Page {
    private final String query;
    private int found;

    SearchPage(String query) { this.query = query.trim(); }

    @Override public String title() { return "Search"; }

    @Override public Theme.Icon icon() { return Theme.Icon.SEARCH; }

    @Override public String subtitle() {
        return found == 0 ? "Nothing matches \"" + query + "\"" : found + (found == 1 ? " match" : " matches") + " for \"" + query + "\" · Esc clears";
    }

    /** A page to search: its name in results, how to make it, and how to open it. */
    private record Source(String name, String matchName, Supplier<Page> page, java.util.function.Consumer<MenuScreen> open) {}

    private static List<Source> sources() {
        List<Source> out = new ArrayList<>();
        for (Page p : Pages.main()) {
            List<Page> tabs = p.tabPages();
            if (tabs == null) {
                out.add(new Source(p.title(), p.title(), () -> p, s -> s.open(p)));
                continue;
            }
            List<String> names = p.tabs();
            for (int i = 0; i < tabs.size(); i++) {
                Page t = tabs.get(i);
                int tab = i;
                String name = names != null && i < names.size() ? names.get(i) : t.title();
                out.add(new Source(p.title() + " › " + name, p.title() + " " + name, () -> t, s -> { p.selectTab(tab); s.open(p); }));
            }
        }
        for (var e : Pages.cardPages()) {
            Supplier<Page> make = e.getValue();
            // "HUD" alone shouldn't list every element's settings, so only the element's own name is matched
            out.add(new Source("HUD › " + e.getKey(), e.getKey(), make, s -> s.open(make.get())));
        }
        return out;
    }

    @Override public void build(MenuScreen s, Layout l) {
        List<String[]> words = words(query);
        found = 0;
        if (words.isEmpty()) return;
        java.util.Set<Object> seen = new java.util.HashSet<>();
        for (Source src : sources()) {
            List<Widget> rows = new ArrayList<>();
            boolean pageHit = false;
            try {
                Page p = src.page().get();
                List<Widget> all = new ArrayList<>();
                p.build(s, new Layout(all, net.minecraft.client.Minecraft.getInstance().font, 0, 0, l.width()));
                String section = "";
                pageHit = matches(words, src.matchName());
                for (Widget w : all) {
                    if (w instanceof Widgets.Heading h) {
                        section = h.text;
                        if (!pageHit && matches(words, src.matchName() + " " + section)) pageHit = true;
                        continue;
                    }
                    if (!(w instanceof Widgets.LabelRow r)) continue;
                    // a setting shows once, on the first page it's on; buttons and read-outs by their text
                    Object id = r.option != null ? r.option : src.name() + "|" + r.label;
                    String text = r.label + " " + r.desc + " " + section + " " + src.matchName();
                    if (matches(words, text) && seen.add(id)) rows.add(w);
                }
            } catch (RuntimeException e) {
                continue;   // a page that can't be built here (it needs the game world) just isn't searched
            }
            if (rows.isEmpty() && !pageHit) continue;
            found += Math.max(1, rows.size());
            l.card(src.name(), rows.isEmpty() ? null : rows.size() + (rows.size() == 1 ? " match" : " matches"));
            l.add(new Widgets.ActionRow("Open " + src.name(), "Go to this page", "Open", rows.isEmpty(), () -> src.open().accept(s)));
            for (Widget w : rows) {
                // descriptions stay visible: they're often what matched
                if (w instanceof Widgets.LabelRow r) r.compact = false;
                l.add(w);
            }
            l.end();
        }
        if (found == 0) {
            l.card(null);
            l.add(new Widgets.Note(() -> "Nothing in Vantage matches that. Try a shorter word, like \"reach\", \"colour\" or \"coach\"."));
            l.end();
        }
    }

    // ------------------------------------------------------------------ matching

    /** Each word typed, as the forms it may match: itself, and without a plural ending. */
    static List<String[]> words(String q) {
        List<String[]> out = new ArrayList<>();
        for (String w : norm(q).split(" ")) {
            if (w.isEmpty()) continue;
            List<String> forms = new ArrayList<>();
            forms.add(w);
            if (w.length() > 3 && w.endsWith("ies")) forms.add(w.substring(0, w.length() - 3) + "y");
            if (w.length() > 3 && w.endsWith("es")) forms.add(w.substring(0, w.length() - 2));
            if (w.length() > 2 && w.endsWith("s")) forms.add(w.substring(0, w.length() - 1));
            // British and American spellings both work
            if (w.contains("colour")) forms.add(w.replace("colour", "color"));
            if (w.contains("color")) forms.add(w.replace("color", "colour"));
            if (w.contains("armour")) forms.add(w.replace("armour", "armor"));
            if (w.contains("armor")) forms.add(w.replace("armor", "armour"));
            out.add(forms.toArray(new String[0]));
        }
        return out;
    }

    /** True when every word matches somewhere in text, with or without the spaces in it ("name tag" = "nametag"). */
    static boolean matches(List<String[]> words, String text) {
        String t = norm(text), joined = t.replace(" ", "");
        for (String[] forms : words) {
            boolean any = false;
            for (String f : forms) if (t.contains(f) || joined.contains(f)) { any = true; break; }
            if (!any) return false;
        }
        return true;
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
