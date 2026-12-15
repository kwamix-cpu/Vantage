package vantage.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.badge.Roles;

/** The Vantage logo, coloured by role, before each Vantage player's name in the tab list. */
@Mixin(PlayerTabOverlay.class)
public abstract class TabBadgeMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$badge(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        try {
            Component tagged = Roles.decorateTab(info, cir.getReturnValue());
            if (tagged != cir.getReturnValue()) cir.setReturnValue(tagged);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("tab badge failed", t);
        }
    }
}
