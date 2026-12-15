package vantage.ui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import vantage.compat.Mc;

/**
 * One texture that holds every rounded-shape mask Theme draws (1.3.6-beta.19).
 *
 * The game batches GUI quads by texture: every box drawn from the same texture goes into one draw call,
 * however many boxes there are. Before this, each mask (and each exact-size HUD box) was its own texture,
 * so the HUD cost one draw call per distinct shape, which is a big share of a frame at 1000+ FPS. With
 * all masks packed in here, the whole Vantage HUD's shapes are one draw (the idea GUI batching mods use;
 * no code from any of them).
 *
 * Masks are packed in shelves (rows). When it fills up (a window resize makes new sizes), everything is
 * cleared and Theme rebuilds what it needs; that's rare. Render thread only.
 */
public final class ShapeAtlas {
    private ShapeAtlas() {}

    /** Width and height of the atlas texture: 1024 x 1024 RGBA is 4 MB, room for every shape the HUD and menu use. */
    public static final int SIZE = 1024;
    /** Shapes larger than this on a side aren't put in (corner masks then get their own texture, big boxes nine pieces). */
    public static final int MAX_SIDE = 512;
    /** Empty texels between masks, so nothing next door is ever sampled. */
    private static final int GAP = 1;

    private static Identifier id;
    private static DynamicTexture texture;
    private static int shelfX, shelfY, shelfH;
    /** Bumped each time the atlas is cleared: Theme drops every region it holds from an older one. */
    private static int generation;

    /** A mask's place in the atlas. */
    public record Region(Identifier id, int u, int v, int w, int h, int generation) {}

    public static int generation() { return generation; }

    /**
     * Copies an ARGB mask (row by row) into the atlas and returns where it went, or null if it is too big
     * or the atlas can't be made (the caller then gives it its own texture).
     */
    public static Region add(int w, int h, int[] argb) {
        if (w <= 0 || h <= 0 || w > MAX_SIDE || h > MAX_SIDE) return null;
        try {
            if (!ensure()) return null;
            if (!fits(w, h)) {
                clear();
                if (!fits(w, h)) return null;
            }
            int u, v;
            if (shelfX + w > SIZE) {   // next shelf
                shelfY += shelfH + GAP;
                shelfX = 0;
                shelfH = 0;
            }
            u = shelfX;
            v = shelfY;
            shelfX += w + GAP;
            shelfH = Math.max(shelfH, h);
            // only the new mask's pixels go to the GPU, never the whole atlas
            try (NativeImage part = new NativeImage(w, h, false)) {
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++) part.setPixel(x, y, argb[y * w + x]);
                vantage.compat.Gfx.writeRegion(texture, part, u, v);
            }
            return new Region(id, u, v, w, h, generation);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("shape atlas failed", t);
            return null;
        }
    }

    private static boolean fits(int w, int h) {
        if (shelfX + w <= SIZE && shelfY + Math.max(shelfH, h) <= SIZE) return true;
        return shelfY + shelfH + GAP + h <= SIZE && w <= SIZE;
    }

    private static boolean ensure() {
        if (texture != null) return true;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null) return false;
        // starts fully transparent; uploaded whole this once, then only new masks are written
        texture = new DynamicTexture(() -> "Vantage shapes", new NativeImage(SIZE, SIZE, true));
        id = Mc.id("shape/atlas");
        mc.getTextureManager().register(id, texture);
        shelfX = shelfY = shelfH = 0;
        return true;
    }

    /** Starts packing from the top again; every region handed out before is no longer valid (its pixels get reused). */
    private static void clear() {
        shelfX = shelfY = shelfH = 0;
        generation++;
    }
}
