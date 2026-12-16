package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.config.ColorOption;
import vantage.config.IntOption;
import vantage.config.Option;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;
import vantage.compat.Gfx;

/**
 * One HUD element. Every module has the same base settings (on/off, position, size, background,
 * opacity, text shadow, colour) plus its own. Modules draw in their own unscaled space from (0, 0);
 * {@link Hud} moves and scales them onto the screen.
 *
 * Position is an anchor (one of nine screen points) plus an offset, so an element stays in its corner
 * or next to the crosshair at any window size or GUI scale.
 */
public abstract class HudModule {
    public static final String[] ANCHORS = {"Top left", "Top", "Top right", "Left", "Centre", "Right", "Bottom left", "Bottom", "Bottom right"};

    public final String id, name, description;
    public final BoolOption enabled;
    public final IntOption scale;
    public final ChoiceOption anchor;
    public final IntOption offX, offY;
    public final BoolOption background;
    public final IntOption opacity;
    public final BoolOption shadow;
    public final ColorOption color;
    private final List<Option<?>> own = new ArrayList<>();

    protected HudModule(String id, String name, String description, boolean on, int anchor, int offX, int offY,
                        boolean background, int defaultColor) {
        this.id = id;
        this.name = name;
        this.description = description;
        String p = "hud." + id + ".";
        this.enabled = new BoolOption(p + "enabled", "Show " + name.toLowerCase(), description, on);
        this.scale = new IntOption(p + "scale", "Size", "How big this element is", 100, 50, 300, 5, v -> v + "%");
        this.anchor = new ChoiceOption(p + "anchor", "Anchored to", "The screen point this element keeps its distance from", anchor, ANCHORS);
        this.offX = new IntOption(p + "x", "Offset X", "", offX, -4000, 4000, 1, null);
        this.offY = new IntOption(p + "y", "Offset Y", "", offY, -4000, 4000, 1, null);
        this.background = new BoolOption(p + "background", "Background", "Draw a dark panel behind this element", background);
        this.opacity = new IntOption(p + "opacity", "Background opacity", "", 80, 10, 100, 5, v -> v + "%");
        this.shadow = new BoolOption(p + "shadow", "Text shadow", "A shadow under the text so it reads on bright backgrounds", true);
        this.color = new ColorOption(p + "color", "Colour", "The highlight colour of this element", defaultColor, true);
    }

    /** Registers a module-specific option (shown on its settings page). */
    protected <T extends Option<?>> T own(T o) {
        own.add(o);
        return o;
    }

    public List<Option<?>> ownOptions() { return own; }

    public abstract Theme.Icon icon();

    /** Unscaled size. */
    public abstract int width(Font f);

    public abstract int height(Font f);

    /** Whether to draw right now in game (e.g. only during a fight). */
    public abstract boolean active();

    /** Draws at (0, 0) in unscaled space. In preview mode, draws sample data. */
    public abstract void draw(Gfx g, Font f, boolean preview);

    // ------------------------------------------------------------------ helpers for subclasses

    protected void text(Gfx g, Font f, String s, int x, int y, int color) {
        s = vantage.ui.MenuEdits.t(s);
        if (vantage.ui.MenuEdits.probing()) vantage.ui.MenuEdits.probe(g, s, x, y, Theme.width(f, s), 8);
        g.text(f, s, x, y, color, shadow.on());
    }

    protected void right(Gfx g, Font f, String s, int rightX, int y, int color) {
        text(g, f, s, rightX - Theme.width(f, s), y, color);
    }

    protected void centered(Gfx g, Font f, String s, int cx, int y, int color) {
        text(g, f, s, cx - Theme.width(f, s) / 2, y, color);
    }

    /** The background panel (if switched on), with an optional coloured top edge. */
    protected void panel(Gfx g, int w, int h, boolean accentEdge) {
        if (!background.on()) return;
        int a = Math.round(opacity.i() * 2.55f);
        // 1.3.4-beta.10: a flat dark slab with a short accent bar on its left edge. Two draws, no border or
        // shine, so a full HUD stays light; panels with a header (accentEdge) get a faint accent wash on top
        Theme.box(g, 0, 0, w, h, Theme.alpha(SLAB, a));
        if (accentEdge) Theme.topEdge(g, 0, 0, w, h, Math.min(12, h / 3), Theme.fade(highlight(), (a / 255f + 0.2f) * 0.10f));
        int bar = Math.min(h - 4, 10);
        Theme.pill(g, 0, (h - bar) / 2, 2, bar, Theme.fade(highlight(), Math.min(1f, a / 255f + 0.35f)));
    }

    /** The slab colour: a deep blue-black, a shade darker than the menu, so text reads over bright skies. */
    private static final int SLAB = 0x080C12;

    /** A faint light over the top of a HUD panel, so it reads as a surface rather than a flat block. */
    protected static void shine(Gfx g, int x, int y, int w, int h, float strength) {
        Theme.boxPart(g, x, y, w, h, Theme.fade(0x09FFFFFF, strength), x, y, x + w, y + h / 2);
        Theme.boxPart(g, x, y, w, h, Theme.fade(0x10FFFFFF, strength), x, y, x + w, y + 1);
    }

    public int highlight() { return color.argb(); }

    // ------------------------------------------------------------------ placement

    public record Box(int x, int y, int w, int h) {
        public boolean contains(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    public float scaleF() { return scale.i() / 100f; }

    /**
     * Where Hud.stack() put this element in its corner's column (an offset from the corner, like offY), or
     * MIN_VALUE when it isn't stacked. Elements nobody has moved stack up in their corner with an even
     * gap, so turning several on never piles them on top of each other (1.3.4-beta.10).
     */
    int stackY = Integer.MIN_VALUE;

    /** Still where it started, in a corner: it stacks with the others there. */
    /** Whether it's offered at all: always, except a custom text slot the owner hasn't written. */
    public boolean listed() { return true; }

    /** The name the menu shows: the built-in one, or the owner's for a custom element. */
    public String displayName() { return name; }

    public String displayDescription() { return description; }

    boolean autoPlaced() {
        int a = anchor.i();
        return (a == 0 || a == 2 || a == 6 || a == 8) && anchor.isDefault() && offX.isDefault() && offY.isDefault();
    }

    public Box bounds(Font f, int sw, int sh) {
        float s = scaleF();
        int w, h;
        vantage.ui.MenuEdits.hud(true);
        try {
            w = Math.max(1, Math.round(width(f) * s));
            h = Math.max(1, Math.round(height(f) * s));
        } finally {
            vantage.ui.MenuEdits.hud(false);
        }
        int col = anchor.i() % 3, row = anchor.i() / 3;
        int ax = col == 0 ? 0 : col == 1 ? sw / 2 : sw;
        int ay = row == 0 ? 0 : row == 1 ? sh / 2 : sh;
        int x = ax - (col == 0 ? 0 : col == 1 ? w / 2 : w) + offX.i();
        int y = ay - (row == 0 ? 0 : row == 1 ? h / 2 : h) + (stackY != Integer.MIN_VALUE ? stackY : offY.i());
        return new Box(x, y, w, h);
    }

    /** Puts the element's top-left at (x, y), re-anchoring to the nearest screen point. */
    public void moveTo(int x, int y, Font f, int sw, int sh) {
        Box b = bounds(f, sw, sh);
        int cxm = x + b.w() / 2, cym = y + b.h() / 2;
        int col = cxm < sw / 3 ? 0 : cxm > sw * 2 / 3 ? 2 : 1;
        int row = cym < sh / 3 ? 0 : cym > sh * 2 / 3 ? 2 : 1;
        int ax = col == 0 ? 0 : col == 1 ? sw / 2 : sw;
        int ay = row == 0 ? 0 : row == 1 ? sh / 2 : sh;
        anchor.set(row * 3 + col);
        offX.set(x - (ax - (col == 0 ? 0 : col == 1 ? b.w() / 2 : b.w())));
        offY.set(y - (ay - (row == 0 ? 0 : row == 1 ? b.h() / 2 : b.h())));
    }

    /** Changes the size, keeping the element's centre where it is. */
    public void resize(int pct, Font f, int sw, int sh) {
        Box before = bounds(f, sw, sh);
        int midX = before.x() + before.w() / 2, midY = before.y() + before.h() / 2;
        scale.set(pct);
        Box after = bounds(f, sw, sh);
        int nx = Math.max(0, Math.min(sw - after.w(), midX - after.w() / 2));
        int ny = Math.max(0, Math.min(sh - after.h(), midY - after.h() / 2));
        moveTo(nx, ny, f, sw, sh);
    }

    public void resetLayout() {
        scale.reset();
        anchor.reset();
        offX.reset();
        offY.reset();
    }

    /** Draws at its place on screen, scaled. */
    public void render(Gfx g, Font f, int sw, int sh, boolean preview) {
        Box b = bounds(f, sw, sh);
        float s = scaleF();
        g.push();
        g.translate(b.x(), b.y());
        g.scale(s, s);
        vantage.ui.MenuEdits.hud(true);
        try {
            draw(g, f, preview);
        } finally {
            vantage.ui.MenuEdits.hud(false);
            g.pop();
        }
    }
}
