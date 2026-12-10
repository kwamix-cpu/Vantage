package vantage.mixin;

import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;

/** Whole-session replays are 26.2 only for now. */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public interface SessionPlayerInfoAccessor {
}
