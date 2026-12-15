package vantage.perf;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import vantage.config.Prefs;

/**
 * FPS boosts (1.3.5-beta.19): a lower frame rate while the game is in the background, and not drawing mobs,
 * objects, particles and nametags that are far away. Players, what rides them (server nametags) and
 * projectiles (pearls, arrows) are always drawn, so nothing you need in a fight disappears.
 */
public final class Performance {
    private Performance() {}

    /** The frame-rate cap with the game in the background, or the game's own one. */
    public static int framerateLimit(int vanilla) {
        if (!Prefs.Performance.BACKGROUND_FPS.on()) return vanilla;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.isWindowActive()) return vanilla;
        return Math.min(vanilla, Prefs.Performance.BACKGROUND_LIMIT.i());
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
