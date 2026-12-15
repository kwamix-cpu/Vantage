package vantage.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.perf.Performance;

/** Skips far block entities (Performance page). The game already handles a null render state: nothing is drawn. */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullMixin {
    @Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void vantage$cull(CallbackInfoReturnable<Object> cir, @Local(argsOnly = true) BlockEntity be) {
        if (!Performance.blockEntityInRange(be)) cir.setReturnValue(null);
    }
}
