package vantage.combat;

import vantage.config.Prefs;
import vantage.ui.Theme;

import io.netty.channel.Channel;
import io.netty.channel.socket.SocketChannelConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;

/**
 * "Connection check" (called BetterHitReg before 1.3): keeps Nagle's algorithm off (TCP_NODELAY on) on the socket to the server you play on,
 * so small packets such as attacks leave the moment the game sends them.
 *
 * Vanilla already asks for TCP_NODELAY when it opens a connection, but only best effort (a failure is
 * ignored), and a proxy mod or another network mod can change the socket afterwards. Vantage sets it when
 * the connection opens and then checks the live game connection once a second, turning it back on if
 * anything turned it off. The status shown in the menu is read from that live socket, not remembered.
 */
public final class BetterHitReg {
    private static volatile String status = "Not connected";
    private static volatile int color = Theme.DIM;
    private static int ticks;
    private static int lastPref = -1;

    private BetterHitReg() {}

    /** Implemented on Connection by ConnectionMixin. */
    public interface ChannelHolder {
        Channel vantage$channel();
    }

    public static String status() { return status; }

    public static int color() { return color; }

    /** A connection just opened (game connection, server-list ping, or a LAN guest on your world). */
    public static void onChannelActive(Channel channel) {
        if (!Prefs.HitReg.TCP_NODELAY.on()) return;
        try {
            if (channel.config() instanceof SocketChannelConfig socket) {
                if (!socket.isTcpNoDelay()) socket.setTcpNoDelay(true);
                lowDelay(socket);
            }
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Could not set TCP_NODELAY", e);
        }
    }

    /** Client tick: once a second (and right after the setting changes), check the live game connection. */
    public static void tick(Minecraft mc) {
        int pref = Prefs.HitReg.TCP_NODELAY.on() ? 1 : 0;
        if (++ticks < 20 && pref == lastPref) return;
        ticks = 0;
        lastPref = pref;
        try {
            check(mc, pref == 1);
        } catch (Throwable t) {
            set("Check failed: " + t.getClass().getSimpleName(), Theme.BAD);
            vantage.Vantage.LOG.debug("Connection check failed", t);
        }
    }

    private static void check(Minecraft mc, boolean wanted) {
        ClientPacketListener listener = mc.getConnection();
        Connection connection = listener == null ? null : listener.getConnection();
        Channel channel = connection instanceof ChannelHolder h ? h.vantage$channel() : null;
        if (channel == null || !channel.isOpen()) {
            set(wanted ? "Not connected" : "Off", Theme.DIM);
            return;
        }
        if (!(channel.config() instanceof SocketChannelConfig socket)) {
            set("Not needed in singleplayer", Theme.DIM);
            return;
        }
        // Reading and setting the option are system calls on the socket: do them on the connection's own
        // network thread, so the game thread never waits on them. The status is volatile for this reason.
        if (!channel.eventLoop().inEventLoop()) {
            try {
                channel.eventLoop().execute(() -> {
                    try {
                        if (channel.isOpen()) checkSocket(socket, wanted);
                    } catch (Throwable t) {
                        set("Check failed: " + t.getClass().getSimpleName(), Theme.BAD);
                        vantage.Vantage.LOG.debug("Connection check failed", t);
                    }
                });
                return;
            } catch (java.util.concurrent.RejectedExecutionException closing) {
                return;   // the connection is shutting down; the next check sees it closed
            }
        }
        checkSocket(socket, wanted);
    }

    /** IP "low delay" type of service, the value ssh and game clients use (IPTOS_LOWDELAY). */
    private static final int LOW_DELAY = 0x10;

    /**
     * Marks the connection's packets as low-delay traffic (new in 1.3.3). Routers and network adapters that
     * honour it (many home routers with QoS, some Wi-Fi) let them skip ahead of downloads and streams on the
     * same line; ones that don't just ignore it. Only the label on your own outgoing packets changes: their
     * content and timing are the same, and the server never sees a difference.
     */
    private static void lowDelay(SocketChannelConfig socket) {
        try {
            if (socket.getTrafficClass() != LOW_DELAY) socket.setTrafficClass(LOW_DELAY);
        } catch (Throwable ignored) {
            // some systems don't allow it (Windows without a QoS policy): nothing lost
        }
    }

    private static void checkSocket(SocketChannelConfig socket, boolean wanted) {
        if (wanted) lowDelay(socket);
        boolean noDelay = socket.isTcpNoDelay();
        boolean fixed = false;
        if (wanted && !noDelay) {
            socket.setTcpNoDelay(true);
            noDelay = socket.isTcpNoDelay();
            fixed = noDelay;
            if (fixed) vantage.Vantage.LOG.info("Connection check: TCP_NODELAY was off on the game connection; turned it back on");
        }

        if (!noDelay) {
            set(wanted ? "Could not turn Nagle off on this connection" : "Off: Nagle is on for this connection",
                    wanted ? Theme.BAD : Theme.WARN);
        } else if (!wanted) {
            set("Off (the game still keeps Nagle off)", Theme.DIM);
        } else {
            set(fixed ? "On (Vantage turned it back on)" : "On: hits are sent instantly", Theme.GOOD);
        }
    }

    private static void set(String s, int c) {
        status = s;
        color = c;
    }
}
