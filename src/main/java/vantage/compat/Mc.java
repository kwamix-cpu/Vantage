package vantage.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Game calls whose names differ between Minecraft versions. */
public final class Mc {
    private Mc() {}

    /** The class of resource ids (Identifier from 1.21.11, ResourceLocation before). */
    public static final Class<?> ID_CLASS = net.minecraft.resources.Identifier.class;

    public static net.minecraft.resources.Identifier id(String path) { return net.minecraft.resources.Identifier.fromNamespaceAndPath("vantage", path); }

    public static Object parseId(String id) { return net.minecraft.resources.Identifier.parse(id); }

    /** "minecraft:overworld" and so on. */
    public static String dimension(net.minecraft.client.multiplayer.ClientLevel level) { return level.dimension().identifier().toString(); }

    public static Screen screen() { return Minecraft.getInstance().screen; }

    public static void setScreen(Screen s) { Minecraft.getInstance().setScreen(s); }

    public static boolean hudHidden() { return Minecraft.getInstance().options.hideGui; }

    public static void setHudHidden(boolean hidden) {
        Minecraft.getInstance().options.hideGui = hidden;
    }

    /** A message in your chat (only you see it). */
    public static void chat(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(c, false);
    }
}
