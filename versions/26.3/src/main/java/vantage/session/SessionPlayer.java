package vantage.session;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientRegistryLayer;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.ServerLinks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import vantage.compat.Mc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Plays a session recording back in its own replay world. The recording is fed into a connection that
 * goes nowhere (nothing is ever sent to a server), so the game loads the recorded world, chunks,
 * players, mobs and dimensions exactly as it saw them. You watch as an invisible flying spectator, or
 * through any player's eyes.
 *
 * Speed changes the game's own tick rate, so slow motion stays smooth; going back in time replays from
 * the start up to that moment as fast as the game can, since a world can't be run backwards.
 */
public final class SessionPlayer {
    /** Our invisible camera player; never clashes with a recorded entity id. */
    private static final int CAMERA_ID = Integer.MAX_VALUE - 7310;
    public static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1f, 2f, 4f, 8f};
    private static final long BUDGET_NS = 40_000_000L;

    private static SessionPlayer active;
    private static SessionInfo pendingInfo;
    private static long pendingAt = -1;

    public final SessionInfo info;
    private final SessionReader reader;
    private final Connection conn;
    private final EmbeddedChannel channel;
    private PacketListener codecFor;
    private ProtocolInfo<?> playCodec;

    private boolean loggedIn, seenLevel;
    private boolean placeCamera = true;
    /** Recording time of the playhead, in ms. */
    private long clock;
    private long target = -1;
    public boolean paused;
    public int speedIdx = 3;
    private boolean ended;
    public String status;
    private long statusAt;

    private SessionPlayer(SessionInfo info, long startAt) {
        this.info = info;
        this.reader = new SessionReader(info);
        this.conn = new Connection(PacketFlow.CLIENTBOUND);
        this.channel = new EmbeddedChannel(conn);
        this.target = startAt > 0 ? startAt : -1;
    }

    // ------------------------------------------------------------------ public API

    public static SessionPlayer active() { return active; }

    public static boolean isReplayConnection(Connection c) {
        SessionPlayer p = active;
        return p != null && p.conn == c;
    }

    /** The camera while watching a session: always a spectator (read by the game-mode mixin). */
    public static boolean cameraIsSpectator() {
        SessionPlayer p = active;
        return p != null && p.inReplayWorld();
    }

    /**
     * Whether the world on screen is this replay's. A replay that never finished closing must not reach into a
     * real world you joined afterwards (you'd move like a spectator there, and other players would freeze).
     */
    private boolean inReplayWorld() {
        var game = Minecraft.getInstance().getConnection();
        return game != null && game.getConnection() == conn;
    }

    /** Paused (or at the end): recorded players hold still too (read by the remote player mixin). */
    public static boolean frozen() {
        SessionPlayer p = active;
        return p != null && p.paused && p.target < 0 && p.loggedIn && p.inReplayWorld();
    }

    /** Opens a recording. Returns why it can't, or null. Leaves the current world first if you're in one. */
    public static String open(SessionInfo info, long startAt) {
        if (info == null) return "Recording not found.";
        String now = SharedConstants.getCurrentVersion().name();
        if (info.mc != null && !info.mc.isEmpty() && !info.mc.equals(now)) {
            return "This session was recorded on Minecraft " + info.mc + " and needs that version to play.";
        }
        if (SessionRecorder.recording()) SessionRecorder.stop();
        Minecraft mc = Minecraft.getInstance();
        SessionCamera.reset(info);
        pendingInfo = info;
        pendingAt = startAt;
        if (active != null) {
            active.leave();
        } else if (mc.level != null) {
            mc.disconnectFromWorld(Component.literal("Opening a session replay"));
        }
        return null;
    }

    public long clock() { return clock; }

    public long duration() { return Math.max(info.durationMs, clock); }

    public boolean skipping() { return target >= 0 || !loggedIn; }

    public long target() { return target; }

    public float speed() { return SPEEDS[speedIdx]; }

    public void say(String s) {
        status = s;
        statusAt = System.currentTimeMillis();
    }

    public String status() { return status != null && System.currentTimeMillis() - statusAt < 4000 ? status : null; }

    /** Jumps to a moment: forward plays ahead fast, back restarts the replay and plays up to there. */
    public void seek(long t) {
        t = Math.max(0, Math.min(duration(), t));
        if (t >= clock) {
            target = t;
            ended = false;
            return;
        }
        pendingInfo = info;
        pendingAt = t;
        leave();
    }

    public void togglePause() {
        if (ended && paused) { seek(0); paused = false; return; }
        paused = !paused;
    }

    public void exit() {
        pendingInfo = null;
        leave();
    }

    private void leave() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.disconnectFromWorld(Component.literal("Replay closed"));
        else finish();
    }

    // ------------------------------------------------------------------ ticking

    /** Start of every client tick. */
    public static void tick(Minecraft mc) {
        SessionPlayer p = active;
        if (p != null) {
            var game = mc.getConnection();
            boolean otherWorld = game != null && game.getConnection() != p.conn;   // a real server or world took over
            if (p.seenLevel && mc.level == null || !p.conn.isConnected() || otherWorld && p.seenLevel) {
                p.finish();
            } else {
                p.step(mc);
                // the replay's controls, back whenever nothing else is open (after loading, the moments list...)
                if (active == p && p.loggedIn && mc.level != null && mc.player != null && Mc.screen() == null) {
                    Mc.setScreen(new SessionReplayScreen(p));
                }
            }
        }
        if (active == null && pendingInfo != null && mc.level == null) {
            SessionInfo i = pendingInfo;
            long at = pendingAt;
            pendingInfo = null;
            pendingAt = -1;
            begin(mc, i, at);
        }
    }

    private static void begin(Minecraft mc, SessionInfo info, long at) {
        SessionInfo fresh = info.dir == null ? null : SessionFiles.readInfo(info.dir); // the list may be older than the files
        if (fresh != null) info = fresh;
        SessionPlayer p = new SessionPlayer(info, at);
        active = p;
        SessionCamera.restart();
        try {
            CommonListenerCookie cookie = new CommonListenerCookie(new LevelLoadTracker(),
                    new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Replay"),
                    mc.getTelemetryManager().createWorldSessionManager(false, null, null, null),
                    ClientRegistryLayer.createRegistryAccess().compositeAccess(), FeatureFlags.DEFAULT_FLAGS, null, null,
                    new net.minecraft.client.gui.screens.TitleScreen(), Map.of(), null, Map.of(), ServerLinks.EMPTY, Map.of(), false);
            ClientConfigurationPacketListenerImpl listener = new ClientConfigurationPacketListenerImpl(mc, p.conn, cookie);
            p.conn.setupInboundProtocol(ConfigurationProtocols.CLIENTBOUND, listener);
            p.conn.setupOutboundProtocol(ConfigurationProtocols.SERVERBOUND);
            ((vantage.mixin.SessionMinecraftAccessor) mc).vantage$setPendingConnection(p.conn);
            Mc.setScreen(new GenericMessageScreen(Component.literal("Loading replay...")));
        } catch (Throwable t) {
            vantage.Vantage.LOG.warn("Could not open the session replay", t);
            p.finish();
            Mc.chat(Component.literal("§c[Vantage] Could not open the replay: " + t));
        }
    }

    private void finish() {
        if (active == this) active = null;
        reader.close();
        try {
            channel.close();
            channel.releaseOutbound();
        } catch (Throwable ignored) {
        }
    }

    private void step(Minecraft mc) {
        channel.runPendingTasks();
        channel.releaseOutbound();
        if (mc.level != null) seenLevel = true;
        long start = System.nanoTime();

        if (!loggedIn) {
            // configuration and login: as fast as possible
            while (!loggedIn && System.nanoTime() - start < BUDGET_NS) {
                SessionReader.Rec r = reader.next();
                if (r == null) { ended = true; break; }
                apply(r);
                clock = r.t();
            }
            return;
        }

        if (target >= 0) {
            while (System.nanoTime() - start < BUDGET_NS) {
                SessionReader.Rec r = reader.peek();
                if (r == null || r.t() > target) {
                    clock = r == null ? clock : target;
                    target = -1;
                    if (r == null) ended = true;
                    break;
                }
                reader.next();
                apply(r);
                clock = r.t();
            }
        } else if (!paused && !ended) {
            clock += 50;
            while (true) {
                SessionReader.Rec r = reader.peek();
                if (r == null) { ended = true; paused = true; break; }
                if (r.t() > clock) break;
                reader.next();
                apply(r);
                if (System.nanoTime() - start > BUDGET_NS * 2) break;
            }
        }

        if (mc.level != null) {
            var tr = mc.level.tickRateManager();
            float rate = target >= 0 ? 20f : 20f * speed();
            if (tr.tickrate() != rate) tr.setTickRate(rate);
            boolean freeze = paused && target < 0;
            if (tr.isFrozen() != freeze) tr.setFrozen(freeze);
        }
        Entity cam = mc.getCameraEntity();
        if (cam != null && cam != mc.player && cam.isRemoved()) mc.setCameraEntity(mc.player);
        if (mc.level != null) self.applyTo(mc.level.getEntity(self.id));
    }

    /** The recorded player's HUD (health, hunger, XP, hotbar, held slot), put on their copy in the replay world. */
    private final SelfHud self = new SelfHud();

    private static final class SelfHud {
        int id = Integer.MIN_VALUE;
        float health = -1, saturation;
        int food = -1, xpLevel, xpTotal, slot = -1;
        float xp = -1;
        final ItemStack[] hotbar = new ItemStack[9];

        void take(Packet<?> p) {
            if (p instanceof ClientboundSetHealthPacket h) {
                health = h.getHealth();
                food = h.getFood();
                saturation = h.getSaturation();
            } else if (p instanceof ClientboundSetExperiencePacket e) {
                xp = e.getExperienceProgress();
                xpLevel = e.getExperienceLevel();
                xpTotal = e.getTotalExperience();
            } else if (p instanceof ClientboundSetPlayerInventoryPacket i) {
                if (i.slot() >= 0 && i.slot() < 9) hotbar[i.slot()] = i.contents().copy();
            } else if (p instanceof ClientboundSetHeldSlotPacket s) {
                if (s.slot() >= 0 && s.slot() < 9) slot = s.slot();
            }
        }

        void applyTo(Entity e) {
            if (!(e instanceof Player p) || e == Minecraft.getInstance().player) return;
            var inv = p.getInventory();
            if (slot >= 0 && inv.getSelectedSlot() != slot) inv.setSelectedSlot(slot);
            for (int i = 0; i < 9; i++) {
                if (hotbar[i] != null && !ItemStack.matches(hotbar[i], inv.getItem(i))) inv.setItem(i, hotbar[i].copy());
            }
            if (health >= 0) {
                if (health < p.getHealth()) p.setInvulnerableTime(10); // the hearts flash, as they did
                if (health != p.getHealth()) p.setHealth(health);
                p.getFoodData().setFoodLevel(food);
                p.getFoodData().setSaturation(saturation);
            }
            if (xp >= 0) {
                p.experienceProgress = xp;
                p.experienceLevel = xpLevel;
                p.totalExperience = xpTotal;
            }
        }
    }

    // ------------------------------------------------------------------ packets

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void apply(SessionReader.Rec r) {
        PacketListener listener = conn.getPacketListener();
        if (listener == null) return;
        ProtocolInfo codec;
        if (r.type() == SessionRecorder.T_CONFIG) {
            if (!(listener instanceof ClientConfigurationPacketListenerImpl)) return;
            codec = ConfigurationProtocols.CLIENTBOUND;
        } else {
            if (!(listener instanceof ClientPacketListener game)) return;
            if (codecFor != listener) {
                playCodec = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(game.registryAccess()));
                codecFor = listener;
            }
            codec = playCodec;
        }
        Packet packet;
        try {
            packet = (Packet) codec.codec().decode(Unpooled.wrappedBuffer(r.data()));
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("Replay skipped a packet it could not read", t);
            return;
        }
        packet = filter(packet);
        if (packet == null) return;
        try {
            packet.handle(listener);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("Replay packet {} failed", packet.getClass().getSimpleName(), t);
        }
        if (packet instanceof ClientboundLoginPacket) loggedIn = true;
    }

    /** What the replay does with each recorded packet: most play as they are, a few change, some are left out. */
    private Packet<?> filter(Packet<?> p) {
        if (p instanceof ClientboundSetHealthPacket || p instanceof ClientboundSetExperiencePacket
                || p instanceof ClientboundSetPlayerInventoryPacket || p instanceof ClientboundSetHeldSlotPacket) {
            self.take(p); // the recorded player's HUD, not the camera's
            return null;
        }
        if (p instanceof ClientboundLoginPacket l) {
            self.id = l.playerId();
            placeCamera = true;
            return new ClientboundLoginPacket(CAMERA_ID, l.hardcore(), l.levels(), l.maxPlayers(), l.chunkRadius(),
                    l.simulationDistance(), l.reducedDebugInfo(), false, l.doLimitedCrafting(),
                    spectator(l.commonPlayerSpawnInfo()), l.onlineMode(), false);
        }
        if (p instanceof ClientboundRespawnPacket r) {
            placeCamera = true;
            return new ClientboundRespawnPacket(spectator(r.commonPlayerSpawnInfo()), r.dataToKeep());
        }
        if (p instanceof ClientboundPlayerPositionPacket) {
            // the first one after joining or respawning puts the camera where you were; later ones moved
            // your real player, which in the replay is the recorded copy of you, not the camera
            if (placeCamera) { placeCamera = false; return p; }
            return null;
        }
        if (p instanceof ClientboundGameEventPacket g) {
            var e = g.getEvent();
            if (e == ClientboundGameEventPacket.CHANGE_GAME_MODE || e == ClientboundGameEventPacket.WIN_GAME
                    || e == ClientboundGameEventPacket.DEMO_EVENT || e == ClientboundGameEventPacket.IMMEDIATE_RESPAWN) return null;
            return p;
        }
        if (p instanceof ClientboundPlayerRotationPacket || p instanceof ClientboundPlayerAbilitiesPacket
                || p instanceof ClientboundContainerSetContentPacket || p instanceof ClientboundContainerSetSlotPacket
                || p instanceof ClientboundContainerSetDataPacket || p instanceof ClientboundContainerClosePacket
                || p instanceof ClientboundSetCursorItemPacket || p instanceof ClientboundOpenScreenPacket
                || p instanceof ClientboundOpenBookPacket || p instanceof ClientboundOpenSignEditorPacket
                || p instanceof ClientboundMountScreenOpenPacket || p instanceof ClientboundMerchantOffersPacket
                || p instanceof ClientboundPlayerCombatKillPacket || p instanceof ClientboundPlayerCombatEnterPacket
                || p instanceof ClientboundPlayerCombatEndPacket || p instanceof ClientboundSetCameraPacket
                || p instanceof ClientboundPlayerLookAtPacket || p instanceof ClientboundCooldownPacket
                || p instanceof ClientboundPlayerChatPacket || p instanceof ClientboundTickingStatePacket
                || p instanceof ClientboundTickingStepPacket || p instanceof ClientboundMoveVehiclePacket
                || p instanceof ClientboundBlockChangedAckPacket || p instanceof ClientboundCommandSuggestionsPacket
                || p instanceof ClientboundTagQueryPacket || p instanceof ClientboundPlaceGhostRecipePacket
                || p instanceof ClientboundShowDialogPacket || p instanceof ClientboundClearDialogPacket
                || p instanceof ClientboundLowDiskSpaceWarningPacket || p instanceof ClientboundKeepAlivePacket
                || p instanceof ClientboundPingPacket || p instanceof ClientboundDisconnectPacket
                || p instanceof ClientboundTransferPacket || p instanceof ClientboundResourcePackPushPacket
                || p instanceof ClientboundResourcePackPopPacket || p instanceof ClientboundCookieRequestPacket
                || p instanceof ClientboundStoreCookiePacket || p instanceof ClientboundCustomReportDetailsPacket
                || p instanceof ClientboundDebugSamplePacket) {
            return null;
        }
        return p;
    }

    private static CommonPlayerSpawnInfo spectator(CommonPlayerSpawnInfo i) {
        return new CommonPlayerSpawnInfo(i.dimensionType(), i.dimension(), i.seed(), GameType.SPECTATOR, i.previousGameType(),
                i.isDebug(), i.isFlat(), i.lastDeathLocation(), i.portalCooldown(), i.seaLevel());
    }

    // ------------------------------------------------------------------ cameras

    /** Players in the replay world you can watch through, nearest first (never the camera). */
    public List<Player> players() {
        Minecraft mc = Minecraft.getInstance();
        List<Player> out = new ArrayList<>();
        if (mc.level == null || mc.player == null) return out;
        for (Player pl : mc.level.players()) if (pl != mc.player && !pl.isRemoved()) out.add(pl);
        out.sort((a, b) -> Double.compare(a.distanceToSqr(mc.player), b.distanceToSqr(mc.player)));
        return out;
    }

    /** Follows the next player. */
    public void nextPlayer() { SessionCamera.nextTarget(); }

    public void freeCamera() { SessionCamera.setMode(SessionCamera.Mode.FREE); }

    public String watching() { return SessionCamera.targetName(); }
}
