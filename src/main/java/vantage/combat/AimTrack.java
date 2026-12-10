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

    public static synchronized void add(Dot d) {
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

    public static synchronized void clear() { head = count = 0; }

    /** Where the player's look ray crosses the target's silhouette, and the angles around it. */
    public static Aim aim(Player self, Entity target) {
        double yaw = Math.toRadians(self.getYRot()), pitch = Math.toRadians(self.getXRot());
        double dx = -Math.sin(yaw) * Math.cos(pitch), dy = -Math.sin(pitch), dz = Math.cos(yaw) * Math.cos(pitch);
        double ox = self.getX(), oy = self.getEyeY(), oz = self.getZ();
        double cx = target.getX(), cz = target.getZ(), minY = target.getY(), h = Math.max(1e-6, target.getBbHeight());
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
        float yawOff = (float) wrap(centreYaw - self.getYRot());
        double cy = minY + h / 2 - oy;
        float centrePitch = (float) -Math.toDegrees(Math.atan2(cy, len));
        float pitchOff = centrePitch - self.getXRot();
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
        if (mc.crosshairPickEntity instanceof Player p && p != mc.player) return p;
        Player best = null;
        double bestD = 64;
        for (Player p : mc.level.players()) {
            if (p == mc.player || p.isSpectator() || p.isInvisible()) continue;
            double d = p.distanceToSqr(mc.player);
            if (d >= bestD) continue;
            Aim a = aim(mc.player, p);
            if (a == null || Math.abs(a.yawOff()) > 60) continue;
            best = p;
            bestD = d;
        }
        return best;
    }
}
