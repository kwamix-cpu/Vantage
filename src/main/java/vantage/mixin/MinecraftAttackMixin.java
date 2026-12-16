package vantage.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.combat.AttackQueue;
import vantage.combat.Combat;

/**
 * Every Attack click, hit or miss. startAttack returned boolean up to 1.21.11; both shapes are
 * listed with require = 0 so whichever exists in this version is used and the other is skipped.
 * If neither matches, only the miss count (accuracy) is lost.
 *
 * Vantage's work for the click is queued at the start and done when startAttack returns, after vanilla has
 * sent the attack (see AttackQueue), so it never holds the attack packet back.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftAttackMixin {
    @Inject(method = "startAttack()Z", at = @At("HEAD"), require = 0)
    private void vantage$swingBool(CallbackInfoReturnable<Boolean> cir) {
        vantage$open();
    }

    @Inject(method = "startAttack()Z", at = @At("RETURN"), require = 0)
    private void vantage$doneBool(CallbackInfoReturnable<Boolean> cir) {
        AttackQueue.close();
    }

    @Inject(method = "startAttack()V", at = @At("HEAD"), require = 0)
    private void vantage$swingVoid(CallbackInfo ci) {
        vantage$open();
    }

    @Inject(method = "startAttack()V", at = @At("RETURN"), require = 0)
    private void vantage$doneVoid(CallbackInfo ci) {
        AttackQueue.close();
    }

    @Unique
    private void vantage$open() {
        AttackQueue.open();
        Minecraft mc = (Minecraft) (Object) this;
        AttackQueue.later(() -> Combat.onStartAttack(mc));
    }
}
