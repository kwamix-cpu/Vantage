package vantage.perf;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import vantage.config.Prefs;

/**
 * FPS boosts (1.3.5-beta.19): a lower frame rate while the game is minimized, in the background or idle, and not drawing mobs,
 * objects, particles and nametags that are far away. Players, what rides them (server nametags) and
 * projectiles (pearls, arrows) are always drawn, so nothing you need in a fight disappears.
 */
public final class Performance {
    private Performance() {}

    /**
     * The frame-rate cap for how the game is being used right now, or the game's own one (1.3.6-beta.18: the states
     * follow the idea of Dynamic FPS, MIT; none of its code is used): minimized, in the background, or idle.
     */
    public static int framerateLimit(int vanilla) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return vanilla;
        int cap = vanilla;
        try {
            if (Prefs.Performance.MINIMIZED_PAUSE.on() && vantage.compat.Mc.windowMinimized()) cap = Math.min(cap, 1);
        } catch (Throwable ignored) {
        }
        if (Prefs.Performance.BACKGROUND_FPS.on() && !mc.isWindowActive()) cap = Math.min(cap, Prefs.Performance.BACKGROUND_LIMIT.i());
        if (idle()) cap = Math.min(cap, Prefs.Performance.IDLE_LIMIT.i());
        return Math.max(1, cap);
    }

    // ------------------------------------------------------------------ idle and tab-out

    private static long lastInput = System.currentTimeMillis();
    private static double lastMouseX = Double.NaN, lastMouseY = Double.NaN;
    private static float lastYaw, lastPitch;
    private static boolean wasActive = true;
    private static long lastClean;

    /** Idle: the idle cap is on, no input for the minutes picked, the window in front, and no fight going on. */
    public static boolean idle() {
        if (!Prefs.Performance.IDLE_FPS.on() || vantage.combat.FightTracker.active()) return false;
        // watching a replay or session isn't idle, even with your hands off
        if (vantage.compat.Mc.screen() instanceof vantage.replay.Replay3DScreen) return false;
        try {
            if (vantage.session.SessionPlayer.active() != null) return false;
        } catch (Throwable ignored) {
        }
        return System.currentTimeMillis() - lastInput >= Prefs.Performance.IDLE_MINUTES.i() * 60_000L;
    }

    /** Once a client tick: notices input (mouse, keys, turning) for the idle cap, and tidies memory on tab-out. */
    public static void tick(Minecraft mc) {
        tickLeaves();
        long now = System.currentTimeMillis();
        boolean input = false;
        try {
            double mx = mc.mouseHandler.xpos(), my = mc.mouseHandler.ypos();
            if (mx != lastMouseX || my != lastMouseY) input = true;
            lastMouseX = mx;
            lastMouseY = my;
        } catch (Throwable ignored) {
        }
        if (mc.player != null) {
            float yaw = mc.player.getYRot(), pitch = mc.player.getXRot();
            if (yaw != lastYaw || pitch != lastPitch) input = true;
            lastYaw = yaw;
            lastPitch = pitch;
        }
        var o = mc.options;
        if (o != null && (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown()
                || o.keyJump.isDown() || o.keyAttack.isDown() || o.keyUse.isDown())) input = true;
        boolean active = mc.isWindowActive();
        if (active && !wasActive) input = true;   // coming back to the game counts as input
        if (input) lastInput = now;
        // leaving the window: a good moment for the clean-up the game would otherwise do later, maybe mid-fight
        if (!active && wasActive && Prefs.Performance.CLEAN_ON_TABOUT.on() && now - lastClean > 60_000) {
            lastClean = now;
            Thread t = new Thread(System::gc, "Vantage memory tidy");
            t.setDaemon(true);
            t.start();
        }
        wasActive = active;
    }

    /** What the frame rate is held to right now and why, for the Performance page. */
    public static String state() {
        Minecraft mc = Minecraft.getInstance();
        if (idle()) return "Idle: " + Prefs.Performance.IDLE_LIMIT.i() + " FPS until you move";
        if (mc != null && !mc.isWindowActive() && Prefs.Performance.BACKGROUND_FPS.on()) return "Background: " + Prefs.Performance.BACKGROUND_LIMIT.i() + " FPS";
        return "Playing: your normal frame rate";
    }

    /** False to skip drawing this entity: a mob or object past the distance you picked. */
    public static boolean shouldRender(Entity e, double camX, double camY, double camZ) {
        if (!Prefs.Performance.ENTITY_CULL.on() || e == null) return true;
        if (e instanceof Player || e instanceof Projectile) return true;
        int d = Prefs.Performance.ENTITY_DISTANCE.i();
        if (e.distanceToSqr(camX, camY, camZ) <= (double) d * d) return true;
        Minecraft mc = Minecraft.getInstance();
        if (e == mc.getCameraEntity()) return true;
        // a server's nametag riding a player, or anything you ride
        Entity root = e.getRootVehicle();
        return root instanceof Player;
    }

    /** False to drop a particle spawned past the distance you picked. */
    public static boolean keepParticle(double x, double y, double z) {
        if (!Prefs.Performance.PARTICLE_CULL.on()) return true;
        Minecraft mc = Minecraft.getInstance();
        Entity cam = mc.getCameraEntity();
        if (cam == null) return true;
        double dx = x - cam.getX(), dy = y - cam.getEyeY(), dz = z - cam.getZ();
        int d = Prefs.Performance.PARTICLE_DISTANCE.i();
        return dx * dx + dy * dy + dz * dz <= (double) d * d;
    }

    /** False to hide a nametag past the distance you picked; distanceSq is what the game passes. */
    public static boolean nametagInRange(Entity e, double distanceSq) {
        if (!Prefs.Performance.NAMETAG_CULL.on()) return true;
        int d = Prefs.Performance.NAMETAG_DISTANCE.i();
        return distanceSq <= (double) d * d;
    }

    /**
     * False to skip drawing a block entity (chest, sign, head, banner, bed...) past the distance you picked
     * (1.3.6-beta.20, after the block entity culling in Titanium, LGPL; ideas only). Beacons always show:
     * their beam is meant to be seen from far away.
     */
    public static boolean blockEntityInRange(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!Prefs.Performance.BLOCK_ENTITY_CULL.on() || be == null) return true;
        if (be instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity) return true;
        Minecraft mc = Minecraft.getInstance();
        Entity cam = mc.getCameraEntity();
        if (cam == null) return true;
        var pos = be.getBlockPos();
        double dx = pos.getX() + 0.5 - cam.getX(), dy = pos.getY() + 0.5 - cam.getEyeY(), dz = pos.getZ() + 0.5 - cam.getZ();
        int d = Prefs.Performance.BLOCK_ENTITY_DISTANCE.i();
        return dx * dx + dy * dy + dz * dz <= (double) d * d;
    }

    // ------------------------------------------------------------------ culling (1.3.6-beta.22)
    // After the ideas in MoreCulling; written for Vantage, none of its code is used.

    /** The leaves setting the chunks were last built with; a change rebuilds them once. */
    private static int builtLeafMode = -1;

    /** Read on chunk-building threads: 0 off, 1 tops and bottoms, 2 every face against leaves. */
    public static volatile int leafMode = 1;

    /** Called once a tick: notices a change to the leaves setting and redraws the world for it. */
    static void tickLeaves() {
        int m = Prefs.Performance.LEAF_CULL.i();
        leafMode = m;
        if (builtLeafMode == -1) { builtLeafMode = m; return; }
        if (m != builtLeafMode) {
            builtLeafMode = m;
            try { vantage.compat.Mc.reloadChunks(); } catch (Throwable ignored) {}
        }
    }

    /** True to skip drawing a leaf face pressed against another leaf block. */
    public static boolean skipLeafFace(net.minecraft.world.level.block.state.BlockState neighbour, net.minecraft.core.Direction side) {
        int m = leafMode;
        if (m == 0 || !(neighbour.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock)) return false;
        return m == 2 || side.getAxis() == net.minecraft.core.Direction.Axis.Y;
    }

    /** Drops the sign text you can't read: the side facing away, or all of it when the sign is far. */
    public static void trimSign(net.minecraft.world.level.block.entity.BlockEntity be,
                                net.minecraft.client.renderer.blockentity.state.SignRenderState s) {
        if (!Prefs.Performance.SIGN_TEXT_CULL.on() || be == null || s == null) return;
        net.minecraft.world.phys.Vec3 cam;
        try { cam = vantage.compat.Mc.cameraPos(); } catch (Throwable t) { return; }
        if (cam == null) return;
        var pos = be.getBlockPos();
        var state = be.getBlockState();
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
        if (state.getBlock() instanceof net.minecraft.world.level.block.SignBlock sign) {
            var c = sign.getSignHitboxCenterPosition(state);
            cx = pos.getX() + c.x;
            cz = pos.getZ() + c.z;
        }
        double dx = cx - cam.x, dy = pos.getY() + 0.5 - cam.y, dz = cz - cam.z;
        int d = Prefs.Performance.SIGN_TEXT_DISTANCE.i();
        if (dx * dx + dy * dy + dz * dz > (double) d * d) { s.frontText = null; s.backText = null; return; }
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.SignBlock sign)) return;
        // the same test the game uses to pick the side you edit, with a margin so text never pops when seen edge-on
        float facing = sign.getYRotationDegrees(state);
        float toCam = (float) (Math.toDegrees(Math.atan2(-dz, -dx)) - 90.0);
        float diff = Math.abs(net.minecraft.util.Mth.wrapDegrees(facing - toCam));
        if (diff < 75) s.backText = null;
        else if (diff > 105) s.frontText = null;
    }

    /** Drops the item or map in a frame seen from behind or past the distance picked. The frame stays. */
    public static void trimFrame(net.minecraft.world.entity.decoration.ItemFrame frame,
                                 net.minecraft.client.renderer.entity.state.ItemFrameRenderState s) {
        if (!Prefs.Performance.FRAME_CULL.on() || frame == null || s == null) return;
        if (s.item.isEmpty() && s.mapId == null) return;
        net.minecraft.world.phys.Vec3 cam;
        try { cam = vantage.compat.Mc.cameraPos(); } catch (Throwable t) { return; }
        if (cam == null) return;
        double dx = cam.x - frame.getX(), dy = cam.y - frame.getY(), dz = cam.z - frame.getZ();
        int d = Prefs.Performance.FRAME_DISTANCE.i();
        var dir = s.direction;
        boolean far = dx * dx + dy * dy + dz * dz > (double) d * d;
        // behind: the camera is on the wall side of the frame's face
        boolean behind = dir != null && dx * dir.getStepX() + dy * dir.getStepY() + dz * dir.getStepZ() < -0.1;
        if (far || behind) {
            s.item.clear();
            s.mapId = null;
        }
    }

    /** One click: the game's own settings that cost the most frames, turned down. Returns what changed. */
    public static String applyPreset() {
        Minecraft mc = Minecraft.getInstance();
        var o = mc.options;
        StringBuilder done = new StringBuilder();
        try {
            if (o.cloudStatus().get() != CloudStatus.OFF) { o.cloudStatus().set(CloudStatus.OFF); done.append("clouds off, "); }
        } catch (Throwable ignored) {}
        try {
            if (o.entityShadows().get()) { o.entityShadows().set(false); done.append("entity shadows off, "); }
        } catch (Throwable ignored) {}
        try {
            if (o.biomeBlendRadius().get() > 0) { o.biomeBlendRadius().set(0); done.append("biome blend off, "); }
        } catch (Throwable ignored) {}
        try {
            if (o.particles().get() == net.minecraft.server.level.ParticleStatus.ALL) {
                o.particles().set(net.minecraft.server.level.ParticleStatus.DECREASED);
                done.append("fewer particles, ");
            }
        } catch (Throwable ignored) {}
        try {
            if (o.entityDistanceScaling().get() > 0.75) { o.entityDistanceScaling().set(0.75); done.append("entity distance 75%, "); }
        } catch (Throwable ignored) {}
        try {
            o.save();
        } catch (Throwable ignored) {}
        Prefs.Performance.BACKGROUND_FPS.set(true);
        if (done.length() == 0) return "Already set for FPS";
        return "Done: " + done.substring(0, done.length() - 2);
    }
}
