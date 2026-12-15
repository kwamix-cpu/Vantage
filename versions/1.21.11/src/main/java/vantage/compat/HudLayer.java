package vantage.compat;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.joml.Matrix3x2f;

import java.util.List;
import java.util.function.Consumer;

/**
 * The HUD as one picture (1.3.6-beta.23). Vantage's HUD is drawn into its own texture at the refresh rate picked on
 * the Performance tab, and every frame in between the game only puts that one picture on screen. Before, every
 * text, box and icon was worked out, laid out and sent to the graphics card again each frame, which at 1000+ FPS
 * cost a big share of every frame. Render thread only.
 */
public final class HudLayer {
    private HudLayer() {}

    private static GuiRenderState state;
    private static GuiRenderer renderer;
    private static TextureTarget target;
    /** True while the HUD's own renderer draws, so its output goes to the HUD texture (see HudLayerMixin). */
    public static boolean drawing;
    /** A fresh HUD waits to be drawn into the texture before the game draws its GUI this frame. */
    private static boolean pending;
    private static long lastRefresh;
    private static int lastScale;
    /** Set after anything goes wrong: the HUD is then simply drawn the normal way. */
    private static boolean failed;

    // what the game's own GUI renderer was made with, for the HUD's renderer (see HudLayerMixin)
    public static net.minecraft.client.renderer.MultiBufferSource.BufferSource mainBuffers;
    public static net.minecraft.client.renderer.SubmitNodeCollector mainCollector;
    public static net.minecraft.client.renderer.feature.FeatureRenderDispatcher mainFeatures;

    public static RenderTarget target() { return target; }

    public static boolean isOurs(Object guiRenderer) { return guiRenderer == renderer; }

    /**
     * Puts the HUD on screen as a picture, drawing it again first if it's older than maxAgeNanos (or force).
     * Returns false if the layer can't be used, and the caller should draw the HUD itself.
     */
    public static boolean frame(Gfx g, long maxAgeNanos, boolean force, Consumer<Gfx> draw) {
        if (failed) return false;
        try {
            Minecraft mc = Minecraft.getInstance();
            var win = mc.getWindow();
            int w = Math.max(1, win.getWidth()), h = Math.max(1, win.getHeight()), scale = win.getGuiScale();
            if (renderer == null) {
                state = new GuiRenderState();
                if (mainBuffers == null) return false; // the game's GUI renderer hasn't been seen yet
                renderer = new GuiRenderer(state, mainBuffers, mainCollector, mainFeatures, List.of());
            }
            boolean changed = target == null || target.width != w || target.height != h || scale != lastScale;
            if (target == null) target = new TextureTarget("Vantage HUD", w, h, true);
            else if (target.width != w || target.height != h) target.resize(w, h);
            long now = System.nanoTime();
            if (changed || force || pending || now - lastRefresh >= maxAgeNanos) {
                if (pending) state.reset(); // last one never reached the screen; start clean
                draw.accept(new Gfx(new GuiGraphics(mc, state, -1, -1)));
                pending = true;
                lastRefresh = now;
                lastScale = scale;
            }
            int sw = win.getGuiScaledWidth(), sh = win.getGuiScaledHeight();
            // the GUI covers sw*scale by sh*scale pixels from the top left, which can be a little less than the window
            float u1 = Math.min(1f, (float) (sw * scale) / w), v1 = Math.max(0f, 1f - (float) (sh * scale) / h);
            ((vantage.mixin.GuiStateAccessor) g.raw).vantage$state().submitBlitToCurrentLayer(new BlitRenderState(
                    RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
                    TextureSetup.singleTexture(target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)),
                    new Matrix3x2f(), 0, 0, sw, sh, 0f, u1, 1f, v1, -1, null));
            return true;
        } catch (Throwable t) {
            fail(t);
            return false;
        }
    }

    /** Called as the game starts drawing its GUI: draws a fresh HUD into the texture first. */
    public static void drawPending(GpuBufferSlice fog) {
        if (!pending || failed || target == null) return;
        pending = false;
        try {
            RenderSystem.getDevice().createCommandEncoder()
                    .clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
            drawing = true;
            renderer.render(fog);
            renderer.incrementFrameNumber();
        } catch (Throwable t) {
            fail(t);
        } finally {
            drawing = false;
        }
    }

    /** Forget the picture (resource reload, leaving a world): the next frame draws the HUD again. */
    public static void invalidate() { lastRefresh = 0; }

    private static void fail(Throwable t) {
        failed = true;
        drawing = false;
        pending = false;
        try { if (state != null) state.reset(); } catch (Throwable ignored) {}
        vantage.Vantage.LOG.warn("Vantage HUD picture turned off, drawing the HUD the normal way", t);
    }
}
