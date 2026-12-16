package vantage.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Ticks since the current swing started (what swingTime was before 26.3). */
@Mixin(LivingEntity.SwingState.class)
public interface SwingStateAccessor {
    @Accessor("ticks")
    int vantage$ticks();
}
