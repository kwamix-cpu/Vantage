package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vantage.replay.ReplayItems;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * How far your opponent reached on each hit they landed on you, corrected for both players' ping.
 *
 * Adapted from Recon's ReachTracker (MIT, Liba; see THIRD_PARTY_NOTICES.md). Every tick it keeps the
 * last 30 of your hitboxes and the opponent's eye positions. When a hit lands, it takes a window sized
 * by both pings, keeps following their eye for 6 more ticks, then lines their eye up 2-4 ticks after
 * the hit against your hitbox from about one ping ago and takes the closest distance, minus a small
 * allowance for how fast you were both moving. Samples are thrown away when either of you was just
 * launched (wind charge, a big knockback step), when either ping is too high to judge, or when their
 * position jumped (a teleport or a lag spike), so a measured number is one that can be trusted.
 */
public final class OppReach {
    /** A hit from further than this counts as long. Vanilla reach is 3; the rest covers measuring error. */
    public static final double LONG = 3.3;
    /** Pings above this can't be judged fairly. */
    public static final int MAX_PING = 280;

    private static final int HISTORY = 30, FUTURE = 6;
    /**
     * A move this big in one tick is a launch (wind charge, explosion, riptide), not walking or knockback.
     * Recon uses 0.8, but a sprint hit's knockback or a speed-boosted sprint jump already moves about
     * 0.9 in a tick, so in real fights almost every hit was thrown out. 1.5 still catches launches.
     */
    private static final double LAUNCH_STEP = 1.5;
    private static final int LAUNCH_QUIET = 20;

    /** Why a hit couldn't be judged (stored with the hit so the replay can say). */
    public static final int WHY_PING = 16, WHY_LAUNCH = 32, WHY_OTHER = 64;

    /** Called when a hit's reach is known: the event's index, the reach (-1 when not judged) and why not. */
    public interface Sink { void done(int event, double reach, int why); }

    private record Pending(long hitTick, int event, List<AABB> ourBoxes, List<Vec3> theirEyes, int why,
                           int hitIndex, int pingTicks) {}

    private static final ArrayDeque<AABB> ourBoxes = new ArrayDeque<>();
    private static final ArrayDeque<Vec3> theirEyes = new ArrayDeque<>();
    private static final List<Pending> pending = new ArrayList<>();
    private static UUID who;
    private static long tick;
    private static Vec3 lastMe, lastThem;
    private static long meLaunchedUntil = -1, themLaunchedUntil = -1;

    private OppReach() {}

    /** A new fight: forget the last opponent. */
    public static void reset() {
        ourBoxes.clear();
        theirEyes.clear();
        pending.clear();
        who = null;
        lastMe = lastThem = null;
        meLaunchedUntil = themLaunchedUntil = -1;
    }

    /** Tab-list ping in ms, or -1 when unknown. */
    public static int ping(UUID id) {
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        if (conn == null || id == null) return -1;
        PlayerInfo info = conn.getPlayerInfo(id);
        return info == null ? -1 : info.getLatency();
    }

    private static boolean windCharge(Player p) {
        String id = ReplayItems.mainHandId(p);
        return id != null && id.endsWith("wind_charge");
    }

    /** Ranged and explosive weapons don't have a melee reach to judge. */
    private static boolean melee(Player p) {
        String id = ReplayItems.mainHandId(p);
        if (id == null) return true;
        return !(id.endsWith("bow") || id.contains("trident") || id.contains("spear") || id.contains("crystal")
                || id.contains("wind_charge"));
    }

    /** Every client tick during a fight, before damage is checked. */
    public static void tick(LocalPlayer me, Player opp, Sink sink) {
        tick++;
        if (opp != null && !opp.getUUID().equals(who)) {
            theirEyes.clear();
            lastThem = null;
            themLaunchedUntil = -1;
            who = opp.getUUID();
        }
        Vec3 mp = me.position();
        if (windCharge(me) || lastMe != null && stepped(lastMe, mp)) meLaunchedUntil = tick + LAUNCH_QUIET;
        lastMe = mp;
        ourBoxes.addFirst(me.getBoundingBox());
        while (ourBoxes.size() > HISTORY) ourBoxes.removeLast();

        boolean oppHere = opp != null && !opp.isRemoved() && opp.distanceTo(me) <= 12.0F;
        if (oppHere) {
            Vec3 op = opp.position();
            if (windCharge(opp) || lastThem != null && stepped(lastThem, op)) themLaunchedUntil = tick + LAUNCH_QUIET;
            lastThem = op;
            theirEyes.addFirst(opp.getEyePosition());
            while (theirEyes.size() > HISTORY) theirEyes.removeLast();
        }

        Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (oppHere && tick > p.hitTick) p.theirEyes.add(opp.getEyePosition());
            if (tick - p.hitTick >= FUTURE) {
                it.remove();
                double r = finish(p);
                sink.done(p.event, r, r >= 0 ? 0 : p.why != 0 ? p.why : WHY_OTHER);
            }
        }
    }

    private static boolean stepped(Vec3 a, Vec3 b) {
        double d = a.distanceTo(b);
        return d > LAUNCH_STEP && d < 8.0;
    }

    /** Your opponent just hit you: start measuring. event is the hit's index in the recording. */
    public static void start(LocalPlayer me, Player attacker, int event) {
        if (attacker == null || event < 0) return;
        int ourPing = Math.max(0, ping(me.getUUID()));
        int theirPing = Math.max(0, ping(attacker.getUUID()));
        boolean tooLaggy = ourPing > MAX_PING || theirPing > MAX_PING;
        boolean launched = meLaunchedUntil > tick || themLaunchedUntil > tick;
        int why = tooLaggy ? WHY_PING : launched ? WHY_LAUNCH
                : !attacker.getUUID().equals(who) || theirEyes.size() < 3 || ourBoxes.size() < 3 || !melee(attacker) ? WHY_OTHER : 0;

        int totalPing = ourPing > 0 && theirPing > 0 ? ourPing + theirPing : 2 * MAX_PING;
        int window = Math.min(HISTORY, (int) Math.ceil(totalPing / 50.0) + 4);
        List<AABB> boxes = new ArrayList<>();
        boxes.add(me.getBoundingBox());
        for (AABB b : ourBoxes) {
            if (boxes.size() > window) break;
            boxes.add(b);
        }
        List<Vec3> eyes = new ArrayList<>();
        for (Vec3 v : theirEyes) {
            if (eyes.size() >= window) break;
            eyes.add(0, v);
        }
        int hitIndex = eyes.size();
        eyes.add(attacker.getEyePosition());
        int pingTicks = ourPing > 0 ? (int) Math.round(ourPing / 50.0) : -1;
        pending.add(new Pending(tick, event, boxes, eyes, why, hitIndex, pingTicks));
    }

    /** The fight is ending: finish every hit still being followed with what was seen so far. */
    public static void flush(Sink sink) {
        for (Pending p : pending) {
            double r = finish(p);
            sink.done(p.event, r, r >= 0 ? 0 : p.why != 0 ? p.why : WHY_OTHER);
        }
        pending.clear();
    }

    /** The reach of one hit, or -1 when it can't be judged. */
    private static double finish(Pending p) {
        if (p.why != 0) return -1;
        for (int i = 1; i < p.theirEyes.size(); i++) {
            if (p.theirEyes.get(i).distanceTo(p.theirEyes.get(i - 1)) > 1.5) return -1; // teleport or lag spike
        }
        if (p.pingTicks >= 0) {
            double aligned = Double.MAX_VALUE;
            for (int dt = 2; dt <= 4; dt++) {
                int ei = p.hitIndex + dt;
                if (ei >= p.theirEyes.size()) break;
                for (int back = Math.max(0, p.pingTicks - 1); back <= p.pingTicks + 1 && back < p.ourBoxes.size(); back++) {
                    aligned = Math.min(aligned, reachTo(p.theirEyes.get(ei), p.ourBoxes.get(back)));
                }
            }
            return aligned == Double.MAX_VALUE ? -1 : Math.max(0, aligned - motionMargin(p));
        }
        double best = Double.MAX_VALUE;
        for (Vec3 eye : p.theirEyes) {
            for (AABB box : p.ourBoxes) best = Math.min(best, reachTo(eye, box));
        }
        return best == Double.MAX_VALUE ? -1 : best;
    }

    private static double motionMargin(Pending p) {
        int h = p.hitIndex;
        if (h < 2 || p.ourBoxes.size() < 3) return 0;
        Vec3 vEye = p.theirEyes.get(h).subtract(p.theirEyes.get(h - 2)).scale(0.5);
        Vec3 vUs = p.ourBoxes.get(0).getCenter().subtract(p.ourBoxes.get(2).getCenter()).scale(0.5);
        return Math.min(0.4, vEye.subtract(vUs).length());
    }

    /** Distance from an eye to the closest point of a hitbox. */
    public static double reachTo(Vec3 eye, AABB box) {
        double x = Math.max(box.minX, Math.min(eye.x, box.maxX));
        double y = Math.max(box.minY, Math.min(eye.y, box.maxY));
        double z = Math.max(box.minZ, Math.min(eye.z, box.maxZ));
        return eye.distanceTo(new Vec3(x, y, z));
    }
}
