package vantage.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.remote.ModMode;

/** Mod Mode: a line above a staff member's nametag, one line higher, drawn like the name itself (see {@link ModMode}). */
@Mixin(AvatarRenderer.class)
public abstract class ModModeTagMixin {
    @Inject(method = "submitNameTag(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"), require = 0)
    private void vantage$modMode(AvatarRenderState s, PoseStack pose, SubmitNodeCollector out, CameraRenderState cam, CallbackInfo ci) {
        try {
            net.minecraft.world.entity.player.Player p = ModMode.player(s.id);
            Component tag = ModMode.tagFor(p);
            if (tag == null) return;
            float line = 9f * 1.15f * 0.025f;
            if (s.nameTag != null && s.nameTagAttachment != null) {
                // one line above the game's own nametag (and above a below-name score)
                pose.translate(0f, line, 0f);
                out.submitNameTag(pose, s.nameTagAttachment, s.showExtraEars ? -10 : 0, tag, !s.isDiscrete, s.lightCoords, s.distanceToCameraSq, cam);
                return;
            }
            // The game isn't drawing their name: the server hides it to draw its own tag, or it's you in third
            // person. Draw the line where the name would be (above an armour stand tag). Other players' lines never show
            // through walls here, so a hidden name can't give anyone away; your own is drawn like a normal nametag.
            if (s.distanceToCameraSq > 64 * 64 || !ModMode.drawWithoutName(p)) return;
            pose.translate(0f, line * ModMode.linesUp(p), 0f);
            out.submitNameTag(pose, new net.minecraft.world.phys.Vec3(0, s.boundingBoxHeight, 0), s.showExtraEars ? -10 : 0, tag, p == net.minecraft.client.Minecraft.getInstance().player, s.lightCoords, s.distanceToCameraSq, cam);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("mod mode tag failed", t);
        }
    }
}
