package vantage.mixin;

import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;

/** Whole-session recording is 26.2 only for now; nothing to hook on 1.21.11. */
@Mixin(Connection.class)
public abstract class SessionConnectionMixin {
}
