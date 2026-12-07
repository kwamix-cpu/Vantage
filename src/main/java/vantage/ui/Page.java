package vantage.ui;

/** One page of the menu. Pages describe their content with a {@link Layout}; the screen draws it. */
public abstract class Page {
    public abstract String title();

    public abstract Theme.Icon icon();

    /** A short line under the title, or null. */
    public String subtitle() { return null; }

    public abstract void build(MenuScreen screen, Layout l);
}
