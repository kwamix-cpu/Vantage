package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vantage.tweaks.NameTagStyle;

/** Nametag size, background and see-through, from the Nametags page. */
@Mixin(SubmitNodeCollection.class)
public abstract class NameTagStyleMixin {
    @ModifyVariable(method = "submitNameTag", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private boolean vantage$seeThrough(boolean seeThrough) {
        return NameTagStyle.seeThrough(seeThrough);
    }

    @WrapOperation(method = "submitNameTag", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"), require = 0)
    private void vantage$scale(PoseStack pose, float x, float y, float z, Operation<Void> original) {
        float s = NameTagStyle.scale();
        original.call(pose, x * s, y * s, z * s);
        if (s != 1f) pose.translate(0f, 9f / s - 9f, 0f); // keep the bottom of the tag where the game puts it
    }

    @ModifyArg(method = "submitNameTag", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/NameTagFeatureRenderer$Submit;<init>(Lorg/joml/Matrix4fc;FFLnet/minecraft/network/chat/Component;IIILnet/minecraft/client/gui/Font$DisplayMode;)V"), index = 6, require = 0)
    private int vantage$background(int bg) {
        return NameTagStyle.background(bg);
    }
}
