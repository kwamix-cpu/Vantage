package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Where your crosshair is on a player's hitbox, as you see it, for the hit map and aim angle HUDs.
 *
 * Hitboxes are boxes that never turn, so from the side you see a face and from a diagonal you see a corner,
 * which looks up to 41% wider. Positions here are on the box's silhouette from your eyes: u is -1 at its
 * left edge and +1 at its right, v is 0 at their feet and 1 at the top of their head. Outside the box
 * (|u| &gt; 1, or v outside 0..1) is a miss.
 */
public final class AimTrack {
    private AimTrack() {}

    /** A point on their silhouette, and whether that swing hit. */
    public record Dot(float u, float v, boolean hit, long at) {}

    /** The crosshair against a box right now. */
    public record Aim(float u, float v, float yawOff, float pitchOff, float viewAngle, float widthGain, double dist) {}

    private static final int MAX = 120;
    private static final Dot[] DOTS = new Dot[MAX];
    private static int head, count;
    public static long lastDotAt;

    /** This fight's swings and hits (or the last fight's, between fights): every swing counts, not just the dots shown. */
    private static int fightSwings, fightHits;
    private static long fightStart = -1;

    public static synchronized void add(Dot d) {
        long st = FightTracker.start;
        if (st != fightStart) { fightStart = st; fightSwings = fightHits = 0; }
        fightSwings++;
        if (d.hit()) fightHits++;
        DOTS[head] = d;
        head = (head + 1) % MAX;
        count = Math.min(count + 1, MAX);
        lastDotAt = d.at();
    }

    /** The newest n dots, oldest first. */
    public static synchronized Dot[] recent(int n) {
        n = Math.min(n, count);
        Dot[] out = new Dot[n];
        for (int i = 0; i < n; i++) out[i] = DOTS[(head - n + i + MAX) % MAX];
        return out;
    }

    public static synchronized void clear() { head = count = 0; fightSwings = fightHits = 0; }

    public static synchronized int fightSwings() { return fightSwings; }

    public static synchronized int fightHits() { return fightHits; }

    /** When the swings counted by fightSwings started (FightTracker.start of that fight). */
    public static synchronized long fightStart() { return fightStart; }

    /** How far the frame is between two game ticks, so HUDs move smoothly instead of 20 steps a second. */
    public static float partialTick() {
        try {
            return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        } catch (Throwable t) {
            return 1f;
        }
    }

    /** Where the player's look ray crosses the target's silhouette, and the angles around it. */
    public static Aim aim(Player self, Entity target) { return aim(self, target, 1f); }

    /**
     * The same, at a point between ticks: positions and rotations are blended from last tick to this one like
     * the game draws them, so a HUD calling this every frame doesn't step and shake.
     */
    public static Aim aim(Player self, Entity target, float pt) {
        float selfYaw = self.getViewYRot(pt), selfPitch = self.getViewXRot(pt);
        double yaw = Math.toRadians(selfYaw), pitch = Math.toRadians(selfPitch);
        double dx = -Math.sin(yaw) * Math.cos(pitch), dy = -Math.sin(pitch), dz = Math.cos(yaw) * Math.cos(pitch);
        net.minecraft.world.phys.Vec3 eye = self.getEyePosition(pt), at = target.getPosition(pt);
        double ox = eye.x, oy = eye.y, oz = eye.z;
        double cx = at.x, cz = at.z, minY = at.y, h = Math.max(1e-6, target.getBbHeight());
        double hw = target.getBbWidth() / 2.0;

        // horizontal direction from you to them: the silhouette faces this way
        double lx = cx - ox, lz = cz - oz, len = Math.hypot(lx, lz);
        if (len < 1e-4) return null;
        double fx = lx / len, fz = lz / len;
        double rx = -fz, rz = fx;                              // to your right, looking at them
        double half = hw * (Math.abs(fx) + Math.abs(fz));      // half the silhouette width of a box that doesn't turn

        double along = dx * fx + dz * fz;
        float u, v;
        if (along <= 1e-4) {
            u = 9; v = 9;                                     // looking away
        } else {
            double t = len / along;
            double px = ox + dx * t, py = oy + dy * t, pz = oz + dz * t;
            u = (float) (((px - cx) * rx + (pz - cz) * rz) / Math.max(1e-6, half));
            v = (float) ((py - minY) / h);
        }
        // angles from your crosshair to the centre of their box
        double centreYaw = Math.toDegrees(Math.atan2(-lx, lz));
        float yawOff = (float) wrap(centreYaw - selfYaw);
        double cy = minY + h / 2 - oy;
        float centrePitch = (float) -Math.toDegrees(Math.atan2(cy, len));
        float pitchOff = centrePitch - selfPitch;
        // 0 = facing a flat side, 45 = looking at a corner
        double a = Math.toDegrees(Math.atan2(Math.abs(lx), Math.abs(lz)));
        float view = (float) Math.min(a, 90 - a);
        float gain = (float) (Math.abs(fx) + Math.abs(fz) - 1);
        return new Aim(u, v, -yawOff, -pitchOff, view, gain, len);
    }

    private static double wrap(double d) {
        d %= 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    /**
     * Whether your crosshair is on their hitbox right now: your look ray from your eyes goes through their box,
     * the same box the game's own hit check uses. Distance isn't checked here, so tracking counts even a step
     * outside reach.
     */
    public static boolean onBox(Player self, Entity target) {
        net.minecraft.world.phys.Vec3 eye = self.getEyePosition();
        net.minecraft.world.phys.AABB box = target.getBoundingBox();
        if (box.contains(eye)) return true;
        net.minecraft.world.phys.Vec3 end = eye.add(self.getViewVector(1f).scale(16));
        return box.clip(eye, end).isPresent();
    }

    /** Records a swing against this target: a hit, or a miss while they were the one you were fighting. */
    public static void swing(Player self, Entity target, boolean hit) {
        if (self == null || target == null || target.isRemoved()) return;
        Aim a = aim(self, target);
        if (a == null || a.u() > 8) return;
        add(new Dot(a.u(), a.v(), hit, System.currentTimeMillis()));
        FightTracker.noteDot(target, a.u(), a.v(), hit, a.viewAngle());
    }

    /**
     * Who the aim HUDs look at: the player you're fighting, else the player under your crosshair, else the
     * nearest player in front of you within 8 blocks.
     */
    public static Player target(Minecraft mc) {
        if (mc.player == null || mc.level == null) return null;
        Player t = FightTracker.target();
        if (t != null && !t.isRemoved() && t.distanceTo(mc.player) < 12) return t;
        if (mc.crosshairPickEntity instanceof Player p && FightTracker.isRealPlayer(p)) return p;
        // The HUD asks several times a frame; the answer only changes when you turn or the game ticks.
        if (mc.player.tickCount == scanTick && mc.player.getYRot() == scanYaw && mc.player.getXRot() == scanPitch
                && mc.player == scanSelf && (scanBest == null || !scanBest.isRemoved())) return scanBest;
        Player best = null;
        double bestD = 64;
        for (Player p : mc.level.players()) {
            if (p == mc.player || p.isSpectator() || p.isInvisible() || !FightTracker.isRealPlayer(p)) continue;
            double d = p.distanceToSqr(mc.player);
            if (d >= bestD) continue;
            Aim a = aim(mc.player, p);
            if (a == null || Math.abs(a.yawOff()) > 60) continue;
            best = p;
            bestD = d;
        }
        scanTick = mc.player.tickCount;
        scanYaw = mc.player.getYRot();
        scanPitch = mc.player.getXRot();
        scanSelf = mc.player;
        scanBest = best;
        return best;
    }

    private static int scanTick = Integer.MIN_VALUE;
    private static float scanYaw, scanPitch;
    private static Player scanSelf, scanBest;
}
