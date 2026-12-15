package vantage.compat;

import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;

import java.util.ArrayList;

/**
 * HUD caching (1.3.6-beta.19): what a HUD element drew is kept and handed to the GUI again on the frames
 * between refreshes, instead of working the element out again. At 1000+ FPS the HUD was rebuilt every
 * frame, though its numbers change a few times a second; now it is rebuilt at the refresh rate picked on
 * the Performance tab and reused in between. Elements that draw items are rebuilt every frame. Render thread only.
 */
public final class HudCache {
    private HudCache() {}

    public static final int ELEMENT = 0, BLIT = 1, GLYPH = 2, TEXT = 3;

    /** True while an element is being recorded: the mixin on the GUI state calls note and spoil. */
    public static boolean recording;
    private static Entry current;

    /** One element's drawing: what it handed the GUI, in order, and when and where it was made. */
    public static final class Entry {
        final ArrayList<Object> ops = new ArrayList<>();
        final it.unimi.dsi.fastutil.ints.IntArrayList kinds = new it.unimi.dsi.fastutil.ints.IntArrayList();
        boolean spoiled;
        long madeAt;
        long key;
    }

    public static void note(int kind, Object state) {
        Entry e = current;
        if (e == null || e.spoiled) return;
        e.ops.add(state);
        e.kinds.add(kind);
    }

    public static void spoil() {
        Entry e = current;
        if (e != null) e.spoiled = true;
    }

    /**
     * Hands the GUI what e drew last time, if it's still fresh (made less than maxAgeNanos ago, with the same
     * key: position, size and screen). Returns false if it has to be drawn again.
     */
    public static boolean replay(Gfx g, Entry e, long key, long now, long maxAgeNanos) {
        if (e == null || e.spoiled || e.key != key || now - e.madeAt >= maxAgeNanos || e.ops.isEmpty()) return false;
        GuiRenderState s = ((vantage.mixin.GuiStateAccessor) g.raw).vantage$state();
        for (int i = 0, n = e.ops.size(); i < n; i++) {
            Object o = e.ops.get(i);
            switch (e.kinds.getInt(i)) {
                case ELEMENT -> s.addGuiElement((GuiElementRenderState) o);
                case BLIT -> s.addBlitToCurrentLayer((BlitRenderState) o);
                case GLYPH -> s.addGlyphToCurrentLayer((GuiElementRenderState) o);
                default -> s.addText((GuiTextRenderState) o);
            }
        }
        return true;
    }

    /** Starts recording into e (made if null); call end after drawing. */
    public static Entry begin(Entry e, long key, long now) {
        if (e == null) e = new Entry();
        e.ops.clear();
        e.kinds.clear();
        e.spoiled = false;
        e.key = key;
        e.madeAt = now;
        current = e;
        recording = true;
        return e;
    }

    public static void end() {
        recording = false;
        current = null;
    }
}
