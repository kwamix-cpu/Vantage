package vantage.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.compat.HudLayer;

import java.util.List;

/** The HUD picture (1.3.6-beta.23): drawn just before the game's GUI, into its own texture instead of the screen. */
@Mixin(GuiRenderer.class)
public abstract class HudLayerMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void vantage$seeMain(GuiRenderState state, MultiBufferSource.BufferSource buffers, SubmitNodeCollector collector,
                                 FeatureRenderDispatcher features, List<PictureInPictureRenderer<?>> pips, CallbackInfo ci) {
        if (HudLayer.mainBuffers == null && !pips.isEmpty()) {
            HudLayer.mainBuffers = buffers;
            HudLayer.mainCollector = collector;
            HudLayer.mainFeatures = features;
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void vantage$drawHud(GpuBufferSlice fog, CallbackInfo ci) {
        if (!HudLayer.isOurs(this)) HudLayer.drawPending(fog);
    }

    @ModifyVariable(method = "executeDrawRange", at = @At("HEAD"), argsOnly = true)
    private RenderTarget vantage$hudTarget(RenderTarget target) {
        return HudLayer.drawing && HudLayer.isOurs(this) && HudLayer.target() != null ? HudLayer.target() : target;
    }
}
