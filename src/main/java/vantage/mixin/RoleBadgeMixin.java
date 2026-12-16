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
    /** Each entity's name tag last frame (render thread only); entries go with their entities. */
    private static final java.util.Map<Entity, Component> vantage$last = new java.util.WeakHashMap<>();

    @Inject(method = "getNameTag(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$badge(Entity entity, CallbackInfoReturnable<Component> cir) {
        try {
            Component tagged = vantage.tweaks.NameTagStyle.withStats(entity, Roles.decorate(entity, cir.getReturnValue()));
            // 1.3.6-beta.19: the game builds a new name every frame, and lays its text out again (bidi) each time.
            // Handing back last frame's equal name keeps that layout, which the game caches on the name itself.
            if (tagged != null && vantage.config.Prefs.Performance.NAMETAG_REUSE.on()) {
                Component prev = vantage$last.get(entity);
                if (prev != null && prev != tagged && prev.equals(tagged)) tagged = prev;
                else if (prev != tagged) vantage$last.put(entity, tagged);
            }
            if (tagged != cir.getReturnValue()) cir.setReturnValue(tagged);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("role badge failed", t);
        }
    }
}
