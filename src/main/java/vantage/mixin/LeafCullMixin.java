package vantage.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vantage.perf.Performance;

/**
 * Leaf faces pressed against other leaves aren't drawn (Performance page, 1.3.6-beta.22). The game and Sodium both ask
 * this method while building chunks, so it works with either.
 */
@Mixin(LeavesBlock.class)
public abstract class LeafCullMixin {
    @Inject(method = "skipRendering", at = @At("HEAD"), cancellable = true, require = 0)
    private void vantage$cullLeaves(BlockState self, BlockState neighbour, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (Performance.skipLeafFace(neighbour, side)) cir.setReturnValue(true);
    }
}
