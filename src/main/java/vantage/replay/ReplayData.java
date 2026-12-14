package vantage.replay;

import vantage.combat.HitReg;
import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the replay viewer's dashboard shows, worked out once from the saved fight: aim tracking over
 * time, clicks per second, an activity waveform and momentum strip for the timeline, the labelled event
 * markers, the fights before and after it against the same player (rounds), and a read of the opponent.
 * All of it comes from what was recorded; nothing is invented. A series the fight has no data for is empty.
 */
final class ReplayData {
    /** Your trail colour and theirs, everywhere in the viewer. */
    static final int YOU = 0xFF38D9F5, THEM = 0xFFB46CFF;

    record Marker(long at, String label, int color, int prio) {}

    /** One fight in this set against the same player. */
    record Round(FightRecord f, int number) {}

    final FightRecord f;
    /** On-target share per time bucket (0..1), or -1 where you weren't fighting. Empty without samples. */
    final float[] aim;
    /** Share of fighting ticks your crosshair was on them, 0..1, or -1. */
    final float aimAvg;
    /** Swings per second, second by second. */
    final int[] cps;
    final float cpsAvg;
    final int cpsPeak;
    /** Activity (movement and swings of both players) per bucket, 0..1, for the timeline's waveform. */
    final float[] wave;
    /** Who was landing hits, per bucket: 1 all you, -1 all them. */
    final float[] momentum;
    final List<Marker> markers = new ArrayList<>();
    final List<String> oppTags = new ArrayList<>();
    final List<Integer> oppTagColors = new ArrayList<>();
    final List<Round> rounds = new ArrayList<>();
    /** Downsampled top-down paths: you x, you z, them x, them z. */
    final float[][] path;

    ReplayData(FightRecord f) {
        this.f = f;
        int n = f.t == null ? 0 : f.t.length;
        long dur = Math.max(1, f.durationMs > 0 ? f.durationMs : n > 0 ? f.t[n - 1] : 1);

        // ---- aim tracking: was your look ray on their hitbox, each tick you were in range
        int buckets = (int) Math.max(8, Math.min(40, dur / 1000));
        float[] aimB = new float[buckets];
        int[] on = new int[buckets], all = new int[buckets];
        int onT = 0, allT = 0;
        if (n > 0 && f.pyaw != null && f.ppitch != null && f.py != null && f.oy != null) {
            for (int i = 0; i < n; i++) {
                boolean crouch = f.fl != null && i < f.fl.length && (f.fl[i] & Track.F_YOU_CROUCH) != 0;
                boolean oCrouch = f.fl != null && i < f.fl.length && (f.fl[i] & Track.F_OPP_CROUCH) != 0;
                double ex = f.px[i], ey = f.py[i] + (crouch ? 1.27 : 1.62), ez = f.pz[i];
                double h = oCrouch ? 1.5 : 1.8;
                double bx0 = f.ox[i] - 0.3, bx1 = f.ox[i] + 0.3, by0 = f.oy[i], by1 = f.oy[i] + h, bz0 = f.oz[i] - 0.3, bz1 = f.oz[i] + 0.3;
                double dx = Math.max(bx0 - ex, Math.max(0, ex - bx1)), dy = Math.max(by0 - ey, Math.max(0, ey - by1)), dz = Math.max(bz0 - ez, Math.max(0, ez - bz1));
                if (Math.sqrt(dx * dx + dy * dy + dz * dz) > 6) continue;
                double yaw = Math.toRadians(f.pyaw[i]), pitch = Math.toRadians(f.ppitch[i]);
                double vx = -Math.sin(yaw) * Math.cos(pitch), vy = -Math.sin(pitch), vz = Math.cos(yaw) * Math.cos(pitch);
                boolean hit = ray(ex, ey, ez, vx, vy, vz, bx0, by0, bz0, bx1, by1, bz1, 8);
                int b = (int) Math.min(buckets - 1, f.t[i] * buckets / dur);
                all[b]++;
                allT++;
                if (hit) { on[b]++; onT++; }
            }
        }
        for (int b = 0; b < buckets; b++) aimB[b] = all[b] < 3 ? -1 : on[b] / (float) all[b];
        aim = allT == 0 ? new float[0] : aimB;
        aimAvg = f.trackTicks > 0 ? f.trackOn / (float) f.trackTicks : allT == 0 ? -1 : onT / (float) allT;

        // ---- clicks per second, from the swing flags
        int secs = (int) Math.max(1, (dur + 999) / 1000);
        int[] c = new int[secs];
        int swings = 0;
        if (n > 0 && f.fl != null) {
            for (int i = 0; i < n && i < f.fl.length; i++) {
                if ((f.fl[i] & Track.F_YOU_SWING) == 0) continue;
                c[(int) Math.min(secs - 1, f.t[i] / 1000)]++;
                swings++;
            }
        }
        int peak = 0, active = 0;
        for (int v : c) { peak = Math.max(peak, v); if (v > 0) active++; }
        cps = swings == 0 ? new int[0] : c;
        cpsPeak = peak;
        cpsAvg = active == 0 ? 0 : swings / (float) active;

        // ---- activity waveform and momentum
        int wb = 160;
        float[] w = new float[wb];
        if (n > 1) {
            for (int i = 1; i < n; i++) {
                double dt = Math.max(1, f.t[i] - f.t[i - 1]);
                double sp = Math.hypot(f.px[i] - f.px[i - 1], f.pz[i] - f.pz[i - 1]) / dt * 1000
                        + Math.hypot(f.ox[i] - f.ox[i - 1], f.oz[i] - f.oz[i - 1]) / dt * 1000;
                if (sp > 20) sp = 20; // teleports and respawns
                int b = (int) Math.min(wb - 1, f.t[i] * wb / dur);
                w[b] += (float) sp;
                if (f.fl != null && i < f.fl.length) {
                    if ((f.fl[i] & Track.F_YOU_SWING) != 0) w[b] += 3;
                    if ((f.fl[i] & Track.F_OPP_SWING) != 0) w[b] += 3;
                    if ((f.fl[i] & (Track.F_YOU_HURT | Track.F_OPP_HURT)) != 0) w[b] += 6;
                }
            }
            float max = 0;
            for (float v : w) max = Math.max(max, v);
            if (max > 0) for (int i = 0; i < wb; i++) w[i] = (float) Math.sqrt(w[i] / max);
        }
        wave = w;
        float[] mo = new float[48];
        if (f.et != null && f.ek != null) {
            for (int b = 0; b < mo.length; b++) {
                double tc = (b + 0.5) * dur / mo.length;
                double s = 0;
                for (int i = 0; i < f.et.length && i < f.ek.length; i++) {
                    if (f.ek[i] != 0 && f.ek[i] != 1) continue;
                    double d = Math.abs(f.et[i] - tc);
                    if (d > 2500) continue;
                    double wgt = 1 - d / 2500;
                    s += f.ek[i] == 0 ? wgt : -wgt;
                }
                mo[b] = (float) Math.max(-1, Math.min(1, s / 2.5));
            }
        }
        momentum = mo;

        markers();
        opponent();
        rounds();
        path = paths(f, 90);
    }

    /** Ray against a box (slab test), within maxT blocks. */
    private static boolean ray(double ox, double oy, double oz, double dx, double dy, double dz,
                               double x0, double y0, double z0, double x1, double y1, double z1, double maxT) {
        double t0 = 0, t1 = maxT;
        double[] o = {ox, oy, oz}, d = {dx, dy, dz}, lo = {x0, y0, z0}, hi = {x1, y1, z1};
        for (int a = 0; a < 3; a++) {
            if (Math.abs(d[a]) < 1e-9) {
                if (o[a] < lo[a] || o[a] > hi[a]) return false;
                continue;
            }
            double ta = (lo[a] - o[a]) / d[a], tb = (hi[a] - o[a]) / d[a];
            if (ta > tb) { double t = ta; ta = tb; tb = t; }
            t0 = Math.max(t0, ta);
            t1 = Math.min(t1, tb);
            if (t0 > t1) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ markers

    private void markers() {
        if (f.et == null || f.ek == null) return;
        int run = 0, theirRun = 0;
        long runAt = 0;
        boolean lowShown = false;
        for (int i = 0; i < f.et.length && i < f.ek.length; i++) {
            int k = f.ek[i];
            long t = f.et[i];
            if (k == 0) {
                if (theirRun >= 3) markers.add(new Marker(runAt, "Comboed", 0xFFFF922B, 3));
                theirRun = 0;
                if (run == 0) runAt = t;
                run++;
                if (f.eg != null && i < f.eg.length && f.eg[i] == HitReg.REG_GHOST)
                    markers.add(new Marker(t, "Ghost hit", Replay3DScreen.GHOST, 2));
            } else if (k == 1) {
                if (run >= 3) markers.add(new Marker(runAt, run + "-hit combo", Theme.INFO, 3));
                run = 0;
                if (theirRun == 0) runAt = t;
                theirRun++;
                if (f.eq != null && i < f.eq.length && (f.eq[i] & Track.T_LONG) != 0)
                    markers.add(new Marker(t, "Long reach", Theme.BAD, 2));
            }
        }
        if (run >= 3) markers.add(new Marker(runAt, run + "-hit combo", Theme.INFO, 3));
        if (theirRun >= 3) markers.add(new Marker(runAt, "Comboed", 0xFFFF922B, 3));
        // low health: the first tick under 3 hearts in each dip
        if (f.ph != null && f.t != null) {
            for (int i = 0; i < f.ph.length && i < f.t.length; i++) {
                float hp = f.ph[i];
                if (hp < 0) continue;
                if (!lowShown && hp > 0 && hp <= 6) {
                    markers.add(new Marker(f.t[i], "Low HP", Theme.WARN, 4));
                    lowShown = true;
                } else if (hp > 10) lowShown = false;
            }
        }
        if (f.result == FightRecord.WIN) markers.add(new Marker(f.durationMs, "Kill", Theme.BAD, 5));
        else if (f.result == FightRecord.LOSS) markers.add(new Marker(f.durationMs, "Death", Theme.DIM, 5));
        markers.sort(java.util.Comparator.comparingLong(Marker::at));
    }

    // ------------------------------------------------------------------ opponent

    private void opponent() {
        int n = f.t == null ? 0 : f.t.length;
        double lat = 0, close = 0;
        int m = 0;
        for (int i = 1; i < n; i++) {
            double dx = f.px[i] - f.ox[i], dz = f.pz[i] - f.oz[i];
            double d = Math.hypot(dx, dz);
            if (d < 0.5 || d > 6) continue;
            double dt = (f.t[i] - f.t[i - 1]) / 1000.0;
            if (dt <= 0 || dt > 0.2) continue;
            double vx = (f.ox[i] - f.ox[i - 1]) / dt, vz = (f.oz[i] - f.oz[i - 1]) / dt;
            if (Math.hypot(vx, vz) > 15) continue;
            double ux = dx / d, uz = dz / d;           // them -> you
            close += vx * ux + vz * uz;               // toward you
            lat += Math.abs(vx * -uz + vz * ux);      // sideways
            m++;
        }
        if (m > 20) {
            lat /= m;
            close /= m;
            if (close > 1.2) tag("Aggressive", 0xFFFF922B);
            else if (close < -0.6) tag("Backs off", Theme.LABEL);
            if (lat > 2.6) tag("Heavy strafer", THEM);
            else if (lat > 1.4) tag("Strafer", THEM);
            else tag("Runs straight", Theme.LABEL);
        }
        if (f.oppResetChances >= 3) {
            int pct = Math.round(100f * f.oppJumpResets / f.oppResetChances);
            if (pct >= 50) tag("Jump resets " + pct + "%", Theme.GOOD);
        }
        if (f.oppCrits >= 3) tag(f.oppCrits + " crits", Theme.WARN);
        if (f.oppReachN > 0) tag("Reach avg " + Theme.fixed(f.oppReachAvg, 2) + "m", Theme.LABEL);
        if (f.oppLongHits > 0) tag(f.oppLongHits + (f.oppLongHits == 1 ? " long hit" : " long hits"), Theme.BAD);
    }

    private void tag(String s, int color) {
        oppTags.add(s);
        oppTagColors.add(color);
    }

    // ------------------------------------------------------------------ rounds

    private static String key(FightRecord f) {
        return f.opponentUuid != null && !f.opponentUuid.isBlank() ? f.opponentUuid : f.opponent.toLowerCase(java.util.Locale.ROOT);
    }

    /** This fight and the ones right before and after it against the same player (less than 20 minutes apart). */
    private void rounds() {
        String k = key(f);
        List<FightRecord> same = new ArrayList<>();
        for (FightRecord o : Store.fights()) if (o == f || key(o).equals(k)) same.add(o);
        if (!same.contains(f)) same.add(f);
        same.sort(java.util.Comparator.comparingLong(o -> o.start));
        int at = same.indexOf(f);
        int from = at, to = at;
        long gap = 20 * 60_000L;
        while (from > 0 && same.get(from).start - (same.get(from - 1).start + same.get(from - 1).durationMs) < gap) from--;
        while (to < same.size() - 1 && same.get(to + 1).start - (same.get(to).start + same.get(to).durationMs) < gap) to++;
        for (int i = from; i <= to; i++) rounds.add(new Round(same.get(i), i - from + 1));
    }

    // ------------------------------------------------------------------ paths and health

    /** Top-down paths of both fighters, n points each over the whole fight, or null. */
    static float[][] paths(FightRecord f, int n) {
        if (f.t == null || f.px == null || f.ox == null || f.t.length < 2) return null;
        int len = f.t.length;
        float[][] out = new float[4][n];
        for (int i = 0; i < n; i++) {
            int j = (int) ((long) i * (len - 1) / Math.max(1, n - 1));
            out[0][i] = f.px[j];
            out[1][i] = f.pz[j];
            out[2][i] = f.ox[j];
            out[3][i] = f.oz[j];
        }
        return out;
    }

    /** A fighter's health at time t (0..20), or -1 when this fight didn't record it. */
    static float hp(FightRecord f, boolean opp, double t) {
        float[] h = opp ? f.oh : f.ph;
        if (h == null || f.t == null || h.length != f.t.length) return -1;
        int lo = 0, hi = f.t.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (f.t[mid] <= t) lo = mid; else hi = mid - 1;
        }
        return h[lo];
    }

    /** Your health when the fight ended, or -1. */
    static float hpLeft(FightRecord f) {
        if (f.ph == null || f.ph.length == 0) return -1;
        for (int i = f.ph.length - 1; i >= 0; i--) if (f.ph[i] >= 0) return f.ph[i];
        return -1;
    }
}
