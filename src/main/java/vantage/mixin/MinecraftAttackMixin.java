package vantage.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.combat.Combat;

/**
 * Every Attack click, hit or miss. startAttack returned boolean up to 1.21.11; both shapes are
 * listed with require = 0 so whichever exists in this version is used and the other is skipped.
 * If neither matches, only the miss count (accuracy) is lost.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftAttackMixin {
    @Inject(method = "startAttack()Z", at = @At("HEAD"), require = 0)
    private void vantage$swingBool(CallbackInfoReturnable<Boolean> cir) {
        Combat.onStartAttack((Minecraft) (Object) this);
    }

    @Inject(method = "startAttack()V", at = @At("HEAD"), require = 0)
    private void vantage$swingVoid(CallbackInfo ci) {
        Combat.onStartAttack((Minecraft) (Object) this);
    }
}
