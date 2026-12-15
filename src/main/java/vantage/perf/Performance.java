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
            if (Prefs.Performance.MINIMIZED_PAUSE.on() && mc.getWindow().isMinimized()) cap = Math.min(cap, 1);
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
