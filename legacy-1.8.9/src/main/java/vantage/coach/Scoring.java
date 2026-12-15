package vantage.coach;

import vantage.data.FightRecord;

/**
 * Turns one fight's numbers into a 0-100 score per skill. A skill is left out of a fight when the fight didn't
 * give it enough to go on (no rod thrown, no arrows shot, too few hits).
 */
public final class Scoring {
    private Scoring() {}

    public static void grade(FightRecord f) {
        GameMode mode = GameMode.byName(f.mode);
        f.skills.clear();
        for (Skill s : mode.skills) {
            Integer v = score(s, f, mode);
            if (v != null) f.skills.put(s.name(), v);
        }
    }

    static Integer score(Skill s, FightRecord f, GameMode mode) {
        int landed = f.landed;
        switch (s) {
            case AIM:
                if (f.attacksInRange + f.missedSwings < 5) return null;
                return pct(ramp(f.accuracy(), 0.35, 0.85));
            case SPACING: {
                if (f.reachCount < 3) return null;
                double reach = ramp(f.avgReach(), 2.0, 3.0);
                double first = f.exchanges < 2 ? reach : ramp((double) f.firstHits / f.exchanges, 0.3, 0.7);
                return pct(reach * 0.7 + first * 0.3);
            }
            case COMBOS:
                if (landed < 3) return null;
                return pct(ramp(f.bestCombo, 2, 8) * 0.5 + ramp((double) f.comboHits / landed, 0, 0.6) * 0.5);
            case CRITS:
                if (landed < 4) return null;
                return pct(ramp((double) f.crits / landed, 0, 0.35));
            case W_TAPS:
                if (landed < 4) return null;
                return pct(ramp((double) f.wTapHits / landed, 0.2, 0.8));
            case BLOCK_HITS:
                if (landed < 4) return null;
                return pct(ramp((double) f.blockHits / landed, 0, 0.5));
            case RESETS:
                if (f.taken < 3) return null;
                return pct(ramp((double) f.resets / f.taken, 0, 0.5));
            case DEFENCE:
                if (f.taken + landed < 5) return null;
                return pct(1 - ramp(f.longestTaken, 2, 8));
            case TRADING:
                if (f.taken + landed < 5) return null;
                return pct(ramp((double) landed / (landed + f.taken), 0.3, 0.7));
            case FIRST_HITS:
                if (f.exchanges < 3) return null;
                return pct(ramp((double) f.firstHits / f.exchanges, 0.25, 0.75));
            case CLICKING: {
                if (f.clicks < 10) return null;
                double c = f.avgCps;
                double v = c < 9 ? ramp(c, 4, 9) : c <= 14 ? 1 : 1 - ramp(c, 14, 22) * 0.3;
                return pct(v);
            }
            case RODDING:
                if (f.rodThrows < 2) return null;
                return pct(ramp((double) f.rodHits / f.rodThrows, 0.2, 0.7) * 0.6
                        + (f.rodHits == 0 ? 0 : ramp((double) f.rodFollowUps / f.rodHits, 0, 0.8)) * 0.4);
            case BOW:
                if (f.arrowsShot < 2) return null;
                return pct(ramp((double) f.arrowsHit / f.arrowsShot, 0.1, 0.6));
            case POTTING:
                if (f.potsThrown < 1) return null;
                return pct(ramp((double) f.potsLanded / f.potsThrown, 0.4, 1.0) * 0.6
                        + (1 - (double) f.potsWasted / f.potsThrown) * 0.4);
            case HEALS:
                if (f.heals < 1) return null;
                return pct(1 - (double) f.badHeals / f.heals);
            case BUILDING:
                if (f.blocksPlaced < 1) return null;
                return pct(Math.min(1, 0.4 + f.blocksPlaced * 0.06));
            default:
                return null;
        }
    }

    static double ramp(double v, double lo, double hi) {
        if (hi == lo) return v >= hi ? 1 : 0;
        double t = (v - lo) / (hi - lo);
        return t < 0 ? 0 : t > 1 ? 1 : t;
    }

    static int pct(double v) { return (int) Math.round(Math.max(0, Math.min(1, v)) * 100); }
}
