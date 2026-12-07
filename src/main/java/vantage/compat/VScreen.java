package vantage.compat;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}

/**
 * Base for Vantage's screens: the same drawing and input methods on every Minecraft version.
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

    //? if >=26.1 {
    protected final void drawVanilla(Gfx g, int mx, int my, float delta) { super.extractRenderState(g.raw, mx, my, delta); }

    protected final void drawVanillaBackground(Gfx g, int mx, int my, float delta) { super.extractBackground(g.raw, mx, my, delta); }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) { draw(new Gfx(g), mx, my, delta); }

    @Override
    public final void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) { drawBackground(new Gfx(g), mx, my, delta); }
    //?} else {
    /*protected final void drawVanilla(Gfx g, int mx, int my, float delta) { super.render(g.raw, mx, my, delta); }

    protected final void drawVanillaBackground(Gfx g, int mx, int my, float delta) { super.renderBackground(g.raw, mx, my, delta); }

    @Override
    public final void render(GuiGraphics g, int mx, int my, float delta) { draw(new Gfx(g), mx, my, delta); }

    @Override
    public final void renderBackground(GuiGraphics g, int mx, int my, float delta) { drawBackground(new Gfx(g), mx, my, delta); }
    *///?}

    @Override
    public final boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        return onClick(e.x(), e.y(), e.button(), doubled) || super.mouseClicked(e, doubled);
    }

    @Override
    public final boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return onDrag(e.x(), e.y(), e.button(), dx, dy) || super.mouseDragged(e, dx, dy);
    }

    @Override
    public final boolean mouseReleased(MouseButtonEvent e) {
        return onRelease(e.x(), e.y(), e.button()) || super.mouseReleased(e);
    }

    @Override
    public final boolean keyPressed(KeyEvent e) { return onKey(e.key()) || super.keyPressed(e); }

    @Override
    public final boolean keyReleased(KeyEvent e) { return onKeyUp(e.key()) || super.keyReleased(e); }
}
