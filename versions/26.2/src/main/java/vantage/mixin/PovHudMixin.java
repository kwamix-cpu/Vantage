package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vantage.replay.PovView;

/**
 * Watching a replay through a player's eyes: the game's HUD is theirs. The hotbar, hearts and hunger
 * already follow the camera player; this adds the rest (survival HUD even when your camera is a
 * spectator, their XP level and armour points, the crosshair). require = 0 throughout.
 */
@Mixin(Hud.class)
public abstract class PovHudMixin {
    @WrapOperation(method = {"extractHotbarAndDecorations", "extractCrosshair"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"), require = 0)
    private GameType vantage$povMode(MultiPlayerGameMode gm, Operation<GameType> original) {
        return PovView.player() != null ? GameType.SURVIVAL : original.call(gm);
    }

    @WrapOperation(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;canHurtPlayer()Z"), require = 0)
    private boolean vantage$povHearts(MultiPlayerGameMode gm, Operation<Boolean> original) {
        return PovView.player() != null || original.call(gm);
    }

    @WrapOperation(method = {"extractHotbarAndDecorations", "nextContextualInfoState"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;hasExperience()Z"), require = 0)
    private boolean vantage$povXp(MultiPlayerGameMode gm, Operation<Boolean> original) {
        return PovView.player() != null || original.call(gm);
    }

    @WrapOperation(method = "extractHotbarAndDecorations", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/LocalPlayer;experienceLevel:I"), require = 0)
    private int vantage$povLevel(LocalPlayer you, Operation<Integer> original) {
        AbstractClientPlayer p = PovView.player();
        return p != null ? p.experienceLevel : original.call(you);
    }

    @WrapOperation(method = "extractArmor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getArmorValue()I"), require = 0)
    private static int vantage$povArmor(Player player, Operation<Integer> original) {
        AbstractClientPlayer p = PovView.player();
        return p != null && p == player ? PovView.armor(p) : original.call(player);
    }
}
