package vantage.hud;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import vantage.config.Config;
import vantage.ui.Draw;

import java.io.IOException;

/** Drag HUD modules around. Right-click a module to hide it; Esc saves and goes back. */
public final class HudEditor extends GuiScreen {
    private final GuiScreen parent;
    private HudModule dragging;
    private int offX, offY;

    public HudEditor(GuiScreen parent) { this.parent = parent; }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawRect(0, 0, width, height, 0x60000000);
        Draw.centred("Drag modules to move them. Right-click hides one. Esc to save.", width / 2, 6, Draw.TEXT);
        if (dragging != null) {
            float s = Config.get().hudScale;
            double nx = Math.max(0, Math.min(width - dragging.w * s, mx - offX)) / width;
            double ny = Math.max(0, Math.min(height - dragging.h * s, my - offY)) / height;
            dragging.move(nx, ny);
        }
        Hud.render(true);
        float s = Config.get().hudScale;
        for (HudModule m : Hud.MODULES) {
            if (!m.on()) continue;
            int x = (int) Math.round(m.x() * width), y = (int) Math.round(m.y() * height);
            boolean hot = m == dragging || inside(m, mx, my);
            Draw.outline(x - 1, y - 1, (int) (m.w * s) + 2, (int) (m.h * s) + 2, hot ? Draw.ACCENT : 0x50FFFFFF);
            if (hot) Draw.shadow(m.name, x, y - 10 < 0 ? y + (int) (m.h * s) + 2 : y - 10, Draw.ACCENT);
        }
        GlStateManager.color(1, 1, 1, 1);
        super.drawScreen(mx, my, pt);
    }

    private boolean inside(HudModule m, int mx, int my) {
        float s = Config.get().hudScale;
        int x = (int) Math.round(m.x() * width), y = (int) Math.round(m.y() * height);
        return mx >= x && my >= y && mx < x + m.w * s && my < y + m.h * s;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        for (int i = Hud.MODULES.size() - 1; i >= 0; i--) {
            HudModule m = Hud.MODULES.get(i);
            if (!m.on() || !inside(m, mx, my)) continue;
            if (button == 1) { m.setOn(false); return; }
            dragging = m;
            offX = mx - (int) Math.round(m.x() * width);
            offY = my - (int) Math.round(m.y() * height);
            return;
        }
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        if (dragging != null) Config.save();
        dragging = null;
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == 1) { Config.save(); mc.displayGuiScreen(parent); }
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
