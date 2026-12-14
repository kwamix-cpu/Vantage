package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.contextualbar.ExperienceBarRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vantage.replay.PovView;

/** Watching a replay through a player's eyes: the XP bar fills to their progress, not yours. */
@Mixin(ExperienceBarRenderer.class)
public abstract class PovXpBarMixin {
    @WrapOperation(method = "renderBackground", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/LocalPlayer;experienceProgress:F"), require = 0)
    private float vantage$povProgress(LocalPlayer you, Operation<Float> original) {
        AbstractClientPlayer p = PovView.player();
        return p != null ? p.experienceProgress : original.call(you);
    }
}
