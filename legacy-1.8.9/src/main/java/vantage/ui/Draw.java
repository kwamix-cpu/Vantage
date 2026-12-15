package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/** Colours and small drawing helpers shared by the menu and the HUD. */
public final class Draw {
    public static final int BG = 0xF00B1118;
    public static final int PANEL = 0xFF121A24;
    public static final int CARD = 0xFF18222F;
    public static final int CARD_HOT = 0xFF1F2B3B;
    public static final int LINE = 0x1AFFFFFF;
    public static final int TEXT = 0xFFE9EEF6;
    public static final int LABEL = 0xFFAEB8C8;
    public static final int DIM = 0xFF6E7A8C;
    public static final int OFF = 0xFF2B3747;
    public static final int GOOD = 0xFF3DDC84;
    public static final int WARN = 0xFFFFC53D;
    public static final int BAD = 0xFFFF5A5F;
    public static final int INFO = 0xFF22D3EE;
    public static final int ACCENT = 0xFF5B8CFF;

    private Draw() {}

    public static FontRenderer font() { return Minecraft.getMinecraft().fontRendererObj; }

    public static void rect(int x, int y, int w, int h, int c) { Gui.drawRect(x, y, x + w, y + h, c); }

    /** A rectangle with its corners cut by one pixel, which reads as rounded at GUI scale. */
    public static void round(int x, int y, int w, int h, int c) {
        Gui.drawRect(x + 1, y, x + w - 1, y + h, c);
        Gui.drawRect(x, y + 1, x + 1, y + h - 1, c);
        Gui.drawRect(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    public static void outline(int x, int y, int w, int h, int c) {
        Gui.drawRect(x, y, x + w, y + 1, c);
        Gui.drawRect(x, y + h - 1, x + w, y + h, c);
        Gui.drawRect(x, y + 1, x + 1, y + h - 1, c);
        Gui.drawRect(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    public static void text(String s, int x, int y, int c) { font().drawString(s, x, y, c, false); }

    public static void shadow(String s, int x, int y, int c) { font().drawStringWithShadow(s, x, y, c); }

    public static void centred(String s, int cx, int y, int c) { font().drawString(s, cx - font().getStringWidth(s) / 2, y, c, false); }

    public static void right(String s, int rx, int y, int c) { font().drawString(s, rx - font().getStringWidth(s), y, c, false); }

    public static int width(String s) { return font().getStringWidth(s); }

    /** Draws text wrapped to a width; returns the height used. */
    public static int wrapped(String s, int x, int y, int w, int c) {
        int dy = 0;
        for (Object line : font().listFormattedStringToWidth(s, w)) {
            text((String) line, x, y + dy, c);
            dy += 10;
        }
        return dy;
    }

    public static int wrappedHeight(String s, int w) { return font().listFormattedStringToWidth(s, w).size() * 10; }

    /** A horizontal bar 0..100. */
    public static void bar(int x, int y, int w, int h, int value, int c) {
        rect(x, y, w, h, OFF);
        rect(x, y, Math.max(0, Math.min(w, w * value / 100)), h, c);
    }

    public static int scoreColour(int v) { return v >= 70 ? GOOD : v >= 45 ? WARN : BAD; }

    public static int alpha(int c, int a) { return (c & 0xFFFFFF) | (a << 24); }

    /** A filled circle (ring when inner &gt; 0), for the crosshair. */
    public static void circle(double cx, double cy, double outer, double inner, int colour) {
        float a = (colour >>> 24) / 255f, r = (colour >> 16 & 255) / 255f, g = (colour >> 8 & 255) / 255f, b = (colour & 255) / 255f;
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(r, g, b, a);
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        int seg = 36;
        if (inner <= 0) {
            wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION);
            wr.pos(cx, cy, 0).endVertex();
            for (int i = seg; i >= 0; i--) {
                double ang = Math.PI * 2 * i / seg;
                wr.pos(cx + Math.cos(ang) * outer, cy + Math.sin(ang) * outer, 0).endVertex();
            }
        } else {
            wr.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION);
            for (int i = 0; i <= seg; i++) {
                double ang = Math.PI * 2 * i / seg;
                double c = Math.cos(ang), s = Math.sin(ang);
                wr.pos(cx + c * inner, cy + s * inner, 0).endVertex();
                wr.pos(cx + c * outer, cy + s * outer, 0).endVertex();
            }
        }
        t.draw();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1, 1, 1, 1);
    }
}
