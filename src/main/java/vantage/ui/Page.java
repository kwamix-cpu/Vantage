package vantage.ui;

/** One page of the menu. Pages describe their content with a {@link Layout}; the screen draws it. */
public abstract class Page {
    public abstract String title();

    public abstract Theme.Icon icon();

    /** A short line under the title, or null. */
    public String subtitle() { return null; }

    public abstract void build(MenuScreen screen, Layout l);

    /** The menu size this page would like, before it is fitted to the screen. Most pages use the standard size. */
    public int preferredWidth() { return 592; }

    public int preferredHeight() { return 350; }

    /** Pages built from the saved fights (tiers, records) rebuild by themselves when a fight is saved while they're open. */
    public boolean showsFights() { return false; }
}
