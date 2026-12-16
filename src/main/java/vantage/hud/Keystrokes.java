package vantage.hud;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import vantage.config.BoolOption;
import vantage.ui.Theme;
import vantage.compat.Gfx;

import java.util.ArrayDeque;

/** W, A, S, D, your mouse buttons with their clicks per second, and the space bar, lit while held. */
public final class Keystrokes extends HudModule {
    final BoolOption mouse = own(new BoolOption("hud.keys.mouse", "Mouse buttons", "Show left and right click with their clicks per second", true));
    final BoolOption space = own(new BoolOption("hud.keys.space", "Space bar", "Show the jump key under the others", true));

    static final int K = 18, GAP = 2, W = K * 3 + GAP * 2;

    /** Right clicks in the last second: polled while drawn, since only attack clicks are counted elsewhere. */
    private final ArrayDeque<Long> useClicks = new ArrayDeque<>();
    private boolean useWasDown;
    /** How lit each key is (0..1), so presses fade out instead of blinking. */
    private final float[] glow = new float[7];
    private long lastNanos = System.nanoTime();

    Keystrokes() {
        super("keys", "Keystrokes", "Your movement keys and mouse buttons, lit while you hold them", false, 6, 6, -40, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.KEYS; }

    @Override public int width(Font f) { return W; }

    @Override public int height(Font f) {
        int h = K * 2 + GAP;
        if (mouse.on()) h += GAP + K;
        if (space.on()) h += GAP + 10;
        return h;
    }

    @Override public boolean active() { return true; }

    private static boolean down(KeyMapping k) {
        try {
            return k.isDown();
        } catch (Throwable t) {
            return false;
        }
    }

    private int useCps() {
        boolean d = down(Minecraft.getInstance().options.keyUse);
        long now = System.currentTimeMillis();
        if (d && !useWasDown) useClicks.add(now);
        useWasDown = d;
        while (!useClicks.isEmpty() && useClicks.peekFirst() < now - 1000) useClicks.pollFirst();
        return useClicks.size();
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        var o = Minecraft.getInstance().options;
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        boolean[] held = p
                ? new boolean[]{true, false, false, false, true, false, false}
                : new boolean[]{down(o.keyUp), down(o.keyLeft), down(o.keyDown), down(o.keyRight), down(o.keyAttack), down(o.keyUse), down(o.keyJump)};
        for (int i = 0; i < glow.length; i++) glow[i] = held[i] ? 1f : Math.max(0f, glow[i] - dt * 6f);
        if (p) System.arraycopy(new float[]{1, 0, 0, 0, 1, 0, 0}, 0, glow, 0, 7);

        key(g, f, K + GAP, 0, K, K, "W", glow[0]);
        int y = K + GAP;
        key(g, f, 0, y, K, K, "A", glow[1]);
        key(g, f, K + GAP, y, K, K, "S", glow[2]);
        key(g, f, (K + GAP) * 2, y, K, K, "D", glow[3]);
        y += K + GAP;
        if (mouse.on()) {
            int mw = (W - GAP) / 2;
            int l = p ? 12 : HudEvents.cps(), r = p ? 0 : useCps();
            mouseKey(g, f, 0, y, mw, "LMB", l, glow[4]);
            mouseKey(g, f, mw + GAP, y, W - mw - GAP, "RMB", r, glow[5]);
            y += K + GAP;
        }
        if (space.on()) {
            key(g, f, 0, y, W, 10, "", glow[6]);
            g.fill(W / 2 - 8, y + 4, W / 2 + 8, y + 5, glow[6] > 0.5f ? 0xFF0C1219 : Theme.LABEL);
        }
    }

    /** One key: dark glass when up, filled with the module colour (fading) when held. */
    private void key(Gfx g, Font f, int x, int y, int w, int h, String label, float lit) {
        int a = background.on() ? Math.round(opacity.i() * 2.55f) : 0;
        if (a > 0) Theme.frame(g, x, y, w, h, Theme.alpha(Theme.GLASS, a), Theme.alpha(0xFFFFFF, 0x22));
        if (lit > 0.01f) {
            Theme.box(g, x, y, w, h, Theme.fade(highlight(), 0.25f + 0.65f * lit));
            Theme.boxPart(g, x, y, w, h, Theme.fade(0x30FFFFFF, lit), x, y, x + w, y + h / 2);
        }
        if (!label.isEmpty()) {
            int col = Theme.mix(Theme.TEXT, 0xFF0C1219, lit * 0.85f);
            // centred on the letter's ink: its width already counts the shadow, and 8 px is the letter plus shadow
            text(g, f, label, x + Math.round((w - Theme.width(f, label)) / 2f), y + (h - 8) / 2, col);
        }
    }

    private void mouseKey(Gfx g, Font f, int x, int y, int w, String label, int cps, float lit) {
        key(g, f, x, y, w, K, "", lit);
        int col = Theme.mix(Theme.TEXT, 0xFF0C1219, lit * 0.85f);
        String s = cps + " CPS";
        g.push();
        // the two lines are 7 + 4 + 7 scaled pixels of ink: centre them in the key. Widths count a trailing pixel
        // with no ink (no shadow here), so centre on width - 1 to keep the text in the middle of the key.
        g.translate(x + w / 2f, y + (K - 18 * 0.75f) / 2f);
        g.scale(0.75f, 0.75f);
        label = vantage.ui.MenuEdits.t(label);
        g.text(f, label, Math.round(-(Theme.width(f, label) - 1) / 2f), 0, col, false);
        g.text(f, s, Math.round(-(Theme.width(f, s) - 1) / 2f), 11, Theme.fade(col, 0.8f), false);
        g.pop();
    }
}
