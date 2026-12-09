package vantage.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vantage.compat.Gfx;
import vantage.crosshair.Crosshair;

/**
 * Wraps the sprite draws inside vanilla's Gui.renderCrosshair instead of replacing the method, so every
 * vanilla rule (first person, spectators, F1, the F3 debug crosshair) still decides whether a crosshair
 * shows. Each sprite goes to {@link Crosshair#onVanillaSprite}, which picks by sprite id. Approach from
 * KWAMSTER 1.1.0 (MIT, builtdoor). require = 0: if another mod rewrites the crosshair, the game still
 * starts and draws theirs or vanilla's.
 */
@Mixin(Gui.class)
public abstract class CrosshairMixin {
    @WrapWithCondition(method = "renderCrosshair(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"),
            require = 0)
    private boolean vantage$sprite(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        return Crosshair.onVanillaSprite(new Gfx(g), sprite);
    }

    @WrapWithCondition(method = "renderCrosshair(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"),
            require = 0)
    private boolean vantage$progress(GuiGraphics g, RenderPipeline pipeline, Identifier sprite,
                                     int tw, int th, int u, int v, int x, int y, int w, int h) {
        return Crosshair.onVanillaSprite(new Gfx(g), sprite);
    }
}
