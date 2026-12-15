package vantage.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.tweaks.Tweaks;

/** Players and mobs decide their nametag here (the game hides your own); see {@link NametagMixin}. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingNametagMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$nametag(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (!vantage.perf.Performance.nametagInRange(entity, distance)) { cir.setReturnValue(false); return; }
        Boolean show = Tweaks.nametag(entity);
        if (show != null) cir.setReturnValue(show);
    }
}
