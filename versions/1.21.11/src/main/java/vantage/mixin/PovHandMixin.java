package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vantage.replay.PovView;

/**
 * Watching a replay through a player's eyes: the first-person hand is theirs (their skin, held item,
 * swings and item swaps) instead of yours, drawn by the game's own arm and item code. require = 0: if
 * another mod changes the hand, the game still starts and replays just show no hand.
 */
@Mixin(GameRenderer.class)
public abstract class PovHandMixin {
    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"), require = 0)
    private GameType vantage$povMode(MultiPlayerGameMode gm, Operation<GameType> original) {
        return PovView.player() != null ? GameType.SURVIVAL : original.call(gm);
    }

    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V"),
            require = 0)
    private void vantage$povHands(ItemInHandRenderer r, float pt, PoseStack pose, SubmitNodeCollector out, LocalPlayer you, int light,
                                  Operation<Void> original) {
        AbstractClientPlayer p = PovView.player();
        if (p == null) {
            original.call(r, pt, pose, out, you, light);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            int theirLight = mc.getEntityRenderDispatcher().getPackedLightCoords(p, pt);
            hands((PovHandAccessor) r, p, pt, pose, out, theirLight);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("replay first-person hand failed", t);
        }
        mc.gameRenderer.getFeatureRenderDispatcher().renderAllFeatures();
        mc.renderBuffers().bufferSource().endBatch();
    }

    /** ItemInHandRenderer.renderHandsWithItems, for any player. */
    private static void hands(PovHandAccessor r, AbstractClientPlayer p, float pt, PoseStack pose, SubmitNodeCollector out, int light) {
        float attack = p.getAttackAnim(pt);
        InteractionHand attackHand = p.swingingArm == null ? InteractionHand.MAIN_HAND : p.swingingArm;
        float xRot = p.getViewXRot(pt);
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        boolean drawMain = true, drawOff = true;
        boolean bowLike = main.is(Items.BOW) || off.is(Items.BOW) || main.is(Items.CROSSBOW) || off.is(Items.CROSSBOW);
        if (bowLike) {
            if (p.isUsingItem()) {
                ItemStack used = p.getUseItem();
                if (used.is(Items.BOW) || used.is(Items.CROSSBOW)) {
                    drawMain = p.getUsedItemHand() == InteractionHand.MAIN_HAND;
                    drawOff = !drawMain;
                } else if (p.getUsedItemHand() == InteractionHand.MAIN_HAND && charged(off)) {
                    drawOff = false;
                }
            } else if (charged(main)) {
                drawOff = false;
            }
        }
        pose.mulPose(Axis.XP.rotationDegrees(PovView.swayX(p, pt) * 0.1F));
        pose.mulPose(Axis.YP.rotationDegrees(PovView.swayY(p, pt) * 0.1F));
        var models = Minecraft.getInstance().getItemModelResolver();
        if (drawMain) {
            float inv = models.swapAnimationScale(PovView.mainItem) * (1 - PovView.height(true, pt));
            r.vantage$renderArmWithItem(p, pt, xRot, InteractionHand.MAIN_HAND, attackHand == InteractionHand.MAIN_HAND ? attack : 0,
                    PovView.mainItem, inv, pose, out, light);
        }
        if (drawOff) {
            float inv = models.swapAnimationScale(PovView.offItem) * (1 - PovView.height(false, pt));
            r.vantage$renderArmWithItem(p, pt, xRot, InteractionHand.OFF_HAND, attackHand == InteractionHand.OFF_HAND ? attack : 0,
                    PovView.offItem, inv, pose, out, light);
        }
    }

    private static boolean charged(ItemStack s) {
        return s.is(Items.CROSSBOW) && CrossbowItem.isCharged(s);
    }
}
