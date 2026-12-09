package vantage.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/** Whole-session replays are 26.2 only for now. */
@Mixin(Minecraft.class)
public interface SessionMinecraftAccessor {
}
