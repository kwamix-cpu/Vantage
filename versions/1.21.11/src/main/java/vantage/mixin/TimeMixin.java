package vantage.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.tweaks.Tweaks;

/** The time of day you see (Tweaks page). On 1.21.11 the client world's day time comes from here. */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class TimeMixin {
    @Inject(method = "getDayTime", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$time(CallbackInfoReturnable<Long> cir) {
        long t = cir.getReturnValueJ();
        long s = Tweaks.dayTicks(t);
        if (s != t) cir.setReturnValue(s);
    }
}
