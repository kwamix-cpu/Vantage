package vantage.ui;

/** One page of the menu. Pages describe their content with a {@link Layout}; the screen draws it. */
public abstract class Page {
    public abstract String title();

    public abstract Theme.Icon icon();

    /** A short line under the title, or null. */
    public String subtitle() { return null; }

    public abstract void build(MenuScreen screen, Layout l);

    /** The menu size, before it is fitted to the screen. Every page uses the same size so the window never jumps. */
    public final int preferredWidth() { return 880; }

    public final int preferredHeight() { return 470; }

    /** A count shown next to the page in the sidebar, or null. */
    public String badge() { return null; }

    /** Tabs across the top of the page (the Mods page's categories), or null for the page's title instead. */
    public java.util.List<String> tabs() { return null; }

    public int selectedTab() { return 0; }

    public void selectTab(int i) {}

    /** The pages behind the tabs (Settings, Replays), for search; null when the tabs aren't separate pages. */
    public java.util.List<Page> tabPages() { return null; }

    /** Width of a panel fixed on the right of the page (the Mods page's config panel), 0 for none. */
    public int sideWidth() { return 0; }

    /** Builds the fixed right-hand panel; called when sideWidth() is above 0. */
    public void buildSide(MenuScreen screen, Layout l) {}

    /** Pages built from the saved fights (tiers, records) rebuild by themselves when a fight is saved while they're open. */
    public boolean showsFights() { return false; }
}
