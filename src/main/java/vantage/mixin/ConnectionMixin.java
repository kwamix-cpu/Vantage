package vantage.mixin;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.combat.BetterHitReg;

/** Keeps the Netty channel of each connection (Connection no longer exposes it) and sets TCP_NODELAY early. */
@Mixin(Connection.class)
public abstract class ConnectionMixin implements BetterHitReg.ChannelHolder {
    @Unique
    private volatile Channel vantage$channel;

    @Inject(method = "channelActive", at = @At("HEAD"))
    private void vantage$onActive(ChannelHandlerContext ctx, CallbackInfo ci) {
        vantage$channel = ctx.channel();
        BetterHitReg.onChannelActive(ctx.channel());
    }

    @Override
    public Channel vantage$channel() { return vantage$channel; }
}
