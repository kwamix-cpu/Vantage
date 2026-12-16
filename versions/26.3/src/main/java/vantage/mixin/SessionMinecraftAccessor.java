package vantage.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the session replay hand the game its connection while the replay world is being set up. */
@Mixin(Minecraft.class)
public interface SessionMinecraftAccessor {
    @Accessor("pendingConnection")
    void vantage$setPendingConnection(Connection connection);
}
