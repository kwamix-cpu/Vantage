package vantage.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.replay.Replay3D;

/**
 * Lets the 3D replay's camera zoom (FOV from camera keyframes or the free camera's zoom) without touching
 * the player's FOV setting. Only while a replay is filming, and only for the world (not the hand);
 * require = 0 so the game still starts if another mod changes this method.
 */
@Mixin(GameRenderer.class)
public abstract class FovMixin {
    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void vantage$replayFov(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
        if (!useFovSetting) return;
        float f = Replay3D.fovOverride();
        if (f > 0) cir.setReturnValue(f);
    }
}
