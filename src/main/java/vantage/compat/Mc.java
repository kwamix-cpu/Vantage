package vantage.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Game calls whose names differ between Minecraft versions. */
public final class Mc {
    private Mc() {}

    //? if >=26.1 {
    public static Screen screen() { return Minecraft.getInstance().gui.screen(); }

    public static void setScreen(Screen s) { Minecraft.getInstance().gui.setScreen(s); }

    public static boolean hudHidden() { return Minecraft.getInstance().gui.hud.isHidden(); }

    public static void setHudHidden(boolean hidden) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle();
    }

    /** A message in your chat (only you see it). */
    public static void chat(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(c);
    }
    //?} else {
    /*public static Screen screen() { return Minecraft.getInstance().screen; }

    public static void setScreen(Screen s) { Minecraft.getInstance().setScreen(s); }

    public static boolean hudHidden() { return Minecraft.getInstance().options.hideGui; }

    public static void setHudHidden(boolean hidden) { Minecraft.getInstance().options.hideGui = hidden; }

    public static void chat(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(c, false);
    }
    *///?}
}
