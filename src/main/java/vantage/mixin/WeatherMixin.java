package vantage.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.tweaks.Tweaks;

/** The weather you see (Tweaks page). Only the client's world; require = 0 so the game starts if this ever moves. */
@Mixin(Level.class)
public abstract class WeatherMixin {
    @Inject(method = "getRainLevel(F)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$rain(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientLevel)) return;
        float r = Tweaks.rain();
        if (r >= 0) cir.setReturnValue(r);
    }

    @Inject(method = "getThunderLevel(F)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$thunder(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (!((Object) this instanceof ClientLevel)) return;
        float t = Tweaks.thunder();
        // thunder only shows while it rains: the game multiplies the two
        if (t >= 0) cir.setReturnValue(t);
    }
}
