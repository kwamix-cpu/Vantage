package vantage.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.perf.Performance;

/** A lower frame rate while the game is in the background (Performance page). */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitMixin {
    @Inject(method = "getFramerateLimit()I", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$background(CallbackInfoReturnable<Integer> cir) {
        int v = cir.getReturnValueI();
        int capped = Performance.framerateLimit(v);
        if (capped != v) cir.setReturnValue(capped);
    }
}
