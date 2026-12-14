package vantage.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vantage.config.Prefs;
import vantage.ui.TitleMenuScreen;

/**
 * Swaps Minecraft's title screen for Vantage's main menu while Appearance > Custom main menu is on. Also
 * catches closing a screen with no world loaded, which Minecraft turns into a title screen further down.
 * require = 0 so the game still starts (with the vanilla menu) if another mod changes this method.
 */
@Mixin(net.minecraft.client.Minecraft.class)
public abstract class TitleMenuMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
    private Screen vantage$titleMenu(Screen screen) {
        try {
            if (screen instanceof TitleMenuScreen) return screen;
            if (TitleMenuScreen.replaces(screen)) return new TitleMenuScreen();
            if (screen == null && Minecraft.getInstance().level == null && !TitleMenuScreen.openingVanilla
                    && Prefs.Appearance.TITLE_MENU.on()) return new TitleMenuScreen();
        } catch (Throwable ignored) {
            // never stop a screen from opening because of the menu swap
        }
        return screen;
    }
}
