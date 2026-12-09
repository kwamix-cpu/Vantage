package vantage.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;

/** Whole-session replays are 26.2 only for now. */
@Mixin(AbstractClientPlayer.class)
public abstract class SessionSpectatorMixin {
}
