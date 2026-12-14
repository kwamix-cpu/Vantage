package vantage.mixin;

import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.tweaks.Tweaks;

/** Recolours the F3 + B hitboxes (Tweaks page): the box, the one you look at, i-frames, and the eye line. */
@Mixin(EntityHitboxDebugRenderer.class)
public abstract class HitboxColorMixin {
    @Inject(method = "showHitboxes", at = @At("HEAD"), require = 0)
    private void vantage$which(Entity entity, float partialTick, boolean server, CallbackInfo ci) {
        Tweaks.hitboxFor(entity);
    }

    @ModifyArg(method = "showHitboxes", at = @At(value = "INVOKE", target = "Lnet/minecraft/gizmos/GizmoStyle;stroke(I)Lnet/minecraft/gizmos/GizmoStyle;"), require = 0)
    private int vantage$color(int color) {
        return Tweaks.hitboxColor(color);
    }
}
