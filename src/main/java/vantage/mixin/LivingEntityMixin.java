package vantage.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.combat.JumpResets;

/**
 * Exact moments for the jump reset tracker, for your own player only:
 * - jumpFromGround: a real jump. Knockback also lifts you off the ground, so a jump can't be read
 *   from movement without counting every grounded hit as a jump.
 * - handleDamageEvent: the moment the server's "you were hurt" packet is handled, with who hit you,
 *   so the hit is timed below one tick and fall, fire and poison damage can be told apart.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "jumpFromGround()V", at = @At("HEAD"))
    private void vantage$onJump(CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player) {
            try {
                JumpResets.onJump(System.nanoTime());
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("jump hook failed", t);
            }
        }
    }

    // require = 0: if this ever stops matching, hits are still found from the hurt animation (tick timing)
    @Inject(method = "handleDamageEvent(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At("HEAD"), require = 0, cancellable = true)
    private void vantage$onDamage(DamageSource source, CallbackInfo ci) {
        if ((Object) this != Minecraft.getInstance().player) {
            // Instant hits already flashed this hit and played its sound: don't do it a second time
            try {
                if (vantage.combat.InstantHits.alreadyShown(((LivingEntity) (Object) this).getId())) ci.cancel();
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("instant hit check failed", t);
            }
            return;
        }
        net.minecraft.world.entity.Entity by = null;
        try {
            by = source == null ? null : source.getEntity();
        } catch (Throwable ignored) {
        }
        if (by == (Object) this) by = null;
        // only hits from real players count as jump reset chances and as hits taken in a fight; mobs, fall,
        // fire and poison don't
        try {
            JumpResets.onDamage(System.nanoTime(), vantage.combat.FightTracker.isRealPlayer(by));
            vantage.combat.FightTracker.onHurtBy(by);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("damage hook failed", t);
        }
    }
}
