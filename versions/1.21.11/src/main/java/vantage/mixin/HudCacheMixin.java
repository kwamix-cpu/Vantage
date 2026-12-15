package vantage.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.gui.render.state.GuiItemRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.render.state.GuiTextRenderState;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import vantage.compat.HudCache;

/** Notes what a HUD element hands the GUI while the HUD cache is recording it (only then). */
@Mixin(GuiRenderState.class)
public abstract class HudCacheMixin {
    @Inject(method = "submitGuiElement", at = @At("HEAD"), require = 0)
    private void vantage$element(GuiElementRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.ELEMENT, s); }

    @Inject(method = "submitBlitToCurrentLayer", at = @At("HEAD"), require = 0)
    private void vantage$blit(BlitRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.BLIT, s); }

    @Inject(method = "submitGlyphToCurrentLayer", at = @At("HEAD"), require = 0)
    private void vantage$glyph(GuiElementRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.GLYPH, s); }

    @Inject(method = "submitText", at = @At("HEAD"), require = 0)
    private void vantage$text(GuiTextRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.TEXT, s); }

    // items and 3D pictures are drawn fresh every frame: an element that uses them isn't cached
    @Inject(method = "submitItem", at = @At("HEAD"), require = 0)
    private void vantage$item(GuiItemRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.spoil(); }

    @Inject(method = "submitPicturesInPictureState", at = @At("HEAD"), require = 0)
    private void vantage$pip(PictureInPictureRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.spoil(); }

    @Inject(method = {"nextStratum", "blurBeforeThisStratum"}, at = @At("HEAD"), require = 0)
    private void vantage$stratum(CallbackInfo ci) { if (HudCache.recording) HudCache.spoil(); }
}
