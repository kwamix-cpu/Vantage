package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Hit registration statistics (Connection check page): did each hit you landed on your screen actually register on the server?
 *
 * Every hit on a player waits for the server's answer, which is the opponent's hurt animation starting
 * (the server sends it for every hit it accepts). Answered in time: registered, and the wait is the
 * real hit-registration delay. No answer: not registered (a "ghost hit"). Hits thrown while the opponent
 * was still in their hit cooldown (the half second after being hit, when nobody can damage them) are
 * counted on their own, because the server ignores those by design.
 */
public final class HitReg {
    /** Results passed to a hit's listener. */
    public static final int REG_OK = 1, REG_GHOST = 2, REG_COOLDOWN = 3;

    private record Pending(long at, Player target, java.util.function.IntConsumer done) {}

    private static final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private static final Map<Integer, Integer> prevHurt = new HashMap<>();
    /** Per tick: whether each waited-on target's hurt animation just started. Kept to avoid a new map every tick. */
    private static final Map<Integer, Boolean> started = new HashMap<>();

    // this fight
    public static int ok, fail, cooldown, miss;
    public static long delaySum;
    // this session
    public static int sOk, sFail, sCooldown, sMiss;
    public static long sDelaySum;
    public static int lastDelay = -1;

    private HitReg() {}

    public static void resetFight() {
        ok = fail = cooldown = miss = 0;
        delaySum = 0;
    }

    public static void resetSession() {
        sOk = sFail = sCooldown = sMiss = 0;
        sDelaySum = 0;
        lastDelay = -1;
        resetFight();
    }

    public static int delayAvg() { return ok == 0 ? 0 : (int) (delaySum / ok); }
    public static int sDelayAvg() { return sOk == 0 ? 0 : (int) (sDelaySum / sOk); }

    /** You hit a player on your screen. {@code done} hears REG_OK, REG_GHOST or REG_COOLDOWN (may be null). */
    public static void onHit(Player target, java.util.function.IntConsumer done) {
        long now = System.currentTimeMillis();
        if (target.hurtTime > 0) {
            // still in their hit cooldown from the last hit: the server ignores this one by design
            cooldown++;
            sCooldown++;
            report(done, REG_COOLDOWN);
            return;
        }
        pending.add(new Pending(now, target, done));
        prevHurt.putIfAbsent(target.getId(), target.hurtTime);
    }

    /** A swing at a player that hit nothing. */
    public static void onMiss() {
        miss++;
        sMiss++;
    }

    /** How long to wait for the server: two pings plus a little, between 0.3 and 1.5 seconds. */
    private static long timeout(Minecraft mc) {
        int ping = 100;
        try {
            ClientPacketListener c = mc.getConnection();
            PlayerInfo me = c == null || mc.player == null ? null : c.getPlayerInfo(mc.player.getUUID());
            if (me != null) ping = me.getLatency();
        } catch (Throwable ignored) {
        }
        return Math.max(300, Math.min(1500, 2L * ping + 200));
    }

    public static void tick(Minecraft mc) {
        if (pending.isEmpty()) {
            prevHurt.clear();
            return;
        }
        long now = System.currentTimeMillis();
        long timeout = -1;   // looked up (a tab list search) only when a hit has waited long enough to need it

        // the server answered: a hurt animation started on a target we're waiting on
        started.clear();
        for (Pending p : pending) {
            int id = p.target().getId();
            if (started.containsKey(id)) continue;
            int cur = p.target().isRemoved() ? 0 : p.target().hurtTime;
            int prev = prevHurt.getOrDefault(id, 0);
            started.put(id, cur > prev);
            prevHurt.put(id, cur);
        }
        Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (Boolean.TRUE.equals(started.get(p.target().getId()))) {
                started.put(p.target().getId(), false); // one answer confirms one hit, oldest first
                int d = (int) (now - p.at());
                ok++;
                sOk++;
                delaySum += d;
                sDelaySum += d;
                lastDelay = d;
                it.remove();
                report(p.done(), REG_OK);
            } else if (now - p.at() > 300 && now - p.at() > (timeout < 0 ? (timeout = timeout(mc)) : timeout)) {
                fail++;
                sFail++;
                it.remove();
                report(p.done(), REG_GHOST);
            }
        }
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
