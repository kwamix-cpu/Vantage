package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import vantage.combat.Cps;
import vantage.ui.Draw;

/** WASD, mouse buttons with CPS, and space. Keys light up while held. */
final class Keystrokes extends HudModule {
    Keystrokes() { super("keystrokes", "Keystrokes", 0.005, 0.30, true); }

    @Override
    public int[] draw(boolean editor) {
        GameSettings g = Minecraft.getMinecraft().gameSettings;
        int s = 22, gap = 2;
        key(g.keyBindForward, "W", s + gap, 0, s, s);
        key(g.keyBindLeft, "A", 0, s + gap, s, s);
        key(g.keyBindBack, "S", s + gap, s + gap, s, s);
        key(g.keyBindRight, "D", (s + gap) * 2, s + gap, s, s);
        int mw = (s * 3 + gap * 2 - gap) / 2;
        int y = (s + gap) * 2;
        key(g.keyBindAttack, "LMB", 0, y, mw, s, Cps.left() + " CPS");
        key(g.keyBindUseItem, "RMB", mw + gap, y, mw, s, Cps.right() + " CPS");
        y += s + gap;
        key(g.keyBindJump, "-----", 0, y, s * 3 + gap * 2, 12);
        return new int[]{s * 3 + gap * 2, y + 12};
    }

    private static void key(KeyBinding k, String label, int x, int y, int w, int h) { key(k, label, x, y, w, h, null); }

    private static void key(KeyBinding k, String label, int x, int y, int w, int h, String sub) {
        boolean down = k.isKeyDown();
        Draw.round(x, y, w, h, down ? 0xC0FFFFFF : 0x90000000);
        int c = down ? 0xFF111111 : Draw.TEXT;
        if (sub == null) Draw.centred(label, x + w / 2, y + (h - 8) / 2, c);
        else {
            Draw.centred(label, x + w / 2, y + 3, c);
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.translate(x + w / 2f, y + 13, 0);
            net.minecraft.client.renderer.GlStateManager.scale(0.6f, 0.6f, 1);
            Draw.centred(sub, 0, 0, c);
            net.minecraft.client.renderer.GlStateManager.popMatrix();
        }
    }
}
