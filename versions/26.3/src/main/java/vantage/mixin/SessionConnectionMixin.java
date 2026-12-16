package vantage.mixin;

import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vantage.session.SessionRecorder;

/** Feeds the game's connection to the whole-session recorder (only reads; never changes a packet). */
@Mixin(Connection.class)
public abstract class SessionConnectionMixin {
    @Inject(method = "setupInboundProtocol", at = @At("HEAD"), require = 0)
    private <T extends PacketListener> void vantage$protocol(ProtocolInfo<T> info, T listener, CallbackInfo ci) {
        try {
            SessionRecorder.onInboundProtocol((Connection) (Object) this, info);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("session protocol hook failed", t);
        }
    }

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), require = 0)
    private void vantage$packet(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        try {
            SessionRecorder.onPacket((Connection) (Object) this, packet);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("session recorder packet hook failed", t);
        }
    }

    @Inject(method = "handleDisconnection", at = @At("HEAD"), require = 0)
    private void vantage$closed(CallbackInfo ci) {
        SessionRecorder.onDisconnect((Connection) (Object) this);
    }
}
