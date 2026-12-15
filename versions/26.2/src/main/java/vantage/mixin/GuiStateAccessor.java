package vantage.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The GUI's render state behind a drawing context, so the HUD cache can hand it elements again. */
@Mixin(net.minecraft.client.gui.GuiGraphicsExtractor.class)
public interface GuiStateAccessor {
    @Accessor("guiRenderState")
    net.minecraft.client.renderer.state.gui.GuiRenderState vantage$state();
}
