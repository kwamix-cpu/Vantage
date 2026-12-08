package vantage.mixin;

import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.combat.BetterHitReg;

@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Inject(method = "channelActive", at = @At("HEAD"))
    private void vantage$onActive(ChannelHandlerContext ctx, CallbackInfo ci) {
        BetterHitReg.onChannelActive(ctx.channel());
    }
}
