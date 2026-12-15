package vantage.mixin;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticleAccessor {
    @Accessor("x") double vantage$x();
    @Accessor("y") double vantage$y();
    @Accessor("z") double vantage$z();
}
