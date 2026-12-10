package vantage.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;

/** Whole-session replays are 26.2 only for now. */
@Mixin(Camera.class)
public abstract class SessionCameraMixin {
}
