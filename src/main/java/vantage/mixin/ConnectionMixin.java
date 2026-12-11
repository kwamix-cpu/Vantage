package vantage.mixin;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.combat.BetterHitReg;

/** Keeps the Netty channel of each connection (Connection no longer exposes it), sets TCP_NODELAY early, and times incoming damage events. */
@Mixin(Connection.class)
public abstract class ConnectionMixin implements BetterHitReg.ChannelHolder {
    @Unique
    private volatile Channel vantage$channel;

    @Inject(method = "channelActive", at = @At("HEAD"))
    private void vantage$onActive(ChannelHandlerContext ctx, CallbackInfo ci) {
        vantage$channel = ctx.channel();
        BetterHitReg.onChannelActive(ctx.channel());
    }

    /** Every received packet, on the network thread as it arrives: hit registration times the server's damage events here. */
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void vantage$onRead(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        // never let a Vantage error escape here: it would break the packet (position, knockback...) it rode in on
        try {
            vantage.combat.HitReg.onPacket(packet);
            vantage.combat.KitStats.onPacket(packet);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("hit registration packet hook failed", t);
        }
    }

    @Override
    public Channel vantage$channel() { return vantage$channel; }
}
