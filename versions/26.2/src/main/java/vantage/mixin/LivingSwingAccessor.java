package vantage.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Only used on 26.3, where the arm swing moved into a SwingState; the fields are public here. */
@Mixin(LivingEntity.class)
public interface LivingSwingAccessor {
}
