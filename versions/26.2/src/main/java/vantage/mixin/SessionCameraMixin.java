package vantage.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.session.SessionCamera;

/**
 * While a recording plays, places the camera where the replay camera is (following the player, orbiting
 * or flying free) every frame, after the game set it up from the camera entity and before the frame is
 * culled and drawn. require = 0 so the game still starts if another mod changes this method.
 */
@Mixin(Camera.class)
public abstract class SessionCameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "alignWithEntity(F)V", at = @At("TAIL"), require = 0)
    private void vantage$sessionCamera(float partialTick, CallbackInfo ci) {
        double[] c;
        try {
            c = SessionCamera.frame();
        } catch (Throwable t) {
            return;
        }
        if (c == null) return;
        setRotation((float) c[3], (float) c[4]);
        setPosition(c[0], c[1], c[2]);
    }
}
