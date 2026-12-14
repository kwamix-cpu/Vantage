package vantage.share;

import vantage.data.FightRecord;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.Deflater;

/**
 * Packs a fight, or your overall stats, into the part of a link after the '#'.
 *
 * Browsers never send that part to a server, so the stats page can be a plain static page (GitHub
 * Pages) that reads the numbers out of its own address: nothing is uploaded, there is no account,
 * and an old link keeps working as long as the page exists.
 *
 * A link has to fit in a chat message (Discord allows 2000 characters), so: whole numbers only
 * (reach in hundredths, positions in quarter blocks), times stored as gaps, small numbers stored in
 * one byte (varints), then deflated and written as base64url. The headline stats are always exact;
 * when the link would be too long, the replay path and then the event list are thinned until it fits,
 * and the page says so.
 *
 * Layout (version 2; 1 had no window start): version, kind (1 fight, 2 stats), then the fields in the order written below.
 * The page decodes by version, so a new layout must bump VERSION and the page must keep reading 1.
 * Plain Java only (no game classes), so it can be tested on its own.
 */
public final class ShareCodec {
    public static final int VERSION = 3;   // 2: adds the success window start after its end; 3: hit dots and hitbox angles at the end
    public static final int KIND_FIGHT = 1, KIND_STATS = 2;
    /** Leaves room for a few words around the link in one Discord message. */
    public static final int MAX_LINK = 1900;

    private ShareCodec() {}

    // ------------------------------------------------------------------ links

    /** The link for one fight, or null when no page address is set. */
    public static String fightLink(String base, String you, FightRecord r, int windowStartMs, int windowMs) {
        String b = normalise(base);
        if (b == null) return null;
        int budget = MAX_LINK - b.length() - 1;
        int pathMax = r.hasReplay() ? Math.min(r.t.length, 400) : 0;
        int evMax = r.et == null ? 0 : r.et.length;
        String best = encodeFight(you, r, windowStartMs, windowMs, pathMax, evMax);
        if (best.length() > budget) {
            // fewest cuts first: thin the path (binary search on point count), then the events
            int lo = 0, hi = pathMax;
            best = encodeFight(you, r, windowStartMs, windowMs, 0, evMax);
            while (lo < hi) {
                int mid = (lo + hi + 1) / 2;
                String s = encodeFight(you, r, windowStartMs, windowMs, mid, evMax);
                if (s.length() <= budget) { lo = mid; best = s; } else hi = mid - 1;
            }
            if (best.length() > budget) {
                int elo = 0, ehi = evMax;
                best = encodeFight(you, r, windowStartMs, windowMs, 0, 0);
                while (elo < ehi) {
                    int mid = (elo + ehi + 1) / 2;
                    String s = encodeFight(you, r, windowStartMs, windowMs, 0, mid);
                    if (s.length() <= budget) { elo = mid; best = s; } else ehi = mid - 1;
                }
            }
        }
        return b + "#" + best;
    }

    /** The link for your overall stats over the given fights (newest first). */
    public static String statsLink(String base, String you, List<FightRecord> fights, String scope, int windowStartMs, int windowMs) {
        String b = normalise(base);
        if (b == null) return null;
        int budget = MAX_LINK - b.length() - 1;
        int max = Math.min(fights.size(), 60);
        int lo = 0, hi = max;
        String best = encodeStats(you, fights, scope, windowStartMs, windowMs, 0);
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            String s = encodeStats(you, fights, scope, windowStartMs, windowMs, mid);
            if (s.length() <= budget) { lo = mid; best = s; } else hi = mid - 1;
        }
        return b + "#" + best;
    }

    /** "user.github.io/repo" or a full URL, with exactly one trailing slash; null if unusable. */
    public static String normalise(String base) {
        if (base == null) return null;
        String b = base.trim();
        if (b.isEmpty()) return null;
        int hash = b.indexOf('#');
        if (hash >= 0) b = b.substring(0, hash);
        if (!b.startsWith("http://") && !b.startsWith("https://")) b = "https://" + b;
        if (b.endsWith("index.html")) b = b.substring(0, b.length() - "index.html".length());
        if (!b.endsWith("/")) b += "/";
        return b;
    }

    // ------------------------------------------------------------------ fight

    static String encodeFight(String you, FightRecord r, int windowStartMs, int windowMs, int pathPoints, int maxEvents) {
        Out o = new Out();
        o.u(VERSION);
        o.u(KIND_FIGHT);
        o.str(you);
        o.str(r.opponent);
        o.u(r.start / 1000);
        o.u(r.durationMs);
        o.u(r.result);
        o.u(r.hitsDealt); o.u(r.swings); o.u(r.misses); o.u(r.crits); o.u(r.sprints); o.u(r.threeBlock); o.u(r.taken);
        o.u(r.bestCombo); o.u(r.bestStreak);
        o.u(Math.round(r.reachAvg * 100)); o.u(Math.round(r.reachMax * 100));
        o.u(Math.round(r.damageTaken * 10));
        o.u(Math.round(r.missReachAvg * 100)); o.u(Math.round(r.missReachMax * 100)); o.u(r.overReach);
        o.u(r.resetsOk); o.u(r.resetsTried); o.u(windowMs); o.u(windowStartMs);
        o.u(r.intervalAvg);
        int[] aim = r.aim == null ? new int[4] : r.aim;
        for (int i = 0; i < 4; i++) o.u(i < aim.length ? aim[i] : 0);
        o.u(r.regOk); o.u(r.regFail); o.u(r.regCooldown); o.u(r.regDelay);

        // jump reset timings, ms (signed)
        int[] rm = r.resetMs == null ? new int[0] : r.resetMs;
        o.u(rm.length);
        for (int v : rm) o.s(v);

        // events: gap in 10 ms steps, kind; hits and misses carry tier / reach, resets their timing
        int ne = r.et == null || r.ek == null ? 0 : Math.min(r.et.length, maxEvents);
        o.u(ne);
        o.u(r.et == null ? 0 : r.et.length);   // how many there were, so the page can say when some were cut
        int prev = 0;
        for (int i = 0; i < ne; i++) {
            int t = Math.max(0, r.et[i] / 10);
            o.u(Math.max(0, t - prev));
            prev = Math.max(prev, t);
            int k = r.ek[i];
            o.u(k);
            if (k == 0) {
                o.u(r.eq == null ? 5 : r.eq[i]);
                o.u(r.er == null ? 0 : Math.round(r.er[i] * 100));
            } else if (k == 2) {
                o.u(r.er == null ? 0 : Math.round(r.er[i] * 100));
            } else if (k == 3 || k == 4) {
                o.s(r.er == null ? 0 : Math.round(r.er[i]));
            }
        }

        // top-down path: no longer sent (the page dropped its top-down replay in 1.3), which keeps links
        // short. The count stays in the format as 0, so older pages still read new links.
        int n = 0;
        o.u(n);
        if (n > 0) {
            int[] idx = spread(r.t.length, n);
            o.u(r.t[r.t.length - 1] / 10);   // total length, 10 ms steps
            int ptx = 0, ptz = 0, pox = 0, poz = 0, pt = 0;
            for (int i : idx) {
                int t = r.t[i] / 10, x = q(r.px[i]), z = q(r.pz[i]), x2 = q(r.ox[i]), z2 = q(r.oz[i]);
                o.u(Math.max(0, t - pt)); pt = Math.max(pt, t);
                o.s(x - ptx); o.s(z - ptz); o.s(x2 - pox); o.s(z2 - poz);
                ptx = x; ptz = z; pox = x2; poz = z2;
            }
        }
        dotsAndAngles(o, r.dots == null ? new short[0] : r.dots, r.angleHits, r.angleSwings, 120);
        return o.finish();
    }

    private static int q(float v) { return Math.round(v * 4); }

    /** Version 3: swing dots (u, v in fiftieths, hit) and hits / swings for flat, angled and corner views. */
    private static void dotsAndAngles(Out o, short[] dots, int[] ah, int[] as, int max) {
        int n = Math.min(dots.length / 3, max), skip = dots.length / 3 - n;
        o.u(n);
        for (int k = 0; k < n; k++) {
            int i = (skip + k) * 3;                    // the newest swings
            o.s(Math.round(dots[i] / 2f));
            o.s(Math.round(dots[i + 1] / 2f));
            o.u(dots[i + 2]);
        }
        for (int i = 0; i < 3; i++) o.u(ah != null && i < ah.length ? ah[i] : 0);
        for (int i = 0; i < 3; i++) o.u(as != null && i < as.length ? as[i] : 0);
    }

    private static int[] spread(int len, int n) {
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = (int) Math.round(i * (len - 1) / (double) (n - 1));
        return out;
    }

    // ------------------------------------------------------------------ overall stats

    static String encodeStats(String you, List<FightRecord> fights, String scope, int windowStartMs, int windowMs, int listed) {
        Out o = new Out();
        o.u(VERSION);
        o.u(KIND_STATS);
        o.str(you);
        o.str(scope);
        o.u(System.currentTimeMillis() / 1000);
        int w = 0, l = 0, e = 0, hits = 0, swings = 0, crits = 0, sprints = 0, three = 0, taken = 0;
        int rOk = 0, rTried = 0, regOk = 0, regFail = 0, bestCombo = 0, ivN = 0;
        long ivSum = 0, durSum = 0;
        double reachSum = 0, reachMax = 0;
        int[] aim = new int[4];
        List<Integer> resets = new ArrayList<>();
        for (FightRecord f : fights) {
            if (f.result == FightRecord.WIN) w++; else if (f.result == FightRecord.LOSS) l++; else e++;
            hits += f.hitsDealt; swings += f.swings; crits += f.crits; sprints += f.sprints; three += f.threeBlock;
            taken += f.taken; rOk += f.resetsOk; rTried += f.resetsTried; regOk += f.regOk; regFail += f.regFail;
            bestCombo = Math.max(bestCombo, f.bestCombo);
            reachSum += f.reachAvg * f.hitsDealt;
            reachMax = Math.max(reachMax, f.reachMax);
            if (f.intervalAvg > 0) { ivSum += f.intervalAvg; ivN++; }
            durSum += f.durationMs;
            if (f.aim != null) for (int i = 0; i < 4 && i < f.aim.length; i++) aim[i] += f.aim[i];
            if (f.resetMs != null && resets.size() < 300) for (int v : f.resetMs) if (resets.size() < 300) resets.add(v);
        }
        o.u(fights.size()); o.u(w); o.u(l); o.u(e);
        o.u(hits); o.u(swings); o.u(crits); o.u(sprints); o.u(three); o.u(taken);
        o.u(rOk); o.u(rTried); o.u(windowMs); o.u(windowStartMs); o.u(regOk); o.u(regFail);
        o.u(bestCombo);
        o.u(hits == 0 ? 0 : Math.round(reachSum / hits * 100));
        o.u(Math.round(reachMax * 100));
        o.u(ivN == 0 ? 0 : ivSum / ivN);
        o.u(durSum / 1000);
        for (int a : aim) o.u(a);
        o.u(resets.size());
        for (int v : resets) o.s(v);
        // version 3 sits after the list, so stats keep the version 2 order up to here

        // the newest fights, one line each
        int n = Math.min(listed, fights.size());
        o.u(n);
        long prevStart = 0;
        for (int i = 0; i < n; i++) {
            FightRecord f = fights.get(i);
            o.str(f.opponent);
            long s = f.start / 1000;
            o.s(i == 0 ? s : s - prevStart);
            prevStart = s;
            o.u(f.result);
            o.u(f.hitsDealt); o.u(f.swings); o.u(f.taken);
            o.u(Math.round(f.reachAvg * 100));
            o.u(f.bestCombo);
            o.u(f.resetsOk); o.u(f.resetsTried);
            o.u(f.durationMs / 100);
        }
        // hit dots from the newest fights, and accuracy by hitbox angle over all of them
        java.util.List<Short> all = new ArrayList<>();
        int[] ah = new int[3], as = new int[3];
        for (FightRecord f : fights) {
            if (f.dots != null) for (int i = 0; i + 2 < f.dots.length && all.size() < 300; i += 3) { all.add(f.dots[i]); all.add(f.dots[i + 1]); all.add(f.dots[i + 2]); }
            for (int i = 0; i < 3; i++) {
                if (f.angleHits != null && i < f.angleHits.length) ah[i] += f.angleHits[i];
                if (f.angleSwings != null && i < f.angleSwings.length) as[i] += f.angleSwings[i];
            }
        }
        short[] d = new short[all.size()];
        for (int i = 0; i < d.length; i++) d[i] = all.get(i);
        dotsAndAngles(o, d, ah, as, 100);
        return o.finish();
    }

    // ------------------------------------------------------------------ bytes

    /** Unsigned LEB128 varints, zigzag for signed, UTF-8 strings with a length; deflate; base64url. */
    static final class Out {
        private final ByteArrayOutputStream b = new ByteArrayOutputStream();

        void u(long v) {
            if (v < 0) v = 0;
            while ((v & ~0x7FL) != 0) {
                b.write((int) ((v & 0x7F) | 0x80));
                v >>>= 7;
            }
            b.write((int) v);
        }

        void s(long v) { u((v << 1) ^ (v >> 63)); }

        void str(String text) {
            byte[] d = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
            int len = Math.min(d.length, 64);
            u(len);
            b.write(d, 0, len);
        }

        String finish() {
            byte[] raw = b.toByteArray();
            Deflater def = new Deflater(Deflater.BEST_COMPRESSION, true);
            def.setInput(raw);
            def.finish();
            ByteArrayOutputStream z = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            while (!def.finished()) z.write(buf, 0, def.deflate(buf));
            def.end();
            return Base64.getUrlEncoder().withoutPadding().encodeToString(z.toByteArray());
        }
    }
}
