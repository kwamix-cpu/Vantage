package vantage.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.perf.Performance;

/** Drops particles spawned far from you (Performance page). */
@Mixin(ParticleEngine.class)
public abstract class ParticleCullMixin {
    @Inject(method = "add(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void vantage$cull(Particle particle, CallbackInfo ci) {
        if (particle == null) return;
        ParticleAccessor p = (ParticleAccessor) particle;
        if (!Performance.keepParticle(p.vantage$x(), p.vantage$y(), p.vantage$z())) ci.cancel();
    }
}
