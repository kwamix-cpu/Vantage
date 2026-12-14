package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import vantage.badge.NickHider;

/** Nick hider's "Hide your skin": you wear the default skin on your own screen. */
@Mixin(PlayerInfo.class)
public abstract class NickSkinMixin {
    @Shadow public abstract GameProfile getProfile();

    @WrapMethod(method = "getSkin")
    private PlayerSkin vantage$skin(Operation<PlayerSkin> original) {
        GameProfile p = getProfile();
        if (p != null && NickHider.hideSkin(p.id())) return DefaultPlayerSkin.get(p.id());
        return original.call();
    }
}
