package vantage.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.compat.HudLayer;

/** The HUD picture (1.3.6-beta.23): drawn just before the game's GUI, into its own texture instead of the screen. */
@Mixin(GuiRenderer.class)
public abstract class HudLayerMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void vantage$drawHud(CallbackInfo ci) {
        if (!HudLayer.isOurs(this)) HudLayer.drawPending();
    }

    @ModifyVariable(method = "executeDrawRange", at = @At("HEAD"), argsOnly = true)
    private RenderTarget vantage$hudTarget(RenderTarget target) {
        return HudLayer.drawing && HudLayer.isOurs(this) && HudLayer.target() != null ? HudLayer.target() : target;
    }
}
