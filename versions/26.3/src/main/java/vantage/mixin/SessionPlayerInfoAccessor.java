package vantage.mixin;

import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.EnumSet;
import java.util.List;

/** Lets a recording started mid-game write down the tab list it can see (the packet only builds from server players). */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public interface SessionPlayerInfoAccessor {
    @Mutable @Accessor("actions")
    void vantage$setActions(EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions);

    @Mutable @Accessor("entries")
    void vantage$setEntries(List<ClientboundPlayerInfoUpdatePacket.Entry> entries);
}
