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

    /** Pages built from the saved fights (tiers, records) rebuild by themselves when a fight is saved while they're open. */
    public boolean showsFights() { return false; }
}
