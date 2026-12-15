package vantage.ui.pages;

import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;

import java.util.List;

/** A sidebar page made of a few pages, picked with the tabs across the top (Replays, Settings). */
class Tabbed extends Page {
    private final String title;
    private final Theme.Icon icon;
    private final String[] names;
    private final Page[] tabs;
    int tab;

    Tabbed(String title, Theme.Icon icon, String[] names, Page... tabs) {
        this.title = title;
        this.icon = icon;
        this.names = names;
        this.tabs = tabs;
    }

    @Override public String title() { return title; }

    @Override public Theme.Icon icon() { return icon; }

    @Override public List<String> tabs() { return List.of(names); }

    @Override public int selectedTab() { return tab; }

    @Override public void selectTab(int i) { tab = Math.max(0, Math.min(tabs.length - 1, i)); }

    @Override public List<Page> tabPages() { return List.of(tabs); }

    @Override public boolean showsFights() { return tabs[tab].showsFights(); }

    @Override public void build(MenuScreen s, Layout l) { tabs[tab].build(s, l); }

    /** Opens this page on a tab. */
    void openAt(MenuScreen s, int t) {
        selectTab(t);
        s.open(this);
    }
}
