package vantage.combat;

import vantage.config.Prefs;

import io.netty.channel.Channel;
import io.netty.channel.socket.SocketChannelConfig;

/** "BetterHitReg": turns off Nagle's algorithm so your attack packets leave immediately. */
public final class BetterHitReg {
    private static volatile String status = "No connection yet";

    private BetterHitReg() {}

    public static String status() { return status; }

    public static void apply(Channel channel) {
        try {
            if (!Prefs.HitReg.TCP_NODELAY.on()) {
                status = "Disabled by you";
                return;
            }
            if (channel.config() instanceof SocketChannelConfig socket) {
                boolean already = socket.isTcpNoDelay();
                socket.setTcpNoDelay(true);
                status = already ? "On" : "On (enabled by Vantage)";
            } else {
                status = "Not used in singleplayer";
            }
        } catch (Exception e) {
            status = "Failed: " + e.getClass().getSimpleName();
            vantage.Vantage.LOG.warn("Could not set TCP_NODELAY", e);
        }
    }
}
