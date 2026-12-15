package vantage.mixin;

import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import vantage.tweaks.NameTagStyle;

/** Text shadow on nametags (only on the solid pass, not the faint see-through one). */
@Mixin(NameTagFeatureRenderer.class)
public abstract class NameTagShadowMixin {
    @ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)V", ordinal = 1), index = 4, require = 0)
    private boolean vantage$shadow(boolean shadow) {
        return shadow || NameTagStyle.shadow();
    }
}
