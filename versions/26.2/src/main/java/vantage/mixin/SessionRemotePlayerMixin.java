package vantage.mixin;

import net.minecraft.client.player.RemotePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.session.SessionPlayer;

/**
 * Players keep ticking when the game's tick rate is frozen, so in a paused recording they would drift or
 * fall. While a recording is paused (or has ended), the recorded players hold still.
 */
@Mixin(RemotePlayer.class)
public abstract class SessionRemotePlayerMixin {
    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void vantage$holdWhilePaused(CallbackInfo ci) {
        if (SessionPlayer.frozen()) {
            RemotePlayer self = (RemotePlayer) (Object) this;
            self.setOldPosAndRot();
            self.yHeadRotO = self.yHeadRot;
            self.yBodyRotO = self.yBodyRot;
            ci.cancel();
        }
    }
}
