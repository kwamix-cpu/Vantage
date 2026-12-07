package vantage.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Game calls whose names differ between Minecraft versions. */
public final class Mc {
    private Mc() {}

    public static final Class<?> ID_CLASS = net.minecraft.resources.ResourceLocation.class;

    public static net.minecraft.resources.ResourceLocation id(String path) { return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("vantage", path); }

    public static Object parseId(String id) { return net.minecraft.resources.ResourceLocation.parse(id); }

    public static String dimension(net.minecraft.client.multiplayer.ClientLevel level) { return level.dimension().location().toString(); }

    public static Screen screen() { return Minecraft.getInstance().screen; }

    public static void setScreen(Screen s) { Minecraft.getInstance().setScreen(s); }

    public static boolean hudHidden() { return Minecraft.getInstance().options.hideGui; }

    public static void setHudHidden(boolean hidden) { Minecraft.getInstance().options.hideGui = hidden; }

    public static void chat(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(c, false);
    }

}
