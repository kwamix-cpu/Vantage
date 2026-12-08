package vantage.combat;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import vantage.config.Prefs;

/**
 * Jump reset detection, timed in milliseconds.
 *
 * A jump reset is jumping right as a hit lands, so the jump cancels part of the knockback. Each
 * attempt is scored by the gap between the hit and the jump (jump time minus hit time):
 * - OK: from the window start (5 ms by default) to the window end (80 ms by default), Combat settings
 * - LATE: after the window
 * - EARLY: before the window start, including jumps up to two ticks before the hit
 * Attempts are captured from 0 to 300 ms after the hit (and up to 200 ms before it); a jump further
 * away is not an attempt at all and is ignored.
 *
 * How the two events are found (the old tracker read both from movement and health, which is why it
 * was off):
 * - The jump comes from the real jumpFromGround call ({@link vantage.mixin.LivingEntityMixin}).
 *   Knockback lifts you off the ground too, so "left the ground and moved up" counted nearly every
 *   grounded hit as a jump, and therefore as a reset.
 * - The hit comes from the server's damage event, with its exact time and whether an entity caused it.
 *   Health dropping missed hits soaked by absorption, counted fall, fire and poison damage, and was
 *   only accurate to a tick. Without the event, a new hurt animation plus horizontal knockback is used.
 * Both times are taken on this client's clock, so ping delays both the same and cancels out.
 *
 * Detection approach adapted from Combat Tracker by builtdoor (used as a reference); written for Vantage.
 */
public final class JumpResets {
    public enum Result { OK, EARLY, LATE }

    public record Attempt(int deltaMs, Result result) {}

    /** A jump this many ticks before a hit (or in the same tick) is paired with it. */
    private static final int LOOKBACK_TICKS = 2;
    /** One exchange gives one result. */
    private static final int COOLDOWN_TICKS = 4;
    /** How long a hit waits for its jump: on the ground (7 ticks covers 300 ms), and in the air (you land first). */
    private static final int WINDOW_GROUND = 7, WINDOW_AIR = 10;
    /** Captured range: up to 300 ms after the hit, 200 ms before it. Further away it was just a jump. */
    public static final int MAX_LATE_MS = 300, MAX_EARLY_MS = 200;
    /** Horizontal speed after a hit that only knockback gives (fall, fire and poison give none). */
    private static final double KNOCKBACK_MIN = 0.065;

    // Set from the mixin
    private static volatile long jumpSignal, damageSignal;
    private static volatile boolean damageByEntity, damageHookWorks;

    private static long tick;
    private static long lastJumpTick = -1000, lastJumpNano;
    private static long lastResultTick = -1000;
    private static boolean open, hitGrounded;
    private static long hitTick, hitNano;
    private static long armedNano, armedUntil;
    private static boolean armedByEntity;
    private static int prevHurt;
    private static boolean prevGround = true;

    private JumpResets() {}

    public static void onJump(long nano) { jumpSignal = nano; }

    public static void onDamage(long nano, boolean byEntity) {
        damageByEntity = byEntity;
        damageSignal = nano;
        damageHookWorks = true;
    }

    /** Success window start and end in ms, from the Combat settings (start never after end). */
    public static int windowStartMs() { return Math.min(Prefs.Combat.RESET_START_MS.i(), windowMs()); }

    public static int windowMs() { return Prefs.Combat.RESET_WINDOW_MS.i(); }

    public static Result classify(int deltaMs) {
        if (deltaMs < windowStartMs()) return Result.EARLY;
        return deltaMs > windowMs() ? Result.LATE : Result.OK;
    }

    /** Once per client tick, at the end of it. Returns an attempt when one finished this tick. */
    public static Attempt tick(Player p) {
        tick++;
        if (p == null) {
            reset();
            return null;
        }

        long jn = jumpSignal;
        jumpSignal = 0;
        boolean jumped = jn != 0;
        if (jumped) {
            lastJumpTick = tick;
            lastJumpNano = jn;
        }

        long dn = damageSignal;
        damageSignal = 0;
        if (dn != 0) {
            armedNano = dn;
            armedUntil = tick + 1;   // knockback can be handled a tick after the damage event
            armedByEntity = damageByEntity;
        }

        Vec3 v = p.getDeltaMovement();
        double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
        int hurt = p.hurtTime;

        Attempt out = null;
        if (armedNano != 0) {
            if (armedByEntity || horiz > KNOCKBACK_MIN) {
                out = onHit(armedNano);
                armedNano = 0;
            } else if (tick > armedUntil) {
                armedNano = 0;       // no attacker and no knockback: fall, fire, poison...
            }
        } else if (!damageHookWorks && prevHurt == 0 && hurt > 0 && p.invulnerableTime > 0 && horiz > KNOCKBACK_MIN) {
            out = onHit(System.nanoTime());
        }

        if (open && tick - hitTick > (hitGrounded ? WINDOW_GROUND : WINDOW_AIR)) open = false;   // never jumped

        if (jumped && open && ready()) {
            open = false;
            Attempt a = score(lastJumpNano - hitNano);
            if (a != null) out = a;
        }

        prevHurt = hurt;
        prevGround = p.onGround();
        return out;
    }

    private static Attempt onHit(long hitAt) {
        long since = tick - lastJumpTick;
        if (since >= 0 && since <= LOOKBACK_TICKS && ready()) {
            // jumped in this tick or just before: score right away (negative = early)
            open = false;
            return score(lastJumpNano - hitAt);
        }
        if (open || ready()) {
            open = true;
            hitTick = tick;
            hitNano = hitAt;
            hitGrounded = prevGround;
        }
        return null;
    }

    private static boolean ready() { return tick - lastResultTick >= COOLDOWN_TICKS; }

    private static Attempt score(long nanos) {
        int ms = (int) Math.round(nanos / 1_000_000.0);
        if (ms > MAX_LATE_MS || ms < -MAX_EARLY_MS) return null;
        lastResultTick = tick;
        return new Attempt(ms, classify(ms));
    }

    private static void reset() {
        open = false;
        armedNano = 0;
        prevHurt = 0;
        prevGround = true;
        lastJumpTick = -1000;
        jumpSignal = 0;
        damageSignal = 0;
    }
}
