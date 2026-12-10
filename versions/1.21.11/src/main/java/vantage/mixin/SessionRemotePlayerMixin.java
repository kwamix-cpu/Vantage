package vantage.mixin;

import net.minecraft.client.player.RemotePlayer;
import org.spongepowered.asm.mixin.Mixin;

/** Whole-session replays are 26.2 only for now. */
@Mixin(RemotePlayer.class)
public abstract class SessionRemotePlayerMixin {
}
