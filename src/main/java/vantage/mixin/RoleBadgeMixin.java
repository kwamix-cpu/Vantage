package vantage.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.badge.Roles;

/** Puts the Vantage logo, coloured by role, in front of a player's nametag (see {@link Roles}). */
@Mixin(EntityRenderer.class)
public abstract class RoleBadgeMixin {
    @Inject(method = "getNameTag(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$badge(Entity entity, CallbackInfoReturnable<Component> cir) {
        try {
            Component tagged = vantage.tweaks.NameTagStyle.withStats(entity, Roles.decorate(entity, cir.getReturnValue()));
            if (tagged != cir.getReturnValue()) cir.setReturnValue(tagged);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("role badge failed", t);
        }
    }
}
