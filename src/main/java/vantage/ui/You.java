package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.PlayerSkin;
import vantage.coach.CoachMode;
import vantage.compat.Gfx;

/** You, as the main menu and the mod menu show you: your name, your skin's face and your tier badge. */
public final class You {
    private You() {}

    private static java.util.function.Supplier<PlayerSkin> skin;

    public static String name() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player != null) return mc.player.getName().getString();
            String n = mc.getUser().getName();
            return n == null || n.isEmpty() ? "Player" : n;
        } catch (Throwable t) {
            return "Player";
        }
    }

    /** Your face, size x size. Falls back to a letter badge if the skin can't be drawn. */
    public static void face(Gfx g, net.minecraft.client.gui.Font font, int x, int y, int size) {
        try {
            if (skin == null) skin = Minecraft.getInstance().getSkinManager().createLookup(Minecraft.getInstance().getGameProfile(), false);
            g.face(skin.get(), x, y, size);
            return;
        } catch (Throwable ignored) {
            // no skin system yet (very early) or a changed API: the letter badge below
        }
        Theme.gradientBox(g, x, y, size, size, Theme.accent(), Theme.accent2());
        Theme.centered(g, font, name().substring(0, 1).toUpperCase(), x + size / 2, y + (size - 8) / 2, 0xFFFFFFFF);
    }

}
