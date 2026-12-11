package vantage.coach;

import vantage.data.FightRecord;
import vantage.data.Store;

import java.util.ArrayList;
import java.util.List;

/**
 * Your skill profile: a 0-100 score and a letter grade for each part of your game, worked out from your
 * saved fights (all of them, or one kit), plus how it has moved over your recent fights.
 */
public final class Profile {
    private Profile() {}

    public static final String[] SKILLS = {"Aim", "Spacing", "Combos", "Crits", "Knockback", "Trading", "First hits", "Wins"};
    public static final String[] HELP = {
            "Accuracy, plus how many of your hits land in the middle of their hitbox",
            "How close your hits are to 3 blocks, how many are 3-block hits, and how rarely you swing out of range",
            "Your best combo in each fight",
            "How many of your hits are crits",
            "Your jump reset timing, and not getting comboed",
            "Hits you land compared with hits you take",
            "How often you land the first hit of an exchange (fights from 1.3.2-beta.8 on)",
            "Fights won out of fights with a result"};

    /** A set of fights reduced to the sums the scores need. */
    public static final class Sums {
        public int fights, wins, losses, hits, swings, taken, crits, sprints, three, over, resetsOk, resetsTried;
        public int comboSum, firstWon, firstTotal, deflects, oppCrits;
        public double reachW, damage;
        public final int[] aim = new int[4], heat = new int[40], reachHist = new int[5];
        public final int[] angleHits = new int[3], angleSwings = new int[3];
        public final List<short[]> dots = new ArrayList<>();      // u*100, v*100, hit; newest fights first, up to 300

        public void add(FightRecord f) {
            fights++;
            if (f.result == FightRecord.WIN) wins++;
            if (f.result == FightRecord.LOSS) losses++;
            hits += f.hitsDealt;
            swings += f.swings;
            taken += f.taken;
            crits += f.crits;
            sprints += f.sprints;
            three += f.threeBlock;
            over += f.overReach;
            resetsOk += f.resetsOk;
            resetsTried += f.resetsTried;
            comboSum += f.bestCombo;
            firstWon += f.firstWon;
            firstTotal += f.firstTotal;
            deflects += f.deflects;
            oppCrits += f.oppCrits;
            reachW += f.reachAvg * f.hitsDealt;
            damage += f.damageTaken;
            if (f.aim != null) for (int i = 0; i < 4 && i < f.aim.length; i++) aim[i] += f.aim[i];
            if (f.heat != null) for (int i = 0; i < heat.length && i < f.heat.length; i++) heat[i] += f.heat[i];
            for (int i = 0; i < 3; i++) {
                if (f.angleHits != null && i < f.angleHits.length) angleHits[i] += f.angleHits[i];
                if (f.angleSwings != null && i < f.angleSwings.length) angleSwings[i] += f.angleSwings[i];
            }
            if (f.dots != null) for (int i = f.dots.length - 3; i >= 0 && dots.size() < 300; i -= 3) dots.add(new short[]{f.dots[i], f.dots[i + 1], f.dots[i + 2]});
            if (f.reachHist != null) for (int i = 0; i < reachHist.length && i < f.reachHist.length; i++) reachHist[i] += f.reachHist[i];
        }

        public double reach() { return hits == 0 ? 0 : reachW / hits; }

        /** Score per skill, 0..100, or -1 when there isn't enough to judge. */
        public int[] scores() {
            int[] s = new int[SKILLS.length];
            // aim: accuracy 40%..90% and centre hits up to 70%
            if (swings >= 5 && hits > 0) {
                double acc = hits / (double) swings, centre = aim[0] / (double) Math.max(1, aim[0] + aim[1] + aim[2] + aim[3]);
                s[0] = pct(lin(acc, 0.4, 0.9) * 0.65 + lin(centre, 0.15, 0.7) * 0.35);
            } else s[0] = -1;
            // spacing: reach near 2.9, 3-block share, few out-of-range swings
            if (hits >= 5) {
                double near = 1 - Math.min(1, Math.abs(reach() - 2.9) / 0.8);
                double tb = lin(three / (double) hits, 0, 0.4);
                double ok = 1 - lin(over / (double) Math.max(1, swings), 0, 0.2);
                s[1] = pct(near * 0.5 + tb * 0.3 + ok * 0.2);
            } else s[1] = -1;
            s[2] = fights == 0 ? -1 : pct(lin(comboSum / (double) fights, 1, 6));
            s[3] = hits < 5 ? -1 : pct(lin(crits / (double) hits, 0, 0.35));
            if (taken >= 5) {
                double timing = resetsTried == 0 ? 0 : resetsOk / (double) resetsTried;
                double tried = lin(resetsTried / (double) taken, 0, 0.6);
                s[4] = pct(timing * 0.6 + tried * 0.4);
            } else s[4] = -1;
            s[5] = hits + taken < 6 ? -1 : pct(lin(hits / (double) (hits + taken), 0.3, 0.7));
            s[6] = firstTotal < 4 ? -1 : pct(lin(firstWon / (double) firstTotal, 0.25, 0.75));
            s[7] = wins + losses < 2 ? -1 : pct(wins / (double) (wins + losses));
            return s;
        }

        /** The mean of the skills that have a score, or -1. */
        public int overall() { return Profile.overall(scores()); }
    }

    public static int overall(int[] s) {
        int sum = 0, n = 0;
        for (int v : s) if (v >= 0) { sum += v; n++; }
        return n == 0 ? -1 : Math.round(sum / (float) n);
    }

    public static String grade(int score) {
        if (score < 0) return "-";
        return score >= 90 ? "S" : score >= 80 ? "A" : score >= 65 ? "B" : score >= 50 ? "C" : score >= 35 ? "D" : "F";
    }

    /** PvP tiers, lowest first: the overall score in steps of 10 (0-9 LT5 ... 90-100 HT1). */
    public static final String[] TIERS = {"LT5", "HT5", "LT4", "HT4", "LT3", "HT3", "LT2", "HT2", "LT1", "HT1"};

    /** The overall score as a tier, like the tier lists: LT5 lowest, HT1 highest. Skills keep their letter grades. */
    public static String tier(int score) {
        if (score < 0) return "-";
        return TIERS[Math.max(0, Math.min(9, score / 10))];
    }

    private static double lin(double v, double lo, double hi) { return Math.max(0, Math.min(1, (v - lo) / (hi - lo))); }

    private static int pct(double v) { return (int) Math.round(Math.max(0, Math.min(1, v)) * 100); }

    /** Fights for a kit (null = all), newest first, as the store keeps them. */
    public static List<FightRecord> fights(CoachMode kit) {
        List<FightRecord> out = new ArrayList<>();
        for (FightRecord f : Store.fights()) {
            if (kit != null && !kit.name().equals(f.mode)) continue;
            out.add(f);
        }
        return out;
    }

    public static Sums sum(List<FightRecord> list, int from, int to) {
        Sums s = new Sums();
        for (int i = Math.max(0, from); i < Math.min(list.size(), to); i++) s.add(list.get(i));
        return s;
    }

    /** One fight's own overall score, for the progress chart. */
    public static int fightScore(FightRecord f) {
        Sums s = new Sums();
        s.add(f);
        int[] sc = s.scores();
        sc[7] = f.result == FightRecord.WIN ? 100 : f.result == FightRecord.LOSS ? 0 : -1;
        return overall(sc);
    }

    /** Store order: is the newest fight first? */
    public static boolean newestFirst() {
        List<FightRecord> all = Store.fights();
        return all.size() < 2 || all.get(0).start >= all.get(all.size() - 1).start;
    }

    /** Fights newest first, whatever order the store keeps. */
    public static List<FightRecord> recent(CoachMode kit) {
        List<FightRecord> l = fights(kit);
        if (!newestFirst()) java.util.Collections.reverse(l);
        return l;
    }

    /**
     * After a fight (before it's saved): the kit's overall grade over the last 10 fights including this one,
     * against the 10 before this one.
     */
    public static String afterFight(FightRecord r) {
        CoachMode kit = CoachMode.current();
        List<FightRecord> prev = recent(kit);
        List<FightRecord> now = new ArrayList<>();
        now.add(r);
        now.addAll(prev);
        int a = sum(now, 0, 10).overall(), b = sum(prev, 0, 10).overall();
        if (a < 0) return null;
        String change = b < 0 ? "" : a > b ? " (+" + (a - b) + ")" : a < b ? " (" + (a - b) + ")" : " (no change)";
        int[] sc = sum(now, 0, 10).scores();
        int lo = -1, hi = -1;
        for (int i = 0; i < sc.length - 1; i++) {
            if (sc[i] < 0) continue;
            if (lo < 0 || sc[i] < sc[lo]) lo = i;
            if (hi < 0 || sc[i] > sc[hi]) hi = i;
        }
        String tail = lo < 0 ? "" : " | best " + SKILLS[hi] + " " + grade(sc[hi]) + ", weakest " + SKILLS[lo] + " " + grade(sc[lo]);
        return kit.label + " profile: " + tier(a) + " (" + a + "/100)" + change + tail + ".";
    }
}
