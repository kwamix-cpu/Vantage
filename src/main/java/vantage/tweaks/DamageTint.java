package vantage.tweaks;

import net.minecraft.client.Minecraft;
import vantage.config.Prefs;

/**
 * Recolours the hurt flash. The game tints hurt entities with the top half of a small "overlay" texture
 * (red at 70%); this repaints those pixels in the colour and strength the player picks, and puts the
 * game's red back when the setting is off. Idea from Polyfrost's DamageTint; written for Vantage.
 */
public final class DamageTint {
    private DamageTint() {}

    /** The game's own colour: red at 0xB2 alpha. */
    static final int VANILLA = 0xB2FF0000;
    private static int applied = VANILLA;

    static int wanted() {
        if (!Prefs.Tweaks.TINT.on()) return VANILLA;
        int a = Math.round(Prefs.Tweaks.TINT_OPACITY.i() * 2.55f);
        return (a << 24) | (Prefs.Tweaks.TINT_COLOR.argb() & 0xFFFFFF);
    }

    /** Repaints when the colour changed. Render thread only (called from the client tick). */
    static void update() {
        int want = wanted();
        if (want == applied) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer == null) return;
        try {
            var tex = ((vantage.mixin.OverlayTextureAccessor) mc.gameRenderer.overlayTexture()).vantage$texture();
            var img = tex.getPixels();
            if (img == null) return;
            for (int y = 0; y < 8; y++)
                for (int x = 0; x < 16; x++) img.setPixel(x, y, want);
            tex.upload();
            applied = want;
        } catch (Throwable t) {
            applied = want; // don't retry every tick
            vantage.Vantage.LOG.debug("damage tint failed", t);
        }
    }
}
