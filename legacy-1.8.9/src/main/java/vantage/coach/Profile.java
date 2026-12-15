package vantage.coach;

import vantage.data.FightLog;
import vantage.data.FightRecord;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Your skill profile per Hypixel mode: each graded skill averaged over your last 20 fights in that mode (newer
 * fights count more), an overall score, and a skill tier from LT5 up to HT1.
 */
public final class Profile {
    public static final int WINDOW = 20;
    public static final int MIN_FIGHTS = 3;
    private static final String[] TIERS = {"LT5", "HT5", "LT4", "HT4", "LT3", "HT3", "LT2", "HT2", "LT1", "HT1"};
    private static final int[] TIER_AT = {0, 26, 36, 45, 54, 62, 70, 77, 84, 90};

    private static final Map<GameMode, Result> cache = new EnumMap<GameMode, Result>(GameMode.class);

    public static final class Result {
        public final GameMode mode;
        public final Map<Skill, Integer> skills = new EnumMap<Skill, Integer>(Skill.class);
        public int fights, wins, losses;
        public int overall = -1;

        Result(GameMode mode) { this.mode = mode; }

        public String tier() { return overall < 0 || fights < MIN_FIGHTS ? "Unranked" : tierFor(overall); }

        /** The graded skill with the lowest score, or null. */
        public Skill weakest() {
            Skill w = null;
            int lo = 101;
            for (Map.Entry<Skill, Integer> e : skills.entrySet()) if (e.getValue() < lo) { lo = e.getValue(); w = e.getKey(); }
            return w;
        }

        public Skill strongest() {
            Skill w = null;
            int hi = -1;
            for (Map.Entry<Skill, Integer> e : skills.entrySet()) if (e.getValue() > hi) { hi = e.getValue(); w = e.getKey(); }
            return w;
        }
    }

    private Profile() {}

    public static synchronized void invalidate() { cache.clear(); }

    public static synchronized Result of(GameMode mode) {
        Result r = cache.get(mode);
        if (r == null) { r = compute(mode); cache.put(mode, r); }
        return r;
    }

    public static String tierFor(int score) {
        String t = TIERS[0];
        for (int i = 0; i < TIERS.length; i++) if (score >= TIER_AT[i]) t = TIERS[i];
        return t;
    }

    /** Colour of a tier tag: HT1/LT1 gold down to tier 5 grey. */
    public static int tierColour(String tier) {
        if (tier == null || tier.length() < 3) return 0xFFAAAAAA;
        switch (tier.charAt(2)) {
            case '1': return 0xFFFFC53D;
            case '2': return 0xFFF0A6CA;
            case '3': return 0xFF8B5CF6;
            case '4': return 0xFF22D3EE;
            default: return 0xFF9AA5B4;
        }
    }

    private static Result compute(GameMode mode) {
        Result r = new Result(mode);
        List<FightRecord> all = FightLog.all();
        double[] sum = new double[Skill.values().length];
        double[] wsum = new double[Skill.values().length];
        int used = 0;
        for (FightRecord f : all) {
            if (!mode.name().equals(f.mode)) continue;
            if ("WIN".equals(f.result)) r.wins++;
            else if ("LOSS".equals(f.result)) r.losses++;
            if (used >= WINDOW) { r.fights++; continue; }
            double w = 1.0 - 0.5 * used / WINDOW;  // newest 1.0, oldest 0.5
            for (Map.Entry<String, Integer> e : f.skills.entrySet()) {
                Skill s;
                try { s = Skill.valueOf(e.getKey()); } catch (IllegalArgumentException ex) { continue; }
                if (!mode.grades(s)) continue;
                sum[s.ordinal()] += e.getValue() * w;
                wsum[s.ordinal()] += w;
            }
            used++;
            r.fights++;
        }
        int total = 0, n = 0;
        for (Skill s : mode.skills) {
            if (wsum[s.ordinal()] <= 0) continue;
            int v = (int) Math.round(sum[s.ordinal()] / wsum[s.ordinal()]);
            r.skills.put(s, v);
            total += v;
            n++;
        }
        r.overall = n == 0 ? -1 : Math.round((float) total / n);
        return r;
    }
}
