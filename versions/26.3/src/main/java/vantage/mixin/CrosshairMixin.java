package vantage.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vantage.compat.Gfx;
import vantage.crosshair.Crosshair;

/**
 * Wraps the sprite draws inside vanilla's Hud.extractCrosshair instead of replacing the method, so every
 * vanilla rule (first person, spectators, F1, the F3 debug crosshair) still decides whether a crosshair
 * shows. Each sprite goes to {@link Crosshair#onVanillaSprite}, which picks by sprite id. Approach from
 * KWAMSTER 1.1.0 (MIT, builtdoor). require = 0: if another mod rewrites the crosshair, the game still
 * starts and draws theirs or vanilla's.
 */
@Mixin(Hud.class)
public abstract class CrosshairMixin {
    @WrapWithCondition(method = "extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"),
            require = 0)
    private boolean vantage$sprite(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        return Crosshair.onVanillaSprite(new Gfx(g), sprite);
    }

    @WrapWithCondition(method = "extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"),
            require = 0)
    private boolean vantage$progress(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite,
                                     int tw, int th, int u, int v, int x, int y, int w, int h) {
        return Crosshair.onVanillaSprite(new Gfx(g), sprite);
    }
}
