package vantage.compat;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Base for Vantage's screens: the same drawing and input methods on every Minecraft version.
 * Key codes are GLFW's and mouse buttons count from 0, as on the other versions (see Keys).
 * Input handlers return true when they used the event; false lets Minecraft handle it.
 */
public abstract class VScreen extends Screen {
    protected VScreen(Component title) { super(title); }

    /** Draws the screen. The default draws Minecraft's widgets. */
    protected void draw(Gfx g, int mx, int my, float delta) { drawVanilla(g, mx, my, delta); }

    /** Draws behind the screen. The default is Minecraft's blur and dim. */
    protected void drawBackground(Gfx g, int mx, int my, float delta) { drawVanillaBackground(g, mx, my, delta); }

    protected boolean onClick(double x, double y, int button, boolean doubled) { return false; }

    protected boolean onDrag(double x, double y, int button, double dx, double dy) { return false; }

    protected boolean onRelease(double x, double y, int button) { return false; }

    protected boolean onKey(int key) { return false; }

    protected boolean onKeyUp(int key) { return false; }

    /** A typed character (a Unicode code point), for text boxes. */
    protected boolean onChar(int codepoint) { return false; }

    protected final void drawVanilla(Gfx g, int mx, int my, float delta) { super.extractRenderState(g.raw, mx, my, delta); }

    /** Minecraft's spinning panorama alone, without the blur and dim drawn over it. */
    protected final void drawPanorama(Gfx g, float delta) { super.extractPanorama(g.raw, delta); }

    protected final void drawVanillaBackground(Gfx g, int mx, int my, float delta) { super.extractBackground(g.raw, mx, my, delta); }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) { vantage.ui.Theme.refresh(); draw(new Gfx(g), mx, my, delta); }

    @Override
    public final void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) { vantage.ui.Theme.refresh(); drawBackground(new Gfx(g), mx, my, delta); }

    @Override
    public final boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubled) {
        return onClick(e.x(), e.y(), Keys.buttonToGlfw(e.button()), doubled) || super.mouseClicked(e, doubled);
    }

    @Override
    public final boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) {
        return onDrag(e.x(), e.y(), Keys.buttonToGlfw(e.button()), dx, dy) || super.mouseDragged(e, dx, dy);
    }

    @Override
    public final boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) {
        return onRelease(e.x(), e.y(), Keys.buttonToGlfw(e.button())) || super.mouseReleased(e);
    }

    @Override
    public final boolean keyPressed(net.minecraft.client.input.KeyEvent e) { return onKey(Keys.toGlfw(e.key())) || super.keyPressed(e); }

    @Override
    public final boolean charTyped(net.minecraft.client.input.CharacterEvent e) { return onChar(e.codepoint()) || super.charTyped(e); }

    @Override
    public final boolean keyReleased(net.minecraft.client.input.KeyEvent e) { return onKeyUp(Keys.toGlfw(e.key())) || super.keyReleased(e); }
}
