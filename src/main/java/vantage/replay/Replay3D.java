package vantage.replay;

import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Theme;
import vantage.config.Prefs;
import vantage.combat.HitQuality;
import vantage.combat.HitSounds;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;
import vantage.compat.Mc;

/**
 * Vantage's own 3D replay. Rebuilds the fight's blocks (on the real spot when you're there, otherwise in
 * the sky above you), puts both fighters and any nearby players back as client-only copies with their
 * skins and gear, plays the recording sample by sample with every block placed or broken in time, and
 * films it with a free, orbit, broadcast or first-person camera. Your real player never moves and
 * nothing is sent to the server; every block is put back when the replay closes.
 */
public final class Replay3D {
    public enum Mode {
        FREE("Free cam"), ORBIT("Orbit"), BROADCAST("Broadcast"), YOU("Your view"), THEM("Their view"), PATH("Path");
        final String label;
        Mode(String label) { this.label = label; }
    }

    /** How far the free camera may fly from the fighters while you're on a server. */
    public static final double FREE_CAM_LIMIT = 12;
    public static final double[] SPEEDS = {0.25, 0.5, 1, 2, 4};
    private static final int ID_YOU = -7_310_001, ID_THEM = -7_310_002, ID_CAM = -7_310_003, ID_EXTRA = -7_310_010;

    public static Replay3D active;

    public final FightRecord rec;
    /** The coaching layer (moments, live tips), when opened from the Coach page; null for a plain replay. */
    public CoachReplay coach;
    private static boolean coachNext;
    public final int dur;
    private final ClientLevel level;
    private final ReplayActor you, them, cam;

    public double playhead;
    public boolean playing = true;
    public int speedIdx = 2;
    public Mode mode;

    /** Camera keyframes for this fight (the "Camera path" camera), saved per fight. */
    public final CameraPath path;
    /** Trim markers: playback and MP4 recording run from inMs to outMs. */
    public double inMs, outMs;
    /** Free camera zoom (FOV in degrees), 0 for the game's own FOV. */
    public float zoomFov;
    /** The FOV the replay camera draws with this frame, 0 for the game's own. */
    private float fovNow;
    // free camera momentum, blocks per ms
    private double velX, velY, velZ;

    private double lastTickPlayhead = -1;
    /** The replay time the players were last handed (one tick ahead of the playhead while playing). */
    private double queueAt;
    // first-person cameras: smoothed look and eye height, restarted after a seek or camera switch
    private boolean povReset = true;
    private double povYaw, povPitch, povEye;
    private int lastSampleIdx = -1;
    private boolean seeked = true;

    // camera
    public double camX, camY, camZ;
    public float camYaw, camPitch;
    private double orbitAngle;
    private int broadcastSide = 1;
    private boolean camReady;

    // saved game state, restored on exit
    private final CameraType savedCameraType;
    private final boolean savedHideGui, savedSmartCull;
    private final int startHurt;
    public String stopReason;

    // live counters for the overlay
    public int hits, taken, combo;
    public HitQuality lastTier;
    public double lastReach;
    public long lastHitShownAt;
    /** Whether the last hit shown was a ghost hit (the server never registered it). */
    public boolean lastGhost;
    /** Their last hit on you: reach (-1 when it couldn't be measured), Track.T_* bits, when it was shown. */
    public double lastTakenReach = -1;
    public int lastTakenBits;
    public long lastTakenShownAt;

    /** Where the fight's starting point is put in the world for this viewing. */
    public final double ax, ay, az;
    /** True when playing where it really happened, false when brought to you. */
    public final boolean original;
    /** The fight's blocks (rebuilt in the sky, or reset on the real spot), or null for old fights. */
    public final Arena.Stage stage;
    public final int arenaBlocks;

    private record BlockStatePalette(net.minecraft.world.level.block.state.BlockState[] states) {}

    // other players near the fight
    private final ReplayActor[] extraActors;
    private final boolean[] extraShown;

    private Replay3D(FightRecord rec, Minecraft mc) {
        this.rec = rec;
        this.dur = Math.max(1, rec.t[rec.t.length - 1]);
        this.level = mc.level;
        Arena arena = rec.arenaLive;
        java.util.concurrent.Future<Arena> job = rec.arenaJob;
        if (arena == null && job != null) {
            // The fight just ended and its blocks are still being written: wait for them
            try {
                arena = job.get(15, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception e) {
                vantage.Vantage.LOG.warn("Arena was not ready", e);
            }
        }
        if (arena == null) arena = Arena.load(rec.arena);
        if (arena != null) {
            rec.arenaLive = arena;
            rec.arenaJob = null;
            vantage.data.Store.keepArenaInMemory(rec);
        }
        if (arena != null && !arena.regions.isEmpty()) {
            BlockStatePalette pal = new BlockStatePalette(arena.decodePalette());
            int ox = (int) Math.floor(rec.originX), oy = (int) Math.floor(rec.originY), oz = (int) Math.floor(rec.originZ);
            // The real spot only if the blocks there match the fight's (dimension names and coordinates
            // are reused by servers for different maps, so they prove nothing)
            boolean real = Prefs.Replay.PLACE.i() == 0 && sameDimension(rec) && arena.matchesWorld(level, ox, oy, oz, pal.states);
            int bx, by, bz;
            if (real) {
                bx = ox; by = oy; bz = oz;
            } else {
                // Rebuild it in the open sky above you, so it never mixes with the ground here
                int[] b = arena.bounds();
                bx = (int) Math.floor(mc.player.getX()) - (b[0] + b[3]) / 2;
                bz = (int) Math.floor(mc.player.getZ()) - (b[2] + b[5]) / 2;
                by = (int) Math.floor(mc.player.getY()) + 12 - b[1];
                if (by + b[4] > 310) by = 310 - b[4];
            }
            this.original = real;
            ax = bx + (rec.originX - ox);
            ay = by + (rec.originY - oy);
            az = bz + (rec.originZ - oz);
            stage = new Arena.Stage(level, arena, bx, by, bz, pal.states, !real);
            arenaBlocks = arena.blockCount();
        } else {
            // Fights from before blocks were recorded: play on the ground here
            this.original = Prefs.Replay.PLACE.i() == 0 && atOriginalSpot(rec);
            if (original) {
                ax = rec.originX;
                ay = rec.originY;
                az = rec.originZ;
            } else {
                double yaw = Math.toRadians(mc.player.getYRot());
                ax = mc.player.getX() - Math.sin(yaw) * 5;
                ay = mc.player.getY();
                az = mc.player.getZ() + Math.cos(yaw) * 5;
            }
            stage = null;
            arenaBlocks = 0;
        }
        this.path = CameraPath.load(rec.start > 0 ? "fight-" + rec.start : null);
        this.inMs = 0;
        this.outMs = dur;
        if (coachNext) {
            coachNext = false;
            this.coach = CoachReplay.build(rec);
        }
        Mode m0 = Mode.values()[Math.max(0, Math.min(Mode.values().length - 1, Prefs.Replay.CAMERA.i()))];
        if (m0 == Mode.PATH && !path.usable()) m0 = Mode.BROADCAST;
        this.mode = m0;

        UUID oppSkin = null;
        try {
            if (rec.opponentUuid != null) oppSkin = UUID.fromString(rec.opponentUuid);
        } catch (IllegalArgumentException ignored) {
        }
        you = new ReplayActor(level, ID_YOU, mc.player.getName().getString(), mc.player.getUUID(), false);
        them = new ReplayActor(level, ID_THEM, rec.opponent, oppSkin, false);
        cam = new ReplayActor(level, ID_CAM, "camera", null, true);
        you.setGear(gear(rec.liveGearYou, rec.pGear));
        them.setGear(gear(rec.liveGearOpp, rec.oGear));
        int ne = rec.extras == null ? 0 : rec.extras.length;
        extraActors = new ReplayActor[ne];
        extraShown = new boolean[ne];
        for (int k = 0; k < ne; k++) {
            FightRecord.Extra e = rec.extras[k];
            UUID skin = null;
            try {
                if (e.uuid != null) skin = UUID.fromString(e.uuid);
            } catch (IllegalArgumentException ignored) {
            }
            extraActors[k] = new ReplayActor(level, ID_EXTRA - k, e.name == null ? "Player" : e.name, skin, false);
            extraActors[k].setGear(gear(null, e.gear));
        }

        savedCameraType = mc.options.getCameraType();
        savedHideGui = Mc.hudHidden();
        savedSmartCull = mc.smartCull;
        startHurt = mc.player.hurtTime;
    }

    private static ItemStack[] gear(Object[] live, String[] ids) {
        ItemStack[] out = new ItemStack[ReplayItems.GEAR.length];
        for (int i = 0; i < out.length; i++) {
            if (live != null && i < live.length && live[i] instanceof ItemStack s) out[i] = s.copy();
            else out[i] = ReplayItems.stack(ids != null && i < ids.length ? ids[i] : null);
        }
        return out;
    }

    // ------------------------------------------------------------------ starting and stopping

    /** Null when the fight can be watched in 3D right now, otherwise the reason it cannot. */
    public static String whyNot(FightRecord rec) {
        Minecraft mc = Minecraft.getInstance();
        if (rec == null || !rec.has3d()) return "This fight was recorded before 3D replays existed. Use Map instead.";
        if (mc.player == null || mc.level == null) return "Join a world first.";
        return null;
    }

    private static boolean sameDimension(FightRecord rec) {
        Minecraft mc = Minecraft.getInstance();
        try {
            return mc.level != null && rec.dimension != null && Mc.dimension(mc.level).equals(rec.dimension);
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when you're in the dimension the fight happened in and its spot is loaded. */
    public static boolean atOriginalSpot(FightRecord rec) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || rec.dimension == null) return false;
        try {
            if (!Mc.dimension(mc.level).equals(rec.dimension)) return false;
        } catch (Throwable t) {
            return false;
        }
        int chunkX = (int) Math.floor(rec.originX) >> 4, chunkZ = (int) Math.floor(rec.originZ) >> 4;
        return mc.level.getChunkSource().hasChunk(chunkX, chunkZ);
    }

    /** Like open, with the coach's moments and tips on top. Returns the reason if it could not start. */
    public static String openCoached(FightRecord rec, net.minecraft.client.gui.screens.Screen back) {
        coachNext = true;
        String why = open(rec, back);
        if (why != null) coachNext = false;
        else if (active != null && active.rec == rec && active.coach == null) active.coach = CoachReplay.build(rec);
        return why;
    }

    /** Starts the replay and opens its screen. Returns the reason if it could not start. */
    public static String open(FightRecord rec, net.minecraft.client.gui.screens.Screen back) {
        Minecraft mc0 = Minecraft.getInstance();
        if (rec != null && rec.has3d() && (mc0.level == null || mc0.player == null)) {
            // From the title screen: choose any world, and the replay starts once you're in it
            vantage.Vantage.queueWorldReplay(rec);
            Mc.setScreen(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(back));
            return null;
        }
        String why = whyNot(rec);
        if (why != null) return why;
        Minecraft mc = Minecraft.getInstance();
        stopActive();
        Replay3D r = new Replay3D(rec, mc);
        try {
            r.you.spawn();
            r.them.spawn();
            r.cam.spawn();
            for (ReplayActor x : r.extraActors) x.spawn();
        } catch (Throwable t) {
            vantage.Vantage.LOG.warn("Could not start the 3D replay", t);
            r.you.despawn();
            r.them.despawn();
            r.cam.despawn();
            for (ReplayActor x : r.extraActors) x.despawn();
            return "Could not start the 3D replay (see latest.log).";
        }
        active = r;
        mc.smartCull = false;
        Mc.setHudHidden(true);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        r.seekTo(0);
        r.applyCamera(mc, 0, null);
        Mc.setScreen(new Replay3DScreen(r, back));
        return null;
    }

    public static void stopActive() {
        if (active != null) active.stop();
    }

    private boolean stopped;

    public void stop() {
        if (stopped) return;
        stopped = true;
        if (active == this) active = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == level) {
            you.despawn();
            them.despawn();
            cam.despawn();
            for (ReplayActor x : extraActors) x.despawn();
        }
        if (stage != null && mc.level == level) {
            try {
                stage.restore();
            } catch (Throwable t) {
                vantage.Vantage.LOG.warn("Could not put the blocks back after the replay", t);
            }
        }
        PovView.setReplay(null);
        you.setPov(false, 0, 0);
        them.setPov(false, 0, 0);
        if (mc.player != null) mc.setCameraEntity(mc.player);
        Mc.setHudHidden(savedHideGui);
        mc.options.setCameraType(savedCameraType);
        mc.smartCull = savedSmartCull;
    }

    // ------------------------------------------------------------------ playback

    private int idx(double t) {
        int lo = 0, hi = rec.t.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (rec.t[mid] <= t) lo = mid; else hi = mid - 1;
        }
        return lo;
    }

    private static float lerpAngle(float a, float b, double f) {
        float d = ((b - a) % 360 + 540) % 360 - 180;
        return (float) (a + d * f);
    }

    /** World position and look of one fighter at time t. */
    public double[] pose(boolean opp, double t) {
        int i = idx(t), j = Math.min(i + 1, rec.t.length - 1);
        double span = rec.t[j] - rec.t[i];
        double f = span <= 0 ? 0 : Math.max(0, Math.min(1, (t - rec.t[i]) / span));
        float[] X = opp ? rec.ox : rec.px, Y = opp ? rec.oy : rec.py, Z = opp ? rec.oz : rec.pz;
        short[] yaw = opp ? rec.oyaw : rec.pyaw;
        float[] pitch = opp ? rec.opitch : rec.ppitch, head = opp ? rec.ohead : rec.phead;
        return new double[]{
                ax + X[i] + (X[j] - X[i]) * f,
                ay + Y[i] + (Y[j] - Y[i]) * f,
                az + Z[i] + (Z[j] - Z[i]) * f,
                lerpAngle(yaw[i], yaw[j], f),
                pitch[i] + (pitch[j] - pitch[i]) * f,
                lerpAngle(head[i], head[j], f)};
    }

    private ItemStack itemAt(boolean opp, int i) {
        if (!opp && rec.liveGearYou != null && rec.pi != null && rec.liveGearYou.length > ReplayItems.GEAR.length
                && i == 0 && rec.liveGearYou[ReplayItems.GEAR.length] instanceof ItemStack s) {
            return s; // exact starting item
        }
        byte[] ix = opp ? rec.oi : rec.pi;
        if (ix == null || rec.items == null || i >= ix.length || ix[i] < 0 || ix[i] >= rec.items.length) return ItemStack.EMPTY;
        return ReplayItems.stack(rec.items[ix[i]]);
    }

    private ReplayActor.State state(boolean opp, double t, int fromIdx, int toIdx) {
        double[] p = pose(opp, t);
        int i = idx(t);
        boolean swing = false, hurt = false;
        int flags = rec.fl == null ? 0 : rec.fl[i];
        if (rec.fl != null) {
            for (int k = Math.max(0, fromIdx + 1); k <= toIdx && k < rec.fl.length; k++) {
                if ((rec.fl[k] & (opp ? Track.F_OPP_SWING : Track.F_YOU_SWING)) != 0) swing = true;
                if ((rec.fl[k] & (opp ? Track.F_OPP_HURT : Track.F_YOU_HURT)) != 0) hurt = true;
            }
        }
        boolean crouch = (flags & (opp ? Track.F_OPP_CROUCH : Track.F_YOU_CROUCH)) != 0;
        float[] hp = opp ? rec.oh : rec.ph;
        float health = hp != null && i < hp.length ? hp[i] : -1;
        return new ReplayActor.State(p[0], p[1], p[2], (float) p[3], (float) p[4], (float) p[5], crouch, swing, hurt, itemAt(opp, i),
                health, opp ? null : hudAt(i));
    }

    /** Your HUD line (hotbar, hunger, XP, armour) at sample i, or null for fights recorded before it was. */
    private String hudAt(int i) {
        int[] at = rec.hudAt;
        if (at == null || rec.hud == null || at.length == 0 || at[0] > i) return rec.hud != null && rec.hud.length > 0 ? rec.hud[0] : null;
        int lo = 0, hi = Math.min(at.length, rec.hud.length) - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (at[mid] <= i) lo = mid; else hi = mid - 1;
        }
        return rec.hud[lo];
    }

    public void seekTo(double t) {
        povReset = true;
        playhead = Math.max(0, Math.min(dur, t));
        seeked = true;
    }

    /** Game tick: hand the fighters their next pose, with swings and hurt flashes since the last tick. */
    public static void tickActive(Minecraft mc) {
        Replay3D r = active;
        if (r == null) return;
        if (mc.level != r.level || mc.player == null) {
            r.stopReason = "You left the world.";
            r.stop();
            return;
        }
        if (mc.player.hurtTime > r.startHurt && mc.player.hurtTime > 0) {
            r.stopReason = "Replay stopped: you took damage.";
            r.stop();
            if (Mc.screen() instanceof Replay3DScreen) Mc.setScreen(null);
            Mc.chat(net.minecraft.network.chat.Component.literal("§c[Vantage] " + r.stopReason));
            return;
        }
        r.tick();
    }

    /** 0..1 while the arena is being built, 1 when ready. */
    public float buildProgress() { return stage == null ? 1 : stage.progress(); }

    private void tick() {
        if (stage != null && !stage.done()) {
            stage.step();
            seekTo(0);       // hold the fight at the start until the arena is built
            if (stage.done()) playing = true;
            else playing = false;
        }
        if (stage != null && stage.done()) stage.playTo(playhead);
        // The game draws a player between its last two ticks, so a pose handed over now is fully reached
        // only one tick later. Hand over the pose one tick ahead, so the players are drawn where the
        // playhead (and the camera) is, not 50 ms behind it.
        queueAt = playing ? Math.min(end(), playhead + 50 * SPEEDS[speedIdx]) : playhead;
        int now = idx(queueAt);
        if (seeked || lastTickPlayhead < 0 || Math.abs(playhead - lastTickPlayhead) > 600) {
            queueAt = playhead;
            now = idx(playhead);
            you.snapNow(state(false, playhead, now, now));
            them.snapNow(state(true, playhead, now, now));
            for (int k = 0; k < extraActors.length; k++) moveExtra(k, now, now, true);
            recount();
            seeked = false;
        } else {
            you.queue(state(false, queueAt, lastSampleIdx, now));
            them.queue(state(true, queueAt, lastSampleIdx, now));
            for (int k = 0; k < extraActors.length; k++) moveExtra(k, lastSampleIdx, now, false);
            eventsBetween(lastTickPlayhead, playhead);
        }
        lastSampleIdx = now;
        lastTickPlayhead = playhead;
    }

    /** Moves another player to the playhead; parks them out of sight while they weren't near the fight. */
    private void moveExtra(int k, int fromIdx, int toIdx, boolean snap) {
        FightRecord.Extra e = rec.extras[k];
        ReplayActor a = extraActors[k];
        int i = Math.min(toIdx, e.fl.length - 1);
        boolean present = i >= 0 && (e.fl[i] & FightRecord.Extra.X_PRESENT) != 0;
        if (!present) {
            if (extraShown[k] || snap) {
                a.snapNow(new ReplayActor.State(ax, ay - 4000, az, 0, 0, 0, false, false, false, ItemStack.EMPTY));
                extraShown[k] = false;
            }
            return;
        }
        int j = Math.min(i + 1, e.fl.length - 1);
        boolean lerp = j != i && (e.fl[j] & FightRecord.Extra.X_PRESENT) != 0 && rec.t[j] > rec.t[i];
        double f = lerp ? Math.max(0, Math.min(1, (queueAt - rec.t[i]) / (double) (rec.t[j] - rec.t[i]))) : 0;
        int jj = lerp ? j : i;
        boolean swing = false, hurt = false;
        for (int q = Math.max(0, fromIdx + 1); q <= i; q++) {
            if ((e.fl[q] & FightRecord.Extra.X_SWING) != 0) swing = true;
            if ((e.fl[q] & FightRecord.Extra.X_HURT) != 0) hurt = true;
        }
        ItemStack held = rec.items != null && e.item[i] >= 0 && e.item[i] < rec.items.length ? ReplayItems.stack(rec.items[e.item[i]]) : ItemStack.EMPTY;
        ReplayActor.State st = new ReplayActor.State(
                ax + e.x[i] + (e.x[jj] - e.x[i]) * f, ay + e.y[i] + (e.y[jj] - e.y[i]) * f, az + e.z[i] + (e.z[jj] - e.z[i]) * f,
                lerpAngle(e.yaw[i], e.yaw[jj], f), (float) (e.pitch[i] + (e.pitch[jj] - e.pitch[i]) * f), lerpAngle(e.head[i], e.head[jj], f),
                (e.fl[i] & FightRecord.Extra.X_CROUCH) != 0, swing, hurt, held);
        if (snap || !extraShown[k]) a.snapNow(st);
        else a.queue(st);
        extraShown[k] = true;
    }

    /** Counters straight from the events up to the playhead (after a seek). */
    private void recount() {
        hits = taken = combo = 0;
        if (rec.et == null) return;
        for (int i = 0; i < rec.et.length && rec.et[i] <= playhead; i++) count(i);
    }

    private void count(int i) {
        int k = rec.ek[i];
        if (k == 0) { hits++; combo++; }
        else if (k == 1) { taken++; combo = 0; }
    }

    private void eventsBetween(double from, double to) {
        if (rec.et == null || to <= from) return;
        boolean sound = speedIdx <= 2 && Prefs.Replay.SOUNDS.on();
        boolean game = Prefs.Replay.SOUND_STYLE.i() == 0;
        for (int i = 0; i < rec.et.length; i++) {
            if (rec.et[i] <= from || rec.et[i] > to) continue;
            count(i);
            if (rec.ek[i] == 0) {
                lastTier = rec.eq != null ? HitQuality.byCode(rec.eq[i]) : HitQuality.NORMAL;
                lastReach = rec.er != null ? rec.er[i] : 0;
                lastHitShownAt = System.currentTimeMillis();
                lastGhost = reg(i) == vantage.combat.HitReg.REG_GHOST;
                if (sound) {
                    if (game) {
                        double[] p = pose(true, rec.et[i]);
                        HitSounds.playGame(p[0], p[1] + 1, p[2], lastTier.crit(), lastTier.sprint(), lastTier == HitQuality.WEAK, lastGhost);
                    } else {
                        HitSounds.play(lastTier);
                    }
                }
            } else if (rec.ek[i] == 1) {
                int bits = rec.eq != null ? rec.eq[i] : 0;
                lastTakenBits = bits;
                lastTakenReach = (bits & Track.T_MEASURED) != 0 && rec.er != null ? rec.er[i] : -1;
                lastTakenShownAt = System.currentTimeMillis();
                if (sound && game) {
                    double[] p = pose(false, rec.et[i]);
                    HitSounds.playGame(p[0], p[1] + 1, p[2], (bits & Track.T_CRIT) != 0, (bits & Track.T_SPRINT) != 0, false);
                }
            }
        }
    }

    /** Other players near the fight, and whether each is in view right now. */
    public ReplayActor[] extras() { return extraActors; }

    public boolean extraShown(int k) { return k >= 0 && k < extraShown.length && extraShown[k]; }

    /** Whether the server registered hit event i (HitReg.REG_*; 0 when unknown or recorded before 1.3). */
    public int reg(int i) { return rec.eg != null && i >= 0 && i < rec.eg.length ? rec.eg[i] : 0; }

    /** Your ghost hits in this fight, and the hits whose registration is known. */
    public int[] ghostCount() {
        int ghost = 0, known = 0;
        if (rec.eg != null) for (byte b : rec.eg) {
            if (b == vantage.combat.HitReg.REG_GHOST) { ghost++; known++; }
            else if (b == vantage.combat.HitReg.REG_OK) known++;
        }
        return new int[]{ghost, known};
    }

    /** The replay copy of you (false) or your opponent (true). */
    public ReplayActor actor(boolean opp) { return opp ? them : you; }

    /** Whether a fighter was crouching at time t. */
    public boolean crouching(boolean opp, double t) {
        if (rec.fl == null) return false;
        int i = idx(t);
        return i < rec.fl.length && (rec.fl[i] & (opp ? Track.F_OPP_CROUCH : Track.F_YOU_CROUCH)) != 0;
    }

    // ------------------------------------------------------------------ camera

    /** Called every frame by the replay screen: advance time and place the camera. */
    public void frame(Minecraft mc, double dtMs, Replay3DScreen.Input in) {
        if (stopped) return;
        if (playing) {
            if (playhead < inMs - 1) playhead = inMs;
            playhead += dtMs * SPEEDS[speedIdx];
            double end = end();
            if (playhead >= end) { playhead = end; playing = false; }
        }
        applyCamera(mc, dtMs, in);
    }

    private static float yawTo(double dx, double dz) { return (float) Math.toDegrees(Math.atan2(-dx, dz)); }
    private static float pitchTo(double dx, double dy, double dz) { return (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))); }

    private void lookAt(double tx, double ty, double tz) {
        camYaw = yawTo(tx - camX, tz - camZ);
        camPitch = pitchTo(tx - camX, ty - camY, tz - camZ);
    }

    private void applyCamera(Minecraft mc, double dtMs, Replay3DScreen.Input in) {
        double[] a = pose(false, playhead), b = pose(true, playhead);
        double mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2 + 1.2, mz = (a[2] + b[2]) / 2;
        double follow = 1 - Math.exp(-dtMs / 180.0);

        if (!camReady) {
            placeBroadcast(a, b, mx, my, mz, 1);
            camReady = true;
        }

        fovNow = zoomFov;
        boolean pov = mode == Mode.YOU || mode == Mode.THEM;
        if (!pov) {
            PovView.setReplay(null);
            you.setPov(false, 0, 0);
            them.setPov(false, 0, 0);
        }
        // Through someone's eyes it looks like playing: the game's HUD, hand and name tags are on (and theirs);
        // the other cameras film the fight with the HUD off, as before
        Mc.setHudHidden(!pov);
        switch (mode) {
            case YOU, THEM -> {
                fovNow = 0;
                boolean opp = mode == Mode.THEM;
                povCamera(opp, dtMs);
                ReplayActor eyes = opp ? them : you;
                (opp ? you : them).setPov(false, 0, 0);
                eyes.setPov(true, camYaw, camPitch);
                setCamera(mc, eyes);
                PovView.setReplay(eyes);
                return;
            }
            case FREE -> {
                // Momentum: the camera speeds up and glides to a stop instead of starting and stopping dead,
                // so hand-flown shots look smooth on video
                double tvx = 0, tvy = 0, tvz = 0;
                if (in != null) {
                    double speed = Prefs.Replay.FLY_SPEED.i() / 1000.0 * (in.fast ? 3 : 1);
                    double yaw = Math.toRadians(camYaw);
                    double fx = -Math.sin(yaw), fz = Math.cos(yaw);
                    double rx = -fz, rz = fx;
                    tvx = (fx * in.forward + rx * in.strafe) * speed;
                    tvz = (fz * in.forward + rz * in.strafe) * speed;
                    tvy = in.up * speed;
                }
                double ease = Prefs.Replay.SMOOTH_FLY.on() ? 1 - Math.exp(-dtMs / 140.0) : 1;
                velX += (tvx - velX) * ease;
                velY += (tvy - velY) * ease;
                velZ += (tvz - velZ) * ease;
                camX += velX * dtMs;
                camY += velY * dtMs;
                camZ += velZ * dtMs;
                keepNear(mc, mx, my, mz);
            }
            case PATH -> {
                CameraPath.Pose p = path.at(playhead);
                if (p == null) {
                    placeBroadcast(a, b, mx, my, mz, broadcastSide);
                    fovNow = 0;
                } else {
                    camX = ax + p.x();
                    camY = ay + p.y();
                    camZ = az + p.z();
                    camYaw = p.yaw();
                    camPitch = p.pitch();
                    fovNow = p.fov();
                    keepNear(mc, mx, my, mz);
                }
            }
            case ORBIT -> {
                orbitAngle += dtMs / 16000.0 * Math.PI * 2;
                double r = Prefs.Replay.ORBIT.i();
                double tx = mx + Math.cos(orbitAngle) * r, ty = my + 2.5, tz = mz + Math.sin(orbitAngle) * r;
                camX += (tx - camX) * follow;
                camY += (ty - camY) * follow;
                camZ += (tz - camZ) * follow;
                lookAt(mx, my - 0.3, mz);
            }
            case BROADCAST -> {
                double tx0 = camX, ty0 = camY, tz0 = camZ;
                placeBroadcast(a, b, mx, my, mz, broadcastSide);
                double tx = camX, ty = camY, tz = camZ;
                camX = tx0 + (tx - tx0) * follow;
                camY = ty0 + (ty - ty0) * follow;
                camZ = tz0 + (tz - tz0) * follow;
                lookAt(mx, my - 0.3, mz);
            }
        }
        setCamera(mc, cam);
        cam.placeCamera(camX, camY, camZ, camYaw, camPitch);
    }

    /**
     * First person through a fighter's eyes, like playing: the camera is the fighter itself, so the game draws
     * the world from their eyes without their body, with their hand, HUD and the hurt shake. Where the eyes
     * are comes from the fighter (moved a tick at a time like any player); where they look is set every frame
     * from the recording, on a smooth curve through the samples, lightly smoothed to take out the network
     * wobble in the other player's head movement.
     */
    private void povCamera(boolean opp, double dtMs) {
        double t = playhead;
        double[] p = smoothPose(opp, t);
        double eye = crouching(opp, t) ? 1.27 : 1.62;
        if (povReset) {
            povYaw = p[3];
            povPitch = p[4];
            povEye = eye;
            povReset = false;
        } else {
            double look = 1 - Math.exp(-dtMs / (opp ? 45.0 : 22.0));
            povYaw += wrapDeg(p[3] - povYaw) * look;
            povPitch += (p[4] - povPitch) * look;
            povEye += (eye - povEye) * (1 - Math.exp(-dtMs / 70.0));
        }
        // kept up to date for the other cameras (the free camera starts here) and camera keyframes
        camX = p[0];
        camY = p[1] + povEye;
        camZ = p[2];
        camYaw = (float) povYaw;
        camPitch = (float) Math.max(-90, Math.min(90, povPitch));
    }

    private static double wrapDeg(double d) {
        d = d % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    /**
     * Like {@link #pose}, but on a curve through the neighbouring samples (cubic Hermite with tangents
     * from the samples either side, scaled by their real times) instead of straight lines, so the view
     * doesn't kink at every sample. Look yaw is the head's, which is recorded more finely than the body's.
     */
    public double[] smoothPose(boolean opp, double t) {
        int n = rec.t.length;
        int i = idx(t), j = Math.min(i + 1, n - 1), h = Math.max(0, i - 1), k = Math.min(j + 1, n - 1);
        double ti = rec.t[i], tj = rec.t[j], span = tj - ti;
        float[] X = opp ? rec.ox : rec.px, Y = opp ? rec.oy : rec.py, Z = opp ? rec.oz : rec.pz;
        float[] pitch = opp ? rec.opitch : rec.ppitch, head = opp ? rec.ohead : rec.phead;
        if (span <= 0) return new double[]{ax + X[i], ay + Y[i], az + Z[i], head[i], pitch[i], head[i]};
        double s = Math.max(0, Math.min(1, (t - ti) / span));
        double th = rec.t[h], tk = rec.t[k];
        double yi = head[i], yj = yi + wrapDeg(head[j] - yi), yh = yi + wrapDeg(head[h] - yi), yk = yj + wrapDeg(head[k] - yj);
        double yaw = herm(s, span, ti, tj, th, tk, yh, yi, yj, yk);
        return new double[]{
                ax + herm(s, span, ti, tj, th, tk, X[h], X[i], X[j], X[k]),
                ay + herm(s, span, ti, tj, th, tk, Y[h], Y[i], Y[j], Y[k]),
                az + herm(s, span, ti, tj, th, tk, Z[h], Z[i], Z[j], Z[k]),
                yaw,
                Math.max(-90, Math.min(90, herm(s, span, ti, tj, th, tk, pitch[h], pitch[i], pitch[j], pitch[k]))),
                yaw};
    }

    private static double herm(double s, double span, double ti, double tj, double th, double tk,
                               double vh, double vi, double vj, double vk) {
        double mi = tj - th > 0 ? (vj - vh) / (tj - th) : 0;
        double mj = tk - ti > 0 ? (vk - vi) / (tk - ti) : 0;
        double s2 = s * s, s3 = s2 * s;
        return (2 * s3 - 3 * s2 + 1) * vi + (s3 - 2 * s2 + s) * span * mi + (-2 * s3 + 3 * s2) * vj + (s3 - s2) * span * mj;
    }

    /**
     * On a server, the flying cameras stay near the fight: an unlimited flying camera in a live world would
     * work as a freecam (looking through walls, scouting), which servers ban.
     */
    private void keepNear(Minecraft mc, double mx, double my, double mz) {
        if (mc.hasSingleplayerServer()) return;
        double dx = camX - mx, dy = camY - my, dz = camZ - mz, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > FREE_CAM_LIMIT) {
            double k = FREE_CAM_LIMIT / d;
            camX = mx + dx * k;
            camY = my + dy * k;
            camZ = mz + dz * k;
            velX = velY = velZ = 0;
        }
    }

    /** Side-on TV angle: off to one side of the line between the fighters, a little above them. */
    private void placeBroadcast(double[] a, double[] b, double mx, double my, double mz, int side) {
        double dx = b[0] - a[0], dz = b[2] - a[2];
        double len = Math.max(0.5, Math.hypot(dx, dz));
        double nx = -dz / len * side, nz = dx / len * side;
        double dist = Math.max(5.5, len * 1.4 + 3);
        camX = mx + nx * dist;
        camY = my + 2.2;
        camZ = mz + nz * dist;
        lookAt(mx, my - 0.3, mz);
    }

    private void setCamera(Minecraft mc, Entity e) {
        if (mc.getCameraEntity() != e) mc.setCameraEntity(e);
    }

    public void setMode(Mode m) {
        if (m == mode) return;
        // the free camera starts wherever the last camera was (every camera keeps camX..camPitch up to date)
        if (m == Mode.FREE && mode == Mode.PATH && fovNow > 0) zoomFov = fovNow; // keep the path's zoom
        velX = velY = velZ = 0;
        povReset = true;
        mode = m;
        Prefs.Replay.CAMERA.set(m.ordinal());
    }

    // ------------------------------------------------------------------ camera keyframes and trimming

    /** Where playback stops: the out marker. */
    public double end() { return Math.max(inMs, Math.min(dur, outMs)); }

    public boolean trimmed() { return inMs > 0 || outMs < dur; }

    /** The FOV the replay camera should draw with, or 0 for the game's own (read by FovMixin every frame). */
    public static float fovOverride() {
        Replay3D r = active;
        if (r == null || r.stopped) return 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() != r.cam) return 0;
        return r.fovNow > 0 ? r.fovNow : 0;
    }

    /** The game's own FOV setting. */
    public static float gameFov() {
        try {
            return Minecraft.getInstance().options.fov().get();
        } catch (Throwable t) {
            return 70;
        }
    }

    /** The FOV the camera is drawing with right now, in degrees. */
    public float currentFov() { return fovNow > 0 ? fovNow : gameFov(); }

    /** Zooms the free, orbit and broadcast cameras (steps of 5 degrees; back to the game's FOV at its value). */
    public void zoom(int step) {
        float f = (zoomFov > 0 ? zoomFov : gameFov()) - step * 5;
        f = Math.max(10, Math.min(130, f));
        zoomFov = Math.abs(f - gameFov()) < 0.5 ? 0 : f;
    }

    /** Adds (or updates) a camera keyframe at the playhead from where the camera is now. Returns its index. */
    public int addKeyframe() {
        double x = camX, y = camY, z = camZ;
        float yaw = camYaw, pitch = camPitch;
        return path.put(playhead, x - ax, y - ay, z - az, yaw, pitch, currentFov(), CameraPath.Ease.SMOOTH);
    }

    /** Puts the free camera exactly where the camera path is, so it can be adjusted and keyframed again. */
    public void takeOverPath() {
        if (mode != Mode.PATH) return;
        float f = fovNow;
        setMode(Mode.FREE);
        zoomFov = f > 0 && Math.abs(f - gameFov()) >= 0.5 ? f : 0;
    }

    /** Moves one game tick (50 ms of the fight) forward or back, and pauses. */
    public void step(int dir) {
        playing = false;
        seekTo(playhead + dir * 50);
    }

    public void flipBroadcastSide() { broadcastSide = -broadcastSide; }

    public void look(double dYaw, double dPitch) {
        camYaw += (float) dYaw;
        camPitch = (float) Math.max(-89, Math.min(89, camPitch + dPitch));
    }
}
