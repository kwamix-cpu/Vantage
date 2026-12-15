package vantage.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.tweaks.InstantSounds;

/** Skips the server's copy of a sound Vantage already played the moment you acted (Instant sounds). */
@Mixin(ClientPacketListener.class)
public abstract class SoundPacketMixin {
    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true, require = 0)
    private void vantage$sound(ClientboundSoundPacket p, CallbackInfo ci) {
        try {
            if (InstantSounds.alreadyPlayed(p.getSound().value(), p.getX(), p.getY(), p.getZ())) ci.cancel();
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "handleSoundEntityEvent", at = @At("HEAD"), cancellable = true, require = 0)
    private void vantage$entitySound(ClientboundSoundEntityPacket p, CallbackInfo ci) {
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (!mc.isSameThread() || mc.level == null) return;   // the entity can only be looked up on the game thread
            var e = mc.level.getEntity(p.getId());
            if (e != null && InstantSounds.alreadyPlayed(p.getSound().value(), e.getX(), e.getY(), e.getZ())) ci.cancel();
        } catch (Throwable ignored) {
        }
    }
}
