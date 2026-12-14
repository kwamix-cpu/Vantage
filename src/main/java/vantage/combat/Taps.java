package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/**
 * W-taps and S-taps after your hits (1.3.4-beta.1), for the Spacing skill.
 *
 * <p>Each hit you land opens a short window (until your next hit, their next hit on you, or 0.8 s). In it:
 * <ul>
 *   <li>a <b>W-tap</b> is letting go of W and pressing it again (sprint reset);</li>
 *   <li>an <b>S-tap</b> is pressing S (backing off, or holding S against a rush).</li>
 * </ul>
 * A tap is <b>on time</b> when it starts within 150 ms of the hit (a W-tap that also lasts no more than 300 ms,
 * so you're sprinting again for the next hit). A tap <b>kept the exchange</b> when they didn't hit you before
 * your next hit or the window ran out. A window is <b>crowded</b> when you let them get closer than 1.5 blocks:
 * you ran into them instead of spacing.
 */
public final class Taps {
    private Taps() {}

    private static final int WINDOW = 16;          // ticks (0.8 s)
    private static final int ON_TIME = 3;          // ticks (150 ms) from the hit to the start of the tap
    private static final int W_MAX = 6;            // ticks (300 ms): longest W release that is still a tap
    private static final double CROWDED = 1.5;     // blocks, eyes column to their hitbox edge

    /** This fight's counts. */
    public static int windows, taps, wTaps, sTaps, onTime, kept, crowded;

    // the open window
    private static boolean open;
    private static int age;
    private static boolean wReleased, wTapped, sTapped, tapOnTime;
    private static int wReleaseAt;
    private static double minGap;
    private static boolean prevW, prevS;

    public static void reset() {
        windows = taps = wTaps = sTaps = onTime = kept = crowded = 0;
        open = false;
    }

    /** You landed a hit: settle the last window (your hit ended it) and open a new one. */
    public static void onHit() {
        if (open) close(true);
        Minecraft mc = Minecraft.getInstance();
        open = true;
        age = 0;
        wTapped = sTapped = tapOnTime = false;
        minGap = Double.MAX_VALUE;
        boolean w = mc.options != null && mc.options.keyUp.isDown();
        boolean s = mc.options != null && mc.options.keyDown.isDown();
        // W already up at the hit counts as a release starting now; S already down is an S-tap from the start
        wReleased = !w;
        wReleaseAt = 0;
        if (s) { sTapped = true; tapOnTime = true; }
        prevW = w;
        prevS = s;
    }

    /** They hit you: the window ends without you keeping the exchange. */
    public static void onTaken() {
        if (open) close(false);
    }

    /** Every client tick during a fight. */
    public static void tick(Minecraft mc, Player opp) {
        if (!open || mc.player == null || mc.options == null) return;
        age++;
        boolean w = mc.options.keyUp.isDown(), s = mc.options.keyDown.isDown();
        if (prevW && !w && !wReleased) { wReleased = true; wReleaseAt = age; }
        if (!prevW && w && wReleased && !wTapped) {
            wTapped = true;
            int len = age - wReleaseAt;
            if (wReleaseAt <= ON_TIME && len <= W_MAX) tapOnTime = true;
        }
        if (!prevS && s && !sTapped) {
            sTapped = true;
            if (age <= ON_TIME) tapOnTime = true;
        }
        prevW = w;
        prevS = s;
        if (opp != null && !opp.isRemoved()) {
            double dx = opp.getX() - mc.player.getX(), dz = opp.getZ() - mc.player.getZ();
            minGap = Math.min(minGap, Math.max(0, Math.hypot(dx, dz) - opp.getBbWidth() / 2));
        }
        if (age >= WINDOW) close(true);
    }

    private static void close(boolean notHit) {
        open = false;
        windows++;
        if (minGap < CROWDED) crowded++;
        if (!wTapped && !sTapped) return;
        taps++;
        if (wTapped) wTaps++;
        if (sTapped) sTaps++;
        if (tapOnTime) onTime++;
        if (notHit) kept++;
    }

    /** The fight ended: the open window counts as kept. */
    public static void flush() {
        if (open) close(true);
    }
}
