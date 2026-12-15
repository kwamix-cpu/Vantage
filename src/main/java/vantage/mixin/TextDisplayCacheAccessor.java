package vantage.mixin;

import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the role badge drop a text display's cached lines when the logo it should carry changes. */
@Mixin(Display.TextDisplay.class)
public interface TextDisplayCacheAccessor {
    @Accessor("clientDisplayCache")
    void vantage$setClientDisplayCache(Display.TextDisplay.CachedInfo info);
}
