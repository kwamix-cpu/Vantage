package vantage.hud;

import vantage.combat.HitQuality;
import vantage.data.FightRecord;

import java.util.ArrayDeque;

/** What just happened, for the modules that react to it (hit indicator, reach, CPS, summary). */
public final class HudEvents {
    public static HitQuality lastTier;
    public static double lastReach;
    public static long lastHitAt;
    public static FightRecord summary;
    public static vantage.combat.JumpResets.Attempt lastReset;
    public static long lastResetAt;
    public static long summaryAt;
    private static final ArrayDeque<Long> CLICKS = new ArrayDeque<>();

    private HudEvents() {}

    public static void hit(HitQuality q, double reach) {
        lastTier = q;
        lastReach = reach;
        lastHitAt = System.currentTimeMillis();
    }

    public static void summary(FightRecord r) {
        summary = r;
        summaryAt = System.currentTimeMillis();
    }

    public static void reset(vantage.combat.JumpResets.Attempt a) {
        lastReset = a;
        lastResetAt = System.currentTimeMillis();
    }

    public static void click() {
        CLICKS.add(System.currentTimeMillis());
    }

    /** Attack clicks in the last second. */
    public static int cps() {
        long cut = System.currentTimeMillis() - 1000;
        while (!CLICKS.isEmpty() && CLICKS.peekFirst() < cut) CLICKS.pollFirst();
        return CLICKS.size();
    }
}
