package vantage.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The few drawing calls Vantage makes, on any Minecraft version. Everything in Vantage draws through
 * this, so a new Minecraft version only needs changes here.
 */
public final class Gfx {
    public final GuiGraphicsExtractor raw;

    public Gfx(GuiGraphicsExtractor raw) { this.raw = raw; }

    public void text(Font f, String s, int x, int y, int color, boolean shadow) { raw.text(f, s, x, y, color, shadow); }

    public void text(Font f, net.minecraft.network.chat.Component s, int x, int y, int color, boolean shadow) { raw.text(f, s, x, y, color, shadow); }

    public void outline(int x, int y, int w, int h, int color) { raw.outline(x, y, w, h, color); }

    public void fill(int x1, int y1, int x2, int y2, int color) { raw.fill(x1, y1, x2, y2, color); }

    public void fillGradient(int x1, int y1, int x2, int y2, int top, int bottom) { raw.fillGradient(x1, y1, x2, y2, top, bottom); }

    public void enableScissor(int x1, int y1, int x2, int y2) { raw.enableScissor(x1, y1, x2, y2); }

    public void disableScissor() { raw.disableScissor(); }

    public void push() { raw.pose().pushMatrix(); }

    public void translate(float x, float y) { raw.pose().translate(x, y); }

    public void scale(float x, float y) { raw.pose().scale(x, y); }

    /**
     * Screen pixels per drawing unit right now: the game's GUI scale times any scaling Vantage has pushed.
     * Theme uses it to draw rounded shapes at the screen's real resolution instead of in blocky GUI pixels.
     */
    public float pixelScale() {
        org.joml.Matrix3x2f m = raw.pose();
        double s = Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01());
        return (float) (s * net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
    }

    /** Draws the region (u, v, uw, vh) of a texture tw x th into (x, y, w, h), tinted by color. */
    public void blit(net.minecraft.resources.Identifier tex, int x, int y, int w, int h, float u, float v, int uw, int vh, int tw, int th, int color) {
        raw.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, uw, vh, tw, th, color);
    }

    /** Uploads an ARGB image (row by row) as the texture vantage:name and returns its id. Render thread only. */
    public static net.minecraft.resources.Identifier texture(String name, int w, int h, int[] argb) {
        com.mojang.blaze3d.platform.NativeImage img = new com.mojang.blaze3d.platform.NativeImage(w, h, false);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) img.setPixel(x, y, argb[y * w + x]);
        net.minecraft.resources.Identifier id = Mc.id(name);
        net.minecraft.client.Minecraft.getInstance().getTextureManager()
                .register(id, new net.minecraft.client.renderer.texture.DynamicTexture(() -> "Vantage " + name, img));
        return id;
    }

    public void pop() { raw.pose().popMatrix(); }

    /** An item's icon, 16 x 16, at (x, y). */
    public void item(net.minecraft.world.item.ItemStack stack, int x, int y) { raw.item(stack, x, y); }

    /** A player's face (with the hat layer), size x size, at (x, y). */
    public void face(net.minecraft.world.entity.player.PlayerSkin skin, int x, int y, int size) { net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(raw, skin, x, y, size); }
}
