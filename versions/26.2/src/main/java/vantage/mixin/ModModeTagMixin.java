package vantage.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.remote.ModMode;

/** Mod Mode: a line above a staff member's nametag, one line higher, drawn like the name itself (see {@link ModMode}). */
@Mixin(EntityRenderer.class)
public abstract class ModModeTagMixin {
    @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"), require = 0)
    private void vantage$modMode(EntityRenderState s, PoseStack pose, SubmitNodeCollector out, CameraRenderState cam, int offset, CallbackInfo ci) {
        try {
            if (!(s instanceof AvatarRenderState a) || s.nameTag == null) return;
            Component tag = ModMode.tag(a.id);
            if (tag == null) return;
            pose.translate(0f, 9f * 1.15f * 0.025f, 0f);
            out.submitNameTag(pose, s.nameTagAttachment, offset, tag, !s.isDiscrete, s.lightCoords, cam);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("mod mode tag failed", t);
        }
    }
}
