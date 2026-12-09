package vantage.session;

import com.mojang.datafixers.util.Pair;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ClientboundStoreCookiePacket;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import vantage.config.Prefs;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Whole-session recording: everything the server sends you, from the moment you join until you leave,
 * streamed to disk (see {@link SessionWriter}). Chunks as they load, every block change, entities,
 * players, dimension changes, chat, sounds: whatever your game saw can be watched again in its own
 * replay world ({@link SessionPlayer}).
 *
 * The server never sends you your own movement, so it is added every tick as the same packets the
 * server would send another player about you (position, head turn, swings, armour and held items).
 *
 * Packets are saved exactly as the protocol encodes them. Only the game's own connection is recorded,
 * and nothing is ever sent anywhere.
 */
public final class SessionRecorder {
    /** Record types in the file. */
    public static final int T_CONFIG = 0, T_PLAY = 1;

    private static volatile Session current;

    private SessionRecorder() {}

    private static final class Session {
        final Connection conn;
        final SessionWriter writer;
        final long startNanos = System.nanoTime();
        volatile ProtocolInfo<?> info;
        volatile int type;
        // your own player, to add what the server doesn't send you
        LocalPlayer self;
        double lx = Double.NaN, ly, lz;
        float lyaw, lpitch, lhead;
        boolean lground;
        boolean prevSwinging;
        int prevSwingTime;
        final ItemStack[] gear = new ItemStack[SLOTS.length];
        ResourceKey<Level> dimension;
        boolean dead, named;

        Session(Connection conn, SessionWriter writer) {
            this.conn = conn;
            this.writer = writer;
        }

        int now() { return (int) ((System.nanoTime() - startNanos) / 1_000_000L); }
    }

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public static boolean recording() { return current != null; }

    /** How long the current session has been recording, in ms (0 when not recording). */
    public static long elapsedMs() {
        Session s = current;
        return s == null ? 0 : s.now();
    }

    /** Disk used by the session so far (finished parts). */
    public static long bytes() {
        Session s = current;
        return s == null ? 0 : s.writer.info.bytes;
    }

    // ------------------------------------------------------------------ from the connection (mixin)

    /** The connection switched protocol (any thread). Starts recording when the game connection enters configuration. */
    public static void onInboundProtocol(Connection conn, ProtocolInfo<?> info) {
        if (conn.getReceiving() != PacketFlow.CLIENTBOUND || SessionPlayer.isReplayConnection(conn)) return;
        ConnectionProtocol id = info.id();
        Session s = current;
        if (s != null && s.conn != conn) return;
        if (id == ConnectionProtocol.CONFIGURATION) {
            if (s == null) {
                if (Prefs.Replay.RECORD_MODE.i() != 1) return;
                s = start(conn);
                if (s == null) return;
            }
            s.info = info;
            s.type = T_CONFIG;
        } else if (id == ConnectionProtocol.PLAY && s != null) {
            s.info = info;
            s.type = T_PLAY;
        }
    }

    private static Session start(Connection conn) {
        try {
            Minecraft mc = Minecraft.getInstance();
            SessionInfo info = new SessionInfo();
            info.started = System.currentTimeMillis();
            info.mc = SharedConstants.getCurrentVersion().name();
            var server = mc.getCurrentServer();
            info.server = mc.hasSingleplayerServer() ? "Singleplayer" : server == null ? "Server" : server.name;
            info.player = mc.getUser().getName();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            info.dir = SessionFiles.dir().resolve(stamp + "_" + info.server.replaceAll("[^A-Za-z0-9_-]", "_"));
            Session s = new Session(conn, new SessionWriter(info));
            current = s;
            vantage.Vantage.LOG.info("Recording this session to {}", info.dir);
            return s;
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Could not start the session recording", e);
            return null;
        }
    }

    /** A packet arrived on a connection (netty thread). */
    public static void onPacket(Connection conn, Packet<?> packet) {
        Session s = current;
        if (s == null || s.conn != conn || s.info == null) return;
        if (packet instanceof BundlePacket<?> b) {
            for (Packet<?> p : b.subPackets()) write(s, p);
        } else {
            write(s, packet);
        }
    }

    /** The connection closed (any thread): finish the files. */
    public static void onDisconnect(Connection conn) {
        Session s = current;
        if (s == null || s.conn != conn) return;
        stop();
    }

    public static void stop() {
        Session s = current;
        current = null;
        if (s == null) return;
        s.writer.close();
        vantage.Vantage.LOG.info("Session recording saved ({} ms)", s.now());
    }

    /** Game closing: finish and wait a little for the last part to reach the disk. */
    public static void shutdown() {
        Session s = current;
        stop();
        if (s != null) s.writer.join(5000);
    }

    private static boolean skip(Packet<?> p) {
        return p instanceof ClientboundKeepAlivePacket || p instanceof ClientboundPingPacket
                || p instanceof ClientboundDisconnectPacket || p instanceof ClientboundTransferPacket
                || p instanceof ClientboundCookieRequestPacket || p instanceof ClientboundStoreCookiePacket
                || p instanceof ClientboundResourcePackPushPacket || p instanceof ClientboundResourcePackPopPacket;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void write(Session s, Packet<?> p) {
        if (skip(p)) return;
        ProtocolInfo info = s.info;
        int type = s.type;
        ByteBuf buf = Unpooled.buffer(256);
        try {
            info.codec().encode(buf, p);
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            s.writer.add(s.now(), type, data);
        } catch (Throwable t) {
            // a packet this protocol can't write back (another mod's custom one): leave it out
            vantage.Vantage.LOG.debug("Session recording skipped {}", p.getClass().getSimpleName(), t);
        } finally {
            buf.release();
        }
        if (type == T_PLAY) {
            if (p instanceof ClientboundLoginPacket l) {
                s.self = null;
                marker(SessionInfo.M_DIMENSION, "Joined " + dimName(l.commonPlayerSpawnInfo().dimension()));
                s.dimension = l.commonPlayerSpawnInfo().dimension();
            } else if (p instanceof ClientboundRespawnPacket r) {
                s.self = null;
                ResourceKey<Level> d = r.commonPlayerSpawnInfo().dimension();
                if (!d.equals(s.dimension)) marker(SessionInfo.M_DIMENSION, "Entered " + dimName(d));
                s.dimension = d;
            }
        }
    }

    private static String dimName(ResourceKey<Level> d) {
        String id = d.identifier().getPath();
        return switch (id) {
            case "overworld" -> "the Overworld";
            case "the_nether" -> "the Nether";
            case "the_end" -> "the End";
            default -> id.replace('_', ' ');
        };
    }

    /** A moment to jump to (a fight, a death...). */
    public static void marker(int kind, String text) {
        Session s = current;
        if (s == null) return;
        SessionInfo info = s.writer.info;
        synchronized (info) {
            info.markers.add(new SessionInfo.Marker(s.now(), kind, text));
        }
    }

    // ------------------------------------------------------------------ your own player (game thread)

    /** Every client tick: add your own movement, swings and gear, which the server doesn't send you. */
    public static void tick(Minecraft mc) {
        Session s = current;
        if (s == null || s.type != T_PLAY) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        try {
            if (!s.named) {
                s.named = true;
                var server = mc.getCurrentServer();
                if (!mc.hasSingleplayerServer() && server != null) {
                    SessionInfo info = s.writer.info;
                    synchronized (info) {
                        info.server = server.name;
                    }
                }
            }
            if (s.self != p) {
                s.self = p;
                spawnSelf(s, p);
                return;
            }
            Vec3 pos = p.position();
            float yaw = p.getYRot(), pitch = p.getXRot(), head = p.getYHeadRot();
            if (pos.x != s.lx || pos.y != s.ly || pos.z != s.lz || yaw != s.lyaw || pitch != s.lpitch || p.onGround() != s.lground) {
                emit(s, new ClientboundEntityPositionSyncPacket(p.getId(),
                        new PositionMoveRotation(pos, p.getDeltaMovement(), yaw, pitch), p.onGround()));
                s.lx = pos.x; s.ly = pos.y; s.lz = pos.z; s.lyaw = yaw; s.lpitch = pitch; s.lground = p.onGround();
            }
            if (head != s.lhead) {
                emit(s, new ClientboundRotateHeadPacket(p, (byte) Mth.floor(head * 256.0F / 360.0F)));
                s.lhead = head;
            }
            if (p.swinging && (!s.prevSwinging || p.swingTime < s.prevSwingTime)) {
                emit(s, new ClientboundAnimatePacket(p, p.swingingArm == InteractionHand.OFF_HAND ? 3 : 0));
            }
            s.prevSwinging = p.swinging;
            s.prevSwingTime = p.swingTime;
            gear(s, p, false);
            boolean dead = p.isDeadOrDying();
            if (dead && !s.dead) marker(SessionInfo.M_DEATH, "You died");
            s.dead = dead;
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("Session self recording failed", t);
        }
    }

    /** You (again) after joining or respawning: the packets that show your player to someone else. */
    private static void spawnSelf(Session s, LocalPlayer p) {
        emit(s, new ClientboundAddEntityPacket(p.getId(), p.getUUID(), p.getX(), p.getY(), p.getZ(), p.getXRot(), p.getYRot(),
                net.minecraft.world.entity.EntityTypes.PLAYER, 0, Vec3.ZERO, p.getYHeadRot()));
        var data = p.getEntityData().getNonDefaultValues();
        if (data != null && !data.isEmpty()) emit(s, new ClientboundSetEntityDataPacket(p.getId(), data));
        java.util.Arrays.fill(s.gear, null);
        gear(s, p, true);
        s.lx = Double.NaN;
        s.prevSwinging = p.swinging;
        s.prevSwingTime = p.swingTime;
    }

    private static void gear(Session s, LocalPlayer p, boolean all) {
        List<Pair<EquipmentSlot, ItemStack>> changed = new ArrayList<>();
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack now = p.getItemBySlot(SLOTS[i]);
            ItemStack was = s.gear[i];
            if (all || was == null || !ItemStack.matches(was, now)) {
                ItemStack copy = now.copy();
                s.gear[i] = copy;
                changed.add(Pair.of(SLOTS[i], copy));
            }
        }
        if (!changed.isEmpty()) emit(s, new ClientboundSetEquipmentPacket(p.getId(), changed));
    }

    private static void emit(Session s, Packet<?> p) {
        if (s.type == T_PLAY) write(s, p);
    }

    /** The folder of the session being recorded, or null. */
    public static Path recordingDir() {
        Session s = current;
        return s == null ? null : s.writer.info.dir;
    }
}
