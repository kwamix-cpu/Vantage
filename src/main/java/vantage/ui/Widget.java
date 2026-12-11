package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import vantage.config.Prefs;
import vantage.compat.Gfx;

/**
 * Something on a menu page. Positions are in page space (before scrolling); the screen translates the
 * mouse for them. Widgets only draw and react; pages decide what goes where.
 */
public abstract class Widget {
    public int x, y, w, h;
    /** Smoothed hover amount 0..1, for fades. */
    protected float hover;

    protected Widget(int h) { this.h = h; }

    /** What a widget needs while drawing or handling input. */
    public static final class Ctx {
        public Gfx g;
        public Font font;
        public int mx, my;
        public float dt;          // seconds since last frame
        public MenuScreen screen;
    }

    public abstract void render(Ctx c);

    /** Called by the layout once the width is known, so a widget can set its height (e.g. wrapped text). */
    public void measure(Font f) {}

    /** Mouse press inside this widget. Return true if handled. */
    public boolean click(Ctx c, int button) { return false; }

    public void drag(Ctx c) {}

    public void release(Ctx c) {}

    /** A typed character, for a focused text box. True when it was used. */
    public boolean typed(Ctx c, int codepoint) { return false; }

    /** A key press (GLFW key code), for a focused text box. True when it was used. */
    public boolean key(Ctx c, int key) { return false; }

    /** Text shown in a tooltip while hovered, or null. */
    public String tooltip(Ctx c) { return null; }

    public boolean over(Ctx c) { return Theme.inside(c.mx, c.my, x, y, w, h); }

    /** Advances the hover fade; returns the row colour for the current hover amount. */
    protected int hoverColor(Ctx c, int base, int hot) {
        boolean on = over(c);
        if (Prefs.Appearance.ANIMATIONS.on()) {
            hover += ((on ? 1f : 0f) - hover) * Math.min(1f, c.dt * 14f);
        } else {
            hover = on ? 1f : 0f;
        }
        return Theme.mix(base, hot, hover);
    }

    public static void clickSound() {
        if (!Prefs.Appearance.SOUNDS.on()) return;
        try {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        } catch (Throwable ignored) {
        }
    }
}
