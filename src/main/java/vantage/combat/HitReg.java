package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Hit registration statistics (Connection check page): did each hit you landed on your screen actually register on the server?
 *
 * Every hit on a player waits for the server's answer. Since 1.19.4 the server sends a damage event for
 * every hit it accepts, naming who dealt it, and Vantage reads that packet the moment it arrives off the
 * network (not at the next game tick). So:
 * <ul>
 *   <li>only damage <b>you</b> dealt confirms your hit: a teammate or another player hitting the same
 *       opponent no longer counts as your hit registering;</li>
 *   <li>the delay is measured to the millisecond, from the moment your attack was sent to the moment the
 *       server's answer arrived, instead of being rounded to the next 50 ms game tick;</li>
 *   <li>how long to wait before calling a hit a ghost hit follows the delays you actually measured, not the
 *       tab list ping (which the server only updates every few seconds);</li>
 *   <li>a hit counts as thrown "in cooldown" by where the opponent's half-second hit cooldown is on the
 *       server when your attack gets there, allowing for your measured delay, instead of by the hurt
 *       animation on your screen (which runs a ping late);</li>
 *   <li>(1.3.3) every hit waits for the server's answer, even one that looked like it was in the cooldown,
 *       so a hit the server takes is never missed; a hit with no answer is put down to the cooldown when any
 *       damage event shows the target was in it, and an answer that arrives after the wait (a server lag
 *       spike) still turns a ghost hit back into a registered one.</li>
 * </ul>
 * A server that sends no damage events (some old servers behind a version proxy) falls back to watching
 * the opponent's hurt animation, as before. Nothing is ever sent: this only reads what the server sent.
 */
public final class HitReg {
    /** Results passed to a hit's listener. */
    public static final int REG_OK = 1, REG_GHOST = 2, REG_COOLDOWN = 3;

    /** The server's hit cooldown: after being damaged, a player can't be damaged again for 10 ticks. */
    private static final long COOLDOWN_NS = 500_000_000L;

    /** Extra room for the server's 50 ms ticks and network jitter when judging its hit cooldown afterwards. */
    private static final long JITTER_NS = 60_000_000L;
    /** How long after a hit a late answer from the server can still turn a ghost hit back into a registered one. */
    private static final long LATE_MS = 3000;

    /**
     * A hit waiting for the server. {@code expectCooldown}: when it was thrown, the opponent looked to be in their
     * hit cooldown; it's still waited on, so if the server takes it after all it counts as registered.
     */
    private record Pending(long at, long sentNs, Player target, java.util.function.IntConsumer done, boolean expectCooldown) {}

    /** A damage event read off the network: on whom, caused by whom (-1: not said), and when it arrived. */
    private record Damage(int target, int source, long ns) {}

    private static final ArrayDeque<Pending> pending = new ArrayDeque<>();
    /** Hits already called ghost hits that a late damage event may still confirm (server lag spikes). */
    private static final ArrayDeque<Pending> late = new ArrayDeque<>();
    /** Of those, the ones counted as ghost hits (the rest were put down to the hit cooldown). */
    private static final java.util.Set<Pending> lateGhost = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** The last few damage events on each player, by anyone (arrival times, newest first). */
    private static final Map<Integer, long[]> history = new HashMap<>();
    private static final Map<Integer, Integer> prevHurt = new HashMap<>();
    /** Filled on the network thread, emptied each game tick. */
    private static final ConcurrentLinkedQueue<Damage> arrived = new ConcurrentLinkedQueue<>();
    private static final List<Damage> batch = new ArrayList<>();
    /** When each player was last damaged by anyone, as the damage event arrived (System.nanoTime). */
    private static final Map<Integer, Long> lastDamaged = new HashMap<>();
    /** Per tick: whether each waited-on target's hurt animation just started (fallback only). */
    private static final Map<Integer, Boolean> started = new HashMap<>();
    /** Has this connection sent any damage event? Until it has, hits are judged by the hurt animation. */
    private static volatile boolean serverSendsEvents;
    private static Object connection;

    /** Smoothed measured delay (ms), or -1 until the first hit is confirmed by a damage event. */
    private static double rtt = -1;

    // this fight
    public static int ok, fail, cooldown, miss;
    public static long delaySum;
    // this session
    public static int sOk, sFail, sCooldown, sMiss;
    public static long sDelaySum;
    public static int lastDelay = -1, sBest = -1;

    private HitReg() {}

    public static void resetFight() {
        ok = fail = cooldown = miss = 0;
        delaySum = 0;
    }

    public static void resetSession() {
        sOk = sFail = sCooldown = sMiss = 0;
        sDelaySum = 0;
        lastDelay = -1;
        sBest = -1;
        resetFight();
    }

    public static int delayAvg() { return ok == 0 ? 0 : (int) (delaySum / ok); }
    public static int sDelayAvg() { return sOk == 0 ? 0 : (int) (sDelaySum / sOk); }

    /** Whether hits are being confirmed from the server's damage events (precise), or from hurt animations. */
    public static boolean precise() { return serverSendsEvents; }

    /** Network thread: every packet the game receives passes here. Only damage events are kept. */
    public static void onPacket(Packet<?> p) {
        if (p instanceof ClientboundDamageEventPacket d) {
            serverSendsEvents = true;
            arrived.add(new Damage(d.entityId(), d.sourceCauseId(), System.nanoTime()));
        } else if (p instanceof BundlePacket<?> b) {
            for (Packet<?> sub : b.subPackets()) onPacket(sub);
        }
    }

    /** You hit a player on your screen. {@code done} hears REG_OK, REG_GHOST or REG_COOLDOWN (may be null). */
    public static void onHit(Player target, java.util.function.IntConsumer done) {
        long now = System.currentTimeMillis(), ns = System.nanoTime();
        // Looks like the server will still have them in their hit cooldown when this arrives. It's still
        // waited on: the guess can be off by a tick or a ping spike, and a hit the server takes is a hit.
        boolean expectCooldown = inCooldown(target, ns);
        pending.add(new Pending(now, ns, target, done, expectCooldown));
        prevHurt.putIfAbsent(target.getId(), target.hurtTime);
    }

    /**
     * Will the target still be in the server's hit cooldown when an attack sent now reaches it? The server
     * damaged them about half a delay before their damage event arrived here, and this attack reaches the
     * server about half a delay from now, so the time between the two on the server is the time since the
     * event arrived plus one whole delay.
     */
    /** Will the target still be in the server's hit cooldown when an attack sent now arrives? (Instant hits) */
    public static boolean willBeInCooldown(Player target, long ns) { return inCooldown(target, ns); }

    private static boolean inCooldown(Player target, long ns) {
        Long last = serverSendsEvents && rtt >= 0 ? lastDamaged.get(target.getId()) : null;
        // damage events that arrived since the last game tick haven't been sorted yet: look at them too,
        // otherwise a hit thrown in the same tick as the opponent got hit is judged on stale data
        if (serverSendsEvents && rtt >= 0) {
            for (Damage d : arrived) {
                if (d.target() == target.getId() && (last == null || d.ns() > last)) last = d.ns();
            }
        }
        if (last == null) return target.hurtTime > 0;   // no measurements yet: the hurt animation on screen
        return ns - last + (long) (rtt * 1_000_000L) < COOLDOWN_NS;
    }

    /**
     * Afterwards, with every damage event in: did this hit reach the server while the target was in their hit
     * cooldown from another hit (yours or anyone's)? Allows a tick of jitter either way, so a hit that just
     * missed the window is put down to the cooldown and not to the connection.
     */
    private static boolean wasInCooldown(Pending p, double delayMs) {
        long[] h = history.get(p.target().getId());
        if (h == null) return false;
        long arrive = p.sentNs() + (long) (delayMs * 1_000_000L);   // its arrival, on the same clock as the events
        for (long e : h) {
            if (e == 0) continue;
            long since = arrive - e;
            if (since > -JITTER_NS && since < COOLDOWN_NS + JITTER_NS) return true;
        }
        return false;
    }

    /** Your measured delay, or the tab list ping before any is measured (ms). */
    private static double delayMs(Minecraft mc) {
        if (rtt >= 0) return rtt;
        double base = 100;
        try {
            ClientPacketListener c = mc.getConnection();
            PlayerInfo me = c == null || mc.player == null ? null : c.getPlayerInfo(mc.player.getUUID());
            if (me != null) base = me.getLatency();
        } catch (Throwable ignored) {
        }
        return base;
    }

    /** A swing at a player that hit nothing. */
    public static void onMiss() {
        miss++;
        sMiss++;
    }

    /**
     * How long to wait for the server: two of your measured delays plus room for a slow server tick (two tab
     * list pings before any is measured), between 0.4 and 2 seconds. An answer that comes later than this
     * still turns the ghost hit back into a registered one, for a few seconds.
     */
    private static long timeout(Minecraft mc) {
        return Math.max(400, Math.min(2000, Math.round(2 * delayMs(mc)) + 250));
    }

    public static void tick(Minecraft mc) {
        // a new connection: forget what the last server did
        Object conn = mc.getConnection();
        if (conn != connection) {
            connection = conn;
            serverSendsEvents = false;
            rtt = -1;
            arrived.clear();
            lastDamaged.clear();
            history.clear();
            late.clear();
            lateGhost.clear();
            InstantHits.clear();
        }

        batch.clear();
        for (Damage d; (d = arrived.poll()) != null; ) batch.add(d);
        int me = mc.player == null ? Integer.MIN_VALUE : mc.player.getId();
        long nowNs = System.nanoTime();
        for (Damage d : batch) {
            lastDamaged.put(d.target(), d.ns());
            long[] h = history.computeIfAbsent(d.target(), k -> new long[4]);
            System.arraycopy(h, 0, h, 1, h.length - 1);
            h[0] = d.ns();
        }
        if (lastDamaged.size() > 256) {
            lastDamaged.values().removeIf(t -> nowNs - t > 5_000_000_000L);
            history.values().removeIf(h -> nowNs - h[0] > 5_000_000_000L);
        }
        long nowMs = System.currentTimeMillis();
        while (!late.isEmpty() && nowMs - late.peekFirst().at() > LATE_MS) lateGhost.remove(late.pollFirst());

        if (pending.isEmpty() && late.isEmpty()) {
            prevHurt.clear();
            return;
        }
        long now = System.currentTimeMillis();
        long timeout = -1;   // worked out only when a hit has waited long enough to need it

        if (serverSendsEvents) {
            // each damage event you caused confirms your oldest waiting hit on that player, sent before it arrived
            for (Damage d : batch) {
                if (d.source() != me && d.source() != -1) continue;   // someone else's damage
                Pending hit = take(pending, d);
                if (hit == null) {
                    // nothing waiting: the server took a hit already called a ghost hit, just late (lag spike)
                    hit = take(late, d);
                    if (hit == null) continue;
                    if (lateGhost.remove(hit)) {
                        if (fail > 0) fail--;
                        if (sFail > 0) sFail--;
                    } else {
                        if (cooldown > 0) cooldown--;
                        if (sCooldown > 0) sCooldown--;
                    }
                }
                confirm((int) Math.max(0, (d.ns() - hit.sentNs()) / 1_000_000L), hit.done());
            }
        } else {
            // fallback: a hurt animation started on a target we're waiting on
            started.clear();
            for (Pending p : pending) {
                int id = p.target().getId();
                if (started.containsKey(id)) continue;
                int cur = p.target().isRemoved() ? 0 : p.target().hurtTime;
                int prev = prevHurt.getOrDefault(id, 0);
                started.put(id, cur > prev);
                prevHurt.put(id, cur);
            }
            for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
                Pending p = it.next();
                if (Boolean.TRUE.equals(started.get(p.target().getId()))) {
                    started.put(p.target().getId(), false); // one answer confirms one hit, oldest first
                    it.remove();
                    confirm((int) (now - p.at()), p.done());
                }
            }
        }

        double delay = -1;
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (now - p.at() > 400 && now - p.at() > (timeout < 0 ? (timeout = timeout(mc)) : timeout)) {
                it.remove();
                if (delay < 0) delay = delayMs(mc);
                if (p.expectCooldown() || (serverSendsEvents && wasInCooldown(p, delay))) {
                    // the opponent's hit cooldown ate it, not the connection
                    cooldown++;
                    sCooldown++;
                    report(p.done(), REG_COOLDOWN);
                } else {
                    fail++;
                    sFail++;
                    report(p.done(), REG_GHOST);
                    if (serverSendsEvents) lateGhost.add(p);
                }
                if (serverSendsEvents) late.add(p);
            }
        }
        if (pending.isEmpty()) prevHurt.clear();
    }

    /** Removes and returns the oldest hit in {@code q} on the damaged player, sent before the event arrived. */
    private static Pending take(ArrayDeque<Pending> q, Damage d) {
        for (Iterator<Pending> it = q.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.target().getId() != d.target() || p.sentNs() > d.ns()) continue;
            it.remove();
            return p;
        }
        return null;
    }

    private static void confirm(int d, java.util.function.IntConsumer done) {
        ok++;
        sOk++;
        delaySum += d;
        sDelaySum += d;
        lastDelay = d;
        if (sBest < 0 || d < sBest) sBest = d;
        if (serverSendsEvents) rtt = rtt < 0 ? d : rtt * 0.8 + d * 0.2;
        report(done, REG_OK);
    }

    private static void report(java.util.function.IntConsumer done, int result) {
        if (done == null) return;
        try {
            done.accept(result);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("hit registration listener failed", t);
        }
    }

    public static String pct(int a, int b) { return b <= 0 ? "-" : Math.round(a * 100.0 / b) + "%"; }
}
