package vantage.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import vantage.compat.HudCache;

/** Notes what a HUD element hands the GUI while the HUD cache is recording it (only then). */
@Mixin(GuiRenderState.class)
public abstract class HudCacheMixin {
    @Inject(method = "addGuiElement", at = @At("HEAD"), require = 0)
    private void vantage$element(GuiElementRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.ELEMENT, s); }

    @Inject(method = "addBlitToCurrentLayer", at = @At("HEAD"), require = 0)
    private void vantage$blit(BlitRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.BLIT, s); }

    @Inject(method = "addGlyphToCurrentLayer", at = @At("HEAD"), require = 0)
    private void vantage$glyph(GuiElementRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.GLYPH, s); }

    @Inject(method = "addText", at = @At("HEAD"), require = 0)
    private void vantage$text(GuiTextRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.note(HudCache.TEXT, s); }

    // items and 3D pictures are drawn fresh every frame: an element that uses them isn't cached
    @Inject(method = "addItem", at = @At("HEAD"), require = 0)
    private void vantage$item(GuiItemRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.spoil(); }

    @Inject(method = "addPicturesInPictureState", at = @At("HEAD"), require = 0)
    private void vantage$pip(PictureInPictureRenderState s, CallbackInfo ci) { if (HudCache.recording) HudCache.spoil(); }

    @Inject(method = {"nextStratum", "blurBeforeThisStratum"}, at = @At("HEAD"), require = 0)
    private void vantage$stratum(CallbackInfo ci) { if (HudCache.recording) HudCache.spoil(); }
}
