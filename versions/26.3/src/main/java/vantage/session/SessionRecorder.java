package vantage.session;

import com.mojang.datafixers.util.Pair;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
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
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Session recording, started and stopped by you (the Record button or its key): everything the server
 * sends from the moment you press Record until you press Stop or leave, streamed to disk
 * (see {@link SessionWriter}). Chunks as they load, every block change, entities, players, dimension
 * changes, chat, sounds: whatever your game saw can be watched again in its own replay world
 * ({@link SessionPlayer}), listed in Fight Logs.
 *
 * Because recording can start in the middle of a game, the start of every recording is a snapshot of
 * what your game has right then: the joining handshake (registries, tags) and login it keeps from when
 * you joined, then the loaded chunks, players, entities, time, weather and border, so playback can
 * build the same world before carrying on with what arrives next.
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
    /** What a recording started now would need from before it: kept for the game connection. */
    private static volatile Joined joined;

    private SessionRecorder() {}

    /** The join handshake and the latest world-wide state of the current connection (encoded). */
    private static final class Joined {
        final Connection conn;
        final List<byte[]> config = new ArrayList<>();
        volatile ProtocolInfo<?> info;
        volatile int type = T_CONFIG;
        volatile byte[] login, respawn, time, radius, simulation;

        Joined(Connection conn) { this.conn = conn; }
    }

    private record Held(int t, int type, byte[] data) {}

    private static final class Session {
        final Connection conn;
        final SessionWriter writer;
        final long startNanos = System.nanoTime();
        volatile ProtocolInfo<?> info;
        volatile int type;
        /** While the snapshot is being written, live packets wait here so they land after it. */
        List<Held> held = new ArrayList<>();
        // your own player, to add what the server doesn't send you
        LocalPlayer self;
        double lx = Double.NaN, ly, lz;
        float lyaw, lpitch, lhead;
        boolean lground;
        boolean prevSwinging;
        int prevSwingTime;
        final ItemStack[] gear = new ItemStack[SLOTS.length];
        // your HUD, so watching through your eyes shows your hotbar, hearts, hunger and XP (1.3.5-beta.14 on)
        final ItemStack[] hotbar = new ItemStack[9];
        int lslot = -1, lfood = -1, lxpLevel = -1;
        float lhealth = -1, lsat = -1, lxp = -1;
        ResourceKey<Level> dimension;
        boolean dead, named;

        Session(Connection conn, SessionWriter writer) {
            this.conn = conn;
            this.writer = writer;
        }

        int now() { return (int) ((System.nanoTime() - startNanos) / 1_000_000L); }

        void add(int type, byte[] data) {
            int t = now();
            synchronized (this) {
                if (held != null) {
                    held.add(new Held(t, type, data));
                    return;
                }
            }
            writer.add(t, type, data);
        }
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

    /** The connection switched protocol (any thread). */
    public static void onInboundProtocol(Connection conn, ProtocolInfo<?> info) {
        if (conn.getReceiving() != PacketFlow.CLIENTBOUND || SessionPlayer.isReplayConnection(conn)) return;
        ConnectionProtocol id = info.id();
        if (id == ConnectionProtocol.CONFIGURATION) {
            Joined j = joined;
            if (j == null || j.conn != conn || j.type == T_PLAY) {
                // a new join (or the server sending you through configuration again): start over
                j = new Joined(conn);
                joined = j;
            }
            j.info = info;
            j.type = T_CONFIG;
        } else if (id == ConnectionProtocol.PLAY) {
            Joined j = joined;
            if (j != null && j.conn == conn) {
                j.info = info;
                j.type = T_PLAY;
            }
        }
        Session s = current;
        if (s != null && s.conn == conn) {
            if (id == ConnectionProtocol.CONFIGURATION) {
                s.info = info;
                s.type = T_CONFIG;
            } else if (id == ConnectionProtocol.PLAY) {
                s.info = info;
                s.type = T_PLAY;
            }
        }
    }

    /** A packet arrived on a connection (netty thread). */
    public static void onPacket(Connection conn, Packet<?> packet) {
        Joined j = joined;
        Session s = current;
        boolean keep = j != null && j.conn == conn && j.info != null;
        boolean rec = s != null && s.conn == conn && s.info != null;
        if (!keep && !rec) return;
        if (packet instanceof BundlePacket<?> b) {
            for (Packet<?> p : b.subPackets()) arrived(keep ? j : null, rec ? s : null, p);
        } else {
            arrived(keep ? j : null, rec ? s : null, packet);
        }
    }

    private static void arrived(Joined j, Session s, Packet<?> p) {
        if (skip(p)) return;
        if (j != null) {
            if (j.type == T_CONFIG) {
                byte[] data = encode(j.info, p);
                if (data != null) synchronized (j.config) { j.config.add(data); }
            } else if (p instanceof ClientboundLoginPacket) {
                j.login = encode(j.info, p);
                j.respawn = null;
            } else if (p instanceof ClientboundRespawnPacket) {
                j.respawn = encode(j.info, p);
            } else if (p instanceof ClientboundSetTimePacket) {
                j.time = encode(j.info, p);
            } else if (p instanceof ClientboundSetChunkCacheRadiusPacket) {
                j.radius = encode(j.info, p);
            } else if (p instanceof ClientboundSetSimulationDistancePacket) {
                j.simulation = encode(j.info, p);
            }
        }
        if (s != null) write(s, p);
    }

    /** The connection closed (any thread): finish the files. */
    public static void onDisconnect(Connection conn) {
        Joined j = joined;
        if (j != null && j.conn == conn) joined = null;
        Session s = current;
        if (s == null || s.conn != conn) return;
        stop();
    }

    // ------------------------------------------------------------------ start / stop (game thread)

    /** Record if not recording, stop if recording. Returns what to tell the player. */
    public static String toggle() {
        if (recording()) {
            stop();
            return "Recording saved. Watch it in Fight Logs → Recordings.";
        }
        return start();
    }

    /** Starts recording now. Returns what to tell the player (why it couldn't start, or that it did). */
    public static String start() {
        Minecraft mc = Minecraft.getInstance();
        if (current != null) return "Already recording.";
        if (SessionPlayer.active() != null) return "You can't record while watching a replay.";
        ClientPacketListener game = mc.getConnection();
        if (mc.level == null || mc.player == null || game == null) return "Join a world or server to record.";
        Joined j = joined;
        if (j == null || j.conn != game.getConnection() || j.login == null || j.type != T_PLAY) {
            return "Recording isn't available here: rejoin this world or server, then press Record.";
        }
        Session s;
        try {
            SessionInfo info = new SessionInfo();
            info.started = System.currentTimeMillis();
            info.mc = SharedConstants.getCurrentVersion().name();
            var server = mc.getCurrentServer();
            info.server = mc.hasSingleplayerServer() ? "Singleplayer" : server == null ? "Server" : server.name;
            info.player = mc.getUser().getName();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            info.dir = SessionFiles.dir().resolve(stamp + "_" + info.server.replaceAll("[^A-Za-z0-9_-]", "_"));
            s = new Session(j.conn, new SessionWriter(info));
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Could not start the session recording", e);
            return "Couldn't start recording: " + e.getMessage();
        }
        s.named = true;
        s.info = j.info;
        s.type = T_PLAY;
        // from here, live packets are kept (held until the snapshot is written)
        current = s;
        try {
            snapshot(s, j, mc, game);
        } catch (Throwable t) {
            vantage.Vantage.LOG.warn("Session recording snapshot failed", t);
        }
        synchronized (s) {
            for (Held h : s.held) s.writer.add(h.t, h.type, h.data);
            s.held = null;
        }
        vantage.Vantage.LOG.info("Recording to {}", s.writer.info.dir);
        return "Recording started.";
    }

    public static void stop() {
        Session s = current;
        current = null;
        if (s == null) return;
        synchronized (s) {
            if (s.held != null) {
                for (Held h : s.held) s.writer.add(h.t, h.type, h.data);
                s.held = null;
            }
        }
        s.writer.close();
        vantage.Vantage.LOG.info("Session recording saved ({} ms)", s.now());
    }

    /** Game closing: finish and wait a little for the last part to reach the disk. */
    public static void shutdown() {
        Session s = current;
        stop();
        if (s != null) s.writer.join(5000);
    }

    /**
     * The start of a recording: the join handshake and login kept from when you joined, then what your game
     * has loaded right now, written as the packets that would have built it.
     */
    private static void snapshot(Session s, Joined j, Minecraft mc, ClientPacketListener game) {
        SessionWriter w = s.writer;
        List<byte[]> config;
        synchronized (j.config) { config = new ArrayList<>(j.config); }
        for (byte[] d : config) w.add(0, T_CONFIG, d);
        w.add(0, T_PLAY, j.login);
        if (j.respawn != null) w.add(0, T_PLAY, j.respawn);
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        s.dimension = level.dimension();
        marker(SessionInfo.M_DIMENSION, "In " + dimName(s.dimension));
        if (j.radius != null) w.add(0, T_PLAY, j.radius);
        if (j.simulation != null) w.add(0, T_PLAY, j.simulation);
        if (j.time != null) w.add(0, T_PLAY, j.time);
        int cx = p.chunkPosition().x(), cz = p.chunkPosition().z();
        snap(s, new ClientboundSetChunkCacheCenterPacket(cx, cz));
        snap(s, new ClientboundInitializeBorderPacket(level.getWorldBorder()));
        try { snap(s, new ClientboundSetDefaultSpawnPositionPacket(level.getRespawnData())); } catch (Throwable ignored) {}
        if (level.isRaining()) {
            snap(s, new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0));
            snap(s, new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, level.getRainLevel(1)));
            snap(s, new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, level.getThunderLevel(1)));
        }
        // the tab list first: other players only appear once the game knows who they are
        List<ClientboundPlayerInfoUpdatePacket.Entry> entries = new ArrayList<>();
        var listed = game.getListedOnlinePlayers();
        for (PlayerInfo info : game.getOnlinePlayers()) {
            entries.add(new ClientboundPlayerInfoUpdatePacket.Entry(info.getProfile().id(), info.getProfile(), listed.contains(info),
                    info.getLatency(), info.getGameMode(), info.getTabListDisplayName(), info.showHat(), info.getTabListOrder(), null));
        }
        if (!entries.isEmpty()) {
            ClientboundPlayerInfoUpdatePacket tab = new ClientboundPlayerInfoUpdatePacket(
                    EnumSet.noneOf(ClientboundPlayerInfoUpdatePacket.Action.class), List.of());
            ((vantage.mixin.SessionPlayerInfoAccessor) tab).vantage$setActions(EnumSet.of(
                    ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER,
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT));
            ((vantage.mixin.SessionPlayerInfoAccessor) tab).vantage$setEntries(entries);
            snap(s, tab);
        }
        // where the camera starts (the replay lets this one through, then follows the recording)
        snap(s, ClientboundPlayerPositionPacket.of(p.getId(), PositionMoveRotation.of(p), Set.of()));
        snap(s, new ClientboundGameEventPacket(ClientboundGameEventPacket.LEVEL_CHUNKS_LOAD_START, 0));
        // every loaded chunk, nearest first so playback can show you something quickly
        int r = Math.max(mc.options.getEffectiveRenderDistance(), 2) + 3;
        List<LevelChunk> chunks = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                LevelChunk c = level.getChunkSource().getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false);
                if (c != null && !c.isEmpty()) chunks.add(c);
            }
        }
        chunks.sort(java.util.Comparator.comparingInt(c -> Math.max(Math.abs(c.getPos().x() - cx), Math.abs(c.getPos().z() - cz))));
        for (LevelChunk c : chunks) {
            try {
                snap(s, new ClientboundLevelChunkWithLightPacket(c, level.getLightEngine(), null, null));
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("Session snapshot skipped a chunk", t);
            }
        }
        // entities (you're added by tick())
        List<Entity> riders = new ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            if (e == p || e.isRemoved()) continue;
            try {
                snap(s, addPacket(e));
                var data = e.getEntityData().getNonDefaultValues();
                if (data != null && !data.isEmpty()) snap(s, new ClientboundSetEntityDataPacket(e.getId(), data));
                if (e instanceof LivingEntity le) {
                    List<Pair<EquipmentSlot, ItemStack>> eq = new ArrayList<>();
                    for (EquipmentSlot slot : SLOTS) {
                        ItemStack st = le.getItemBySlot(slot);
                        if (!st.isEmpty()) eq.add(Pair.of(slot, st.copy()));
                    }
                    if (!eq.isEmpty()) snap(s, new ClientboundSetEquipmentPacket(e.getId(), eq));
                }
                if (!e.getPassengers().isEmpty()) riders.add(e);
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("Session snapshot skipped {}", e, t);
            }
        }
        for (Entity e : riders) {
            if (e.getPassengers().contains(p)) continue;
            try { snap(s, new ClientboundSetPassengersPacket(e)); } catch (Throwable ignored) {}
        }
        s.self = null;
    }

    private static Packet<?> addPacket(Entity e) {
        if (e instanceof net.minecraft.world.entity.decoration.ItemFrame f) {
            return new ClientboundAddEntityPacket(e, f.getDirection().get3DDataValue(), f.getPos());
        }
        if (e instanceof net.minecraft.world.entity.decoration.painting.Painting f) {
            return new ClientboundAddEntityPacket(e, f.getDirection().get3DDataValue(), f.getPos());
        }
        if (e instanceof net.minecraft.world.entity.decoration.LeashFenceKnotEntity f) {
            return new ClientboundAddEntityPacket(e, 0, f.getPos());
        }
        int data = 0;
        if (e instanceof net.minecraft.world.entity.item.FallingBlockEntity f) {
            data = net.minecraft.world.level.block.Block.getId(f.getBlockState());
        } else if (e instanceof net.minecraft.world.entity.projectile.Projectile pr && pr.getOwner() != null) {
            data = pr.getOwner().getId();
        }
        return new ClientboundAddEntityPacket(e.getId(), e.getUUID(), e.getX(), e.getY(), e.getZ(), e.getXRot(), e.getYRot(),
                e.getType(), data, e.getDeltaMovement(), e.getYHeadRot());
    }

    private static void snap(Session s, Packet<?> p) {
        byte[] data = encode(s.info, p);
        if (data != null) s.writer.add(s.now(), T_PLAY, data);
    }

    private static boolean skip(Packet<?> p) {
        return p instanceof ClientboundKeepAlivePacket || p instanceof ClientboundPingPacket
                || p instanceof ClientboundDisconnectPacket || p instanceof ClientboundTransferPacket
                || p instanceof ClientboundCookieRequestPacket || p instanceof ClientboundStoreCookiePacket
                || p instanceof ClientboundResourcePackPushPacket || p instanceof ClientboundResourcePackPopPacket;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static byte[] encode(ProtocolInfo info, Packet<?> p) {
        ByteBuf buf = Unpooled.buffer(256);
        try {
            info.codec().encode(buf, p);
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return data;
        } catch (Throwable t) {
            // a packet this protocol can't write back (another mod's custom one): leave it out
            vantage.Vantage.LOG.debug("Session recording skipped {}", p.getClass().getSimpleName(), t);
            return null;
        } finally {
            buf.release();
        }
    }

    private static void write(Session s, Packet<?> p) {
        if (skip(p)) return;
        int type = s.type;
        byte[] data = encode(s.info, p);
        if (data != null) s.add(type, data);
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
                        net.minecraft.world.entity.PositionPath.of(pos), yaw, pitch, p.onGround()));
                s.lx = pos.x; s.ly = pos.y; s.lz = pos.z; s.lyaw = yaw; s.lpitch = pitch; s.lground = p.onGround();
            }
            if (head != s.lhead) {
                emit(s, new ClientboundRotateHeadPacket(p, (byte) Mth.floor(head * 256.0F / 360.0F)));
                s.lhead = head;
            }
            if (vantage.compat.Mc.swinging(p) && (!s.prevSwinging || vantage.compat.Mc.swingTime(p) < s.prevSwingTime)) {
                emit(s, new ClientboundAnimatePacket(p, (p.getCurrentSwing() != null && p.getCurrentSwing().hand() == InteractionHand.OFF_HAND) ? 3 : 0));
            }
            s.prevSwinging = vantage.compat.Mc.swinging(p);
            s.prevSwingTime = vantage.compat.Mc.swingTime(p);
            hud(s, p, false);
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
        hud(s, p, true);
        gear(s, p, true);
        s.lx = Double.NaN;
        s.prevSwinging = vantage.compat.Mc.swinging(p);
        s.prevSwingTime = vantage.compat.Mc.swingTime(p);
    }

    /**
     * Your hotbar, held slot, health, hunger and XP, each time they change. The server sends some of these
     * (and a replay plays them on the copy of you), but never which slot you hold or moves you make in your
     * own inventory, so they are all added here from what your game shows.
     */
    private static void hud(Session s, LocalPlayer p, boolean all) {
        var inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack now = inv.getItem(i);
            if (all || s.hotbar[i] == null || !ItemStack.matches(s.hotbar[i], now)) {
                s.hotbar[i] = now.copy();
                emit(s, new net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket(i, now.copy()));
            }
        }
        if (all || inv.getSelectedSlot() != s.lslot) {
            s.lslot = inv.getSelectedSlot();
            emit(s, new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(s.lslot));
        }
        var food = p.getFoodData();
        if (all || p.getHealth() != s.lhealth || food.getFoodLevel() != s.lfood || food.getSaturationLevel() != s.lsat) {
            s.lhealth = p.getHealth();
            s.lfood = food.getFoodLevel();
            s.lsat = food.getSaturationLevel();
            emit(s, new net.minecraft.network.protocol.game.ClientboundSetHealthPacket(s.lhealth, s.lfood, s.lsat));
        }
        if (all || p.experienceProgress != s.lxp || p.experienceLevel != s.lxpLevel) {
            s.lxp = p.experienceProgress;
            s.lxpLevel = p.experienceLevel;
            emit(s, new net.minecraft.network.protocol.game.ClientboundSetExperiencePacket(s.lxp, p.totalExperience, s.lxpLevel));
        }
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
