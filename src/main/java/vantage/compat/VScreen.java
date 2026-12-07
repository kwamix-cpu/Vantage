package vantage.compat;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;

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

    protected final void drawVanilla(Gfx g, int mx, int my, float delta) { super.render(g.raw, mx, my, delta); }

    protected final void drawVanillaBackground(Gfx g, int mx, int my, float delta) { super.renderBackground(g.raw, mx, my, delta); }

    @Override
    public final void render(GuiGraphics g, int mx, int my, float delta) { draw(new Gfx(g), mx, my, delta); }

    @Override
    public final void renderBackground(GuiGraphics g, int mx, int my, float delta) { drawBackground(new Gfx(g), mx, my, delta); }

    @Override
    public final boolean mouseClicked(double x, double y, int button) {
        return onClick(x, y, button, false) || super.mouseClicked(x, y, button);
    }

    @Override
    public final boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return onDrag(x, y, button, dx, dy) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public final boolean mouseReleased(double x, double y, int button) {
        return onRelease(x, y, button) || super.mouseReleased(x, y, button);
    }

    @Override
    public final boolean keyPressed(int key, int scancode, int modifiers) { return onKey(key) || super.keyPressed(key, scancode, modifiers); }

    @Override
    public final boolean keyReleased(int key, int scancode, int modifiers) { return onKeyUp(key) || super.keyReleased(key, scancode, modifiers); }

}
