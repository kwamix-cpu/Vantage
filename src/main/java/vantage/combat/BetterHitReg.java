package vantage.combat;

import vantage.config.Prefs;
import vantage.ui.Theme;

import io.netty.channel.Channel;
import io.netty.channel.socket.SocketChannelConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;

/**
 * "Optimizer" (called BetterHitReg before 1.3). Since 1.3.4-beta.5 it is read-only: it never changes the
 * socket to the server (no TCP_NODELAY writes, no IP traffic-class marking) and never touches any packet.
 * It only reads whether Nagle's algorithm is off on the live game connection, as vanilla sets it, and
 * shows that in the menu. Movement and knockback are left entirely to vanilla.
 */
public final class BetterHitReg {
    private static volatile String status = "Not connected";
    private static volatile int color = Theme.DIM;
    private static int ticks;

    private BetterHitReg() {}

    /** Implemented on Connection by ConnectionMixin. */
    public interface ChannelHolder {
        Channel vantage$channel();
    }

    public static String status() { return status; }

    public static int color() { return color; }

    /** Client tick: once a second, read the live game connection's setting. */
    public static void tick(Minecraft mc) {
        if (++ticks < 20) return;
        ticks = 0;
        try {
            check(mc);
        } catch (Throwable t) {
            set("Check failed: " + t.getClass().getSimpleName(), Theme.BAD);
            vantage.Vantage.LOG.debug("Optimizer check failed", t);
        }
    }

    private static void check(Minecraft mc) {
        ClientPacketListener listener = mc.getConnection();
        Connection connection = listener == null ? null : listener.getConnection();
        Channel channel = connection instanceof ChannelHolder h ? h.vantage$channel() : null;
        if (channel == null || !channel.isOpen()) {
            set("Not connected", Theme.DIM);
            return;
        }
        if (!(channel.config() instanceof SocketChannelConfig socket)) {
            set("Not needed in singleplayer", Theme.DIM);
            return;
        }
        // reading the option is a system call: do it on the connection's own network thread
        try {
            channel.eventLoop().execute(() -> {
                try {
                    if (!channel.isOpen()) return;
                    if (socket.isTcpNoDelay()) set("On: vanilla sends hits instantly", Theme.GOOD);
                    else set("Nagle is on for this connection (another mod or proxy)", Theme.WARN);
                } catch (Throwable t) {
                    set("Check failed: " + t.getClass().getSimpleName(), Theme.BAD);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException closing) {
            // the connection is shutting down; the next check sees it closed
        }
    }

    private static void set(String s, int c) {
        status = s;
        color = c;
    }
}
