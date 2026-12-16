package vantage.combat;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps Vantage's own work out of the way of your attack packet (1.3.6-beta.25).
 *
 * Fabric's attack callback and the start of Minecraft.startAttack both run <em>before</em> vanilla sends the
 * attack to the server. Everything Vantage records about a hit (fight start, the 3D replay's world capture,
 * Coach, stats, HUD, hit sounds) used to run there, so the attack left a little later, most of all on the
 * opening hit of a fight, when a new fight and its replay capture begin. Now the work is queued while
 * startAttack runs and done right after it returns, when vanilla has already handed the attack to the network.
 *
 * Only Vantage's own bookkeeping moves. The attack itself, its timing within the tick, movement and knockback
 * are untouched and stay vanilla; what is read from your player before the attack (charge, sprint, crit) is
 * still read before it.
 */
public final class AttackQueue {
    private static final List<Runnable> QUEUE = new ArrayList<>();
    private static int depth;

    private AttackQueue() {}

    /** startAttack is starting (game thread). */
    public static void open() { depth++; }

    /** startAttack returned: the attack (if any) has been sent; do the queued work now. */
    public static void close() {
        if (depth > 0) depth--;
        if (depth == 0) drain();
    }

    /** Run now, or right after the attack has gone out if one is being made. */
    public static void later(Runnable r) {
        if (depth > 0) {
            QUEUE.add(r);
            return;
        }
        run(r);
    }

    /** Client tick: anything left (startAttack threw before returning) runs now. */
    public static void tick() {
        depth = 0;
        drain();
    }

    private static void drain() {
        if (QUEUE.isEmpty()) return;
        Runnable[] work = QUEUE.toArray(new Runnable[0]);
        QUEUE.clear();
        for (Runnable r : work) run(r);
    }

    private static void run(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("attack bookkeeping failed", t);
        }
    }
}
