package vantage.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.tweaks.Tweaks;

/** Hide every nametag, or show your own in third person (Tweaks page). */
@Mixin(EntityRenderer.class)
public abstract class NametagMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Entity;D)Z", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$nametag(Entity entity, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (!vantage.perf.Performance.nametagInRange(entity, distance)) { cir.setReturnValue(false); return; }
        Boolean show = Tweaks.nametag(entity);
        if (show != null) cir.setReturnValue(show);
    }
}
