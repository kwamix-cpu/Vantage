package vantage.mixin;

import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.tweaks.Tweaks;

/** The time of day you see (Tweaks page). From 26.1 the client's world clocks answer here. */
@Mixin(ClientClockManager.class)
public abstract class TimeMixin {
    @Inject(method = "getTotalTicks", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$time(Holder<WorldClock> clock, CallbackInfoReturnable<Long> cir) {
        long t = cir.getReturnValueJ();
        long s = Tweaks.dayTicks(t);
        if (s != t) cir.setReturnValue(s);
    }
}
