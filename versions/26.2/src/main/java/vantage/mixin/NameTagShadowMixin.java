package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vantage.tweaks.NameTagStyle;

/** Text shadow on nametags (only on the solid pass, not the faint see-through one). */
@Mixin(NameTagFeatureRenderer.class)
public abstract class NameTagShadowMixin {
    @WrapOperation(method = "prepareText", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"), require = 0)
    private static Font.PreparedText vantage$shadow(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow,
                                                    boolean includeEmpty, int bg, Operation<Font.PreparedText> original,
                                                    Font f2, NameTagFeatureRenderer.Submit submit) {
        boolean s = shadow || (NameTagStyle.shadow() && submit.displayMode() == Font.DisplayMode.NORMAL);
        return original.call(font, text, x, y, color, s, includeEmpty, bg);
    }
}
