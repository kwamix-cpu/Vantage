package vantage.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.3 keeps a living entity's arm swing in a SwingState (read by Mc.swingTime). */
@Mixin(LivingEntity.class)
public interface LivingSwingAccessor {
    @Accessor("swingState")
    LivingEntity.SwingState vantage$swingState();
}
