package vantage.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.Consumer;

/** Fabric and Minecraft registrations whose names differ between versions. */
public final class Hooks {
    private Hooks() {}

    /** Vantage's Controls category. Registering the same id twice throws, so it is made once and reused. */
    private static KeyMapping.Category category;

    /** Registers a keybind in Vantage's own category of the Controls screen. keyCode is a GLFW key code. */
    public static KeyMapping key(String name, int keyCode) {
        if (category == null) category = KeyMapping.Category.register(Mc.id("vantage"));
        KeyMapping key = new KeyMapping(name, InputConstants.Type.KEYBOARD, Keys.toGame(keyCode), category);
        return net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(key);
    }

    /** Draws on the HUD every frame, after everything else. */
    public static void hud(Consumer<Gfx> draw) {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(Mc.id("hud"), (g, tick) -> draw.accept(new Gfx(g)));
    }

    /** Runs after the world is drawn and before menus and the HUD. */
    public static void afterWorld(Runnable r) {
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.END_MAIN.register(context -> r.run());
    }

    /** Adds a button to a screen that was just opened. */
    public static void addButton(Screen screen, Button button) {
        net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen).add(button);
    }

    /** Client command builders (/vantage). */
    public static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> literal(String name) {
        return net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal(name);
    }

    public static <T> com.mojang.brigadier.builder.RequiredArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource, T> argument(String name, com.mojang.brigadier.arguments.ArgumentType<T> type) {
        return net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument(name, type);
    }
}
