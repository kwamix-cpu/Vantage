package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.compat.Gfx;
import vantage.ui.Theme;

/**
 * A one-line HUD element: a grey label and a value in the highlight colour, like "Speed 5.61 b/s".
 * The width follows a template of the longest value, so the panel doesn't twitch as numbers change.
 */
abstract class InfoLine extends HudModule {
    InfoLine(String id, String name, String description, int anchor, int offY) {
        this(id, name, description, anchor, -6, offY);
    }

    InfoLine(String id, String name, String description, int anchor, int offX, int offY) {
        super(id, name, description, false, anchor, offX, offY, true, 0);
    }

    /** The grey part in front, or "" for none. */
    abstract String label();

    /** The value now, or sample text in the menu preview. */
    abstract String value(boolean preview);

    /** The widest value this can show. */
    abstract String template();

    @Override public int width(Font f) {
        String l = label();
        return (l.isEmpty() ? 0 : Theme.width(f, l) + 4) + Theme.width(f, template()) + 10;
    }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() { return true; }

    /** The value shown in game, worked out at most once a tick (most are numbers formatted into text). */
    private String cached;
    private long cachedAt;

    private String shown(boolean preview) {
        if (preview) return value(true);
        long now = System.nanoTime();
        if (cached == null || now - cachedAt >= 50_000_000L) {
            cached = value(false);
            cachedAt = now;
        }
        return cached;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        String l = label(), v = shown(p);
        if (v == null) v = "-";
        int lw = l.isEmpty() ? 0 : Theme.width(f, l) + 4;
        int w = Math.max(width(f), lw + Theme.width(f, v) + 10);
        panel(g, w, 14, false);
        if (!l.isEmpty()) text(g, f, l, 5, 3, Theme.LABEL);
        text(g, f, v, 5 + lw, 3, highlight());
    }
}
