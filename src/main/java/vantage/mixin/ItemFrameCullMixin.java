package vantage.mixin;

import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.perf.Performance;

/** Items and maps in frames seen from behind or far away aren't drawn (Performance page, 1.3.6-beta.22). */
@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameCullMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void vantage$cullFrame(ItemFrame frame, ItemFrameRenderState state, float partialTicks, CallbackInfo ci) {
        Performance.trimFrame(frame, state);
    }
}
