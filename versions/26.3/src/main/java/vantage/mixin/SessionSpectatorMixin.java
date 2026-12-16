package vantage.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.session.SessionPlayer;

/** While watching a session replay, the camera player is a spectator: it flies through walls and is invisible. */
@Mixin(AbstractClientPlayer.class)
public abstract class SessionSpectatorMixin {
    @Inject(method = "gameMode", at = @At("HEAD"), cancellable = true, require = 0)
    private void vantage$spectator(CallbackInfoReturnable<GameType> cir) {
        if ((Object) this instanceof LocalPlayer && SessionPlayer.cameraIsSpectator()) cir.setReturnValue(GameType.SPECTATOR);
    }
}
