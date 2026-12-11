package vantage.coach;

import vantage.data.FightRecord;
import vantage.data.Store;

import java.util.ArrayList;
import java.util.List;

/**
 * Your skill profile: a 0-100 score and a PvP tier (LT5 to HT1) for each part of your game, worked out from your
 * saved fights (all of them, or one kit), plus how it has moved over your recent fights.
 */
public final class Profile {
    private Profile() {}

    /** Skill indexes. Wins stays last: the best/weakest picks skip it. */
    public static final int AIM = 0, SPACING = 1, REACH = 2, COMBOS = 3, CRITS = 4, SPRINT = 5, KNOCKBACK = 6, RESETS = 7,
            TRADING = 8, DEFENCE = 9, FIRST = 10, GAMESENSE = 11, DISABLES = 12, UTILITY = 13, HEALS = 14, WINS = 15;
    public static final String[] SKILLS = {"Aim", "Spacing", "Reach", "Combos", "Crits", "Sprint hits", "Knockback", "Jump resets",
            "Trading", "Defence", "First hits", "Gamesense", "Disables", "Utility", "Heals", "Wins"};
    public static final String[] HELP = {
            "Accuracy, plus how many of your hits land in the middle of their hitbox",
            "How close your hits are to 3 blocks, how many are 3-block hits, and how rarely you swing out of range",
            "How far your hits land: further (up to 3 blocks) means you hit first",
            "Your best combo in each fight",
            "How many of your hits are crits",
            "How many of your hits are sprint hits (w-taps between hits)",
            "Not getting comboed: their longest run of hits on you, and how often you deflect",
            "How often you jump reset when hit, and how many are on time",
            "Hits you land compared with hits you take",
            "Health lost per fight, and how many of their hits are crits",
            "How often you land the first hit of an exchange (fights from 1.3.2-beta.8 on)",
            "Fight IQ: not swinging on autopilot or out of range, deflecting, winning first hits, following up disables, healing with space, and following the coach's tips",
            "Shield play: disabling their shield instead of swinging into it, following each disable up (sword crit, stun web, lava), and a fast axe-to-sword swap (1.3.3-beta.8 on)",
            "Webs, lava and water: landing them on the opponent, placing from 4 blocks instead of inside their reach, stun webs and drains (1.3.3-beta.8 on)",
            "Golden apples and heads: never eating while being hit or in their face, not wasting gaps above 9 hearts, and pre-gapping (1.3.3-beta.8 on)",
            "Fights won out of fights with a result"};

    /** The shield, utility and heal skills only show for kits that use them. */
    public static boolean applies(int skill, CoachMode kit) {
        if (kit == null) return true;
        return switch (skill) {
            case DISABLES -> kit.has(CoachMode.Flag.SHIELD);
            case UTILITY -> kit.has(CoachMode.Flag.UTIL);
            case HEALS -> kit.has(CoachMode.Flag.GAP);
            default -> true;
        };
    }

    /** The skill indexes shown for a kit, in order. */
    public static int[] visible(CoachMode kit) {
        int n = 0;
        int[] out = new int[SKILLS.length];
        for (int i = 0; i < SKILLS.length; i++) if (applies(i, kit)) out[n++] = i;
        return java.util.Arrays.copyOf(out, n);
    }

    /** A set of fights reduced to the sums the scores need. */
    public static final class Sums {
        public int fights, wins, losses, hits, swings, taken, crits, sprints, three, over, resetsOk, resetsTried;
        public int comboSum, firstWon, firstTotal, deflects, oppCrits, autopilot, tipsFollowed, tipsIgnored;
        public int oppComboSum, oppComboFights, regOk, regFail, intervalSum, intervalFights;
        public long durationMs;
        public int misses, oppReachN, oppLongHits, oppJumpResets, oppResetChances, regDelaySum, regDelayN, regCooldown;
        public int resetMsSum, resetMsN, streakSum, minHpN;
        // 1.3.3-beta.8: shield, utility and heals
        public int disables, disableChances, swordIntoShield, disableFollow, swapMsSum, swapN, delayPunish, shieldLost;
        public int utilPlaced, utilLanded, utilPunished, stunWebs, drains, badWater;
        public int heals, healsHit, healsWasted, healsInFace, preGap, preGapChances;
        public double missReachW, oppReachW, reachMaxBest, minHpSum;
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
            autopilot += f.autopilot;
            tipsFollowed += f.tipsFollowed;
            tipsIgnored += f.tipsIgnored;
            regOk += f.regOk;
            regFail += f.regFail;
            durationMs += f.durationMs;
            misses += f.misses;
            missReachW += f.missReachAvg * f.misses;
            oppReachN += f.oppReachN;
            oppReachW += f.oppReachAvg * f.oppReachN;
            oppLongHits += f.oppLongHits;
            oppJumpResets += f.oppJumpResets;
            oppResetChances += f.oppResetChances;
            regCooldown += f.regCooldown;
            if (f.regOk > 0 && f.regDelay > 0) { regDelaySum += f.regDelay * f.regOk; regDelayN += f.regOk; }
            if (f.resetMs != null) for (int ms : f.resetMs) { resetMsSum += Math.abs(ms); resetMsN++; }
            streakSum += f.bestStreak;
            reachMaxBest = Math.max(reachMaxBest, f.reachMax);
            if (f.minHp >= 0) { minHpSum += f.minHp; minHpN++; }
            if (f.intervalAvg > 0) { intervalSum += f.intervalAvg; intervalFights++; }
            if (f.ek != null && f.ek.length > 0) {
                // their longest run of hits on you without one of yours in between
                int run = 0, best = 0;
                for (byte k : f.ek) {
                    if (k == 1) best = Math.max(best, ++run);
                    else if (k == 0) run = 0;
                }
                oppComboSum += best;
                oppComboFights++;
            }
            disables += f.disables;
            disableChances += f.disableChances;
            swordIntoShield += f.swordIntoShield;
            disableFollow += f.disableFollow;
            if (f.swapMs > 0) { swapMsSum += f.swapMs * Math.max(1, f.swapN); swapN += Math.max(1, f.swapN); }
            delayPunish += f.delayPunish;
            shieldLost += f.shieldLost;
            utilPlaced += f.utilPlaced;
            utilLanded += f.utilLanded;
            utilPunished += f.utilPunished;
            stunWebs += f.stunWebs;
            drains += f.drains;
            badWater += f.badWater;
            heals += f.heals;
            healsHit += f.healsHit;
            healsWasted += f.healsWasted;
            healsInFace += f.healsInFace;
            preGap += f.preGap;
            preGapChances += f.preGapChances;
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

        /** Clicks per second over the fights' length, or 0. */
        public double cps() { return durationMs < 1000 ? 0 : swings * 1000.0 / durationMs; }

        /** Score per skill, 0..100, or -1 when there isn't enough to judge; pulled toward the middle on few fights. */
        public int[] scores() { return scores(true); }

        /**
         * Score per skill. The curves are set so 100 is about the best a top player does (HT1 is 97+), and with
         * {@code steady} a score built on few hits or fights is pulled toward 45 until there's enough to trust it,
         * so a lucky few exchanges can't make you HT1.
         */
        public int[] scores(boolean steady) {
            int[] s = new int[SKILLS.length];
            int[] n = new int[SKILLS.length], k = new int[SKILLS.length];
            if (swings >= 5 && hits > 0) {
                double acc = hits / (double) swings, centre = aim[0] / (double) Math.max(1, aim[0] + aim[1] + aim[2] + aim[3]);
                s[AIM] = pct(lin(acc, 0.45, 0.95) * 0.65 + lin(centre, 0.2, 0.8) * 0.35);
            } else s[AIM] = -1;
            n[AIM] = swings; k[AIM] = 80;
            if (hits >= 5) {
                double near = 1 - Math.min(1, Math.abs(reach() - 2.95) / 0.7);
                double tb = lin(three / (double) hits, 0, 0.5);
                double ok = 1 - lin(over / (double) Math.max(1, swings), 0, 0.15);
                s[SPACING] = pct(near * 0.45 + tb * 0.35 + ok * 0.2);
            } else s[SPACING] = -1;
            n[SPACING] = hits; k[SPACING] = 60;
            s[REACH] = hits < 5 ? -1 : pct(lin(reach(), 2.5, 3.05) * 0.75 + lin(three / (double) hits, 0, 0.4) * 0.25);
            n[REACH] = hits; k[REACH] = 60;
            s[COMBOS] = fights == 0 ? -1 : pct(lin(comboSum / (double) fights, 1.5, 9));
            n[COMBOS] = fights; k[COMBOS] = 8;
            s[CRITS] = hits < 5 ? -1 : pct(lin(crits / (double) hits, 0.05, 0.5));
            n[CRITS] = hits; k[CRITS] = 60;
            s[SPRINT] = hits < 5 ? -1 : pct(lin(sprints / (double) hits, 0.3, 0.9));
            n[SPRINT] = hits; k[SPRINT] = 60;
            if (taken >= 5) {
                double run = oppComboFights == 0 ? 0.4 : 1 - lin(oppComboSum / (double) oppComboFights, 1.2, 5);
                s[KNOCKBACK] = pct(run * 0.6 + lin(deflects / (double) taken, 0, 0.3) * 0.4);
                double timing = resetsTried == 0 ? 0 : lin(resetsOk / (double) resetsTried, 0.2, 0.95);
                double tried = lin(resetsTried / (double) taken, 0, 0.8);
                s[RESETS] = pct(timing * 0.6 + tried * 0.4);
            } else s[KNOCKBACK] = s[RESETS] = -1;
            n[KNOCKBACK] = n[RESETS] = taken; k[KNOCKBACK] = k[RESETS] = 60;
            s[TRADING] = hits + taken < 6 ? -1 : pct(lin(hits / (double) (hits + taken), 0.35, 0.8));
            n[TRADING] = hits + taken; k[TRADING] = 80;
            s[DEFENCE] = fights == 0 || taken < 3 ? -1
                    : pct((1 - lin(damage / fights, 4, 18)) * 0.7 + (1 - lin(oppCrits / (double) taken, 0.05, 0.4)) * 0.3);
            n[DEFENCE] = fights; k[DEFENCE] = 8;
            s[FIRST] = firstTotal < 4 ? -1 : pct(lin(firstWon / (double) firstTotal, 0.4, 1.0));
            n[FIRST] = firstTotal; k[FIRST] = 40;
            if (swings >= 10) {
                double sum = 0, wt = 0;
                sum += (1 - lin(autopilot / (double) swings, 0, 0.1)) * 0.25; wt += 0.25;
                sum += (1 - lin(over / (double) swings, 0, 0.15)) * 0.2; wt += 0.2;
                if (taken >= 5) { sum += lin(deflects / (double) taken, 0, 0.3) * 0.2; wt += 0.2; }
                if (firstTotal >= 4) { sum += lin(firstWon / (double) firstTotal, 0.4, 1.0) * 0.15; wt += 0.15; }
                int tips = tipsFollowed + tipsIgnored;
                if (tips >= 3) { sum += lin(tipsFollowed / (double) tips, 0.2, 0.9) * 0.2; wt += 0.2; }
                // UHC and shield modes: secondary every disable, and heal with space
                if (disables >= 2) { sum += lin(disableFollow / (double) disables, 0.2, 0.9) * 0.15; wt += 0.15; }
                if (heals >= 2) { sum += (1 - lin((healsInFace + healsHit) / (double) heals, 0, 0.6)) * 0.15; wt += 0.15; }
                s[GAMESENSE] = pct(sum / wt);
            } else s[GAMESENSE] = -1;
            n[GAMESENSE] = swings; k[GAMESENSE] = 120;
            if (disableChances >= 3 || disables >= 2) {
                double rate = lin(disables / (double) Math.max(1, Math.max(disables, disableChances)), 0.1, 0.7);
                double into = 1 - lin(swordIntoShield / (double) Math.max(1, disableChances + swordIntoShield), 0, 0.5);
                double follow = disables == 0 ? 0 : lin(disableFollow / (double) disables, 0.2, 0.9);
                double swap = swapN == 0 ? 0.5 : 1 - lin(swapMsSum / (double) swapN, 150, 650);
                s[DISABLES] = pct(rate * 0.35 + into * 0.2 + follow * 0.3 + swap * 0.15);
            } else s[DISABLES] = -1;
            n[DISABLES] = disableChances + disables; k[DISABLES] = 30;
            if (utilPlaced >= 3) {
                double landed = lin(utilLanded / (double) utilPlaced, 0.2, 0.8);
                double safe = 1 - lin(utilPunished / (double) utilPlaced, 0, 0.4);
                double tech = Math.min(1, (stunWebs + drains) / (double) Math.max(1, fights) / 2.0);
                double water = 1 - lin(badWater / (double) Math.max(1, fights), 0, 1);
                s[UTILITY] = pct(landed * 0.4 + safe * 0.3 + tech * 0.2 + water * 0.1);
            } else s[UTILITY] = -1;
            n[UTILITY] = utilPlaced; k[UTILITY] = 20;
            if (heals >= 2) {
                double hit = 1 - lin(healsHit / (double) heals, 0, 0.5);
                double face = 1 - lin(healsInFace / (double) heals, 0, 0.6);
                double waste = 1 - lin(healsWasted / (double) heals, 0, 0.4);
                double pre = preGapChances == 0 ? 0.5 : lin(preGap / (double) preGapChances, 0, 0.8);
                s[HEALS] = pct(hit * 0.35 + face * 0.25 + waste * 0.25 + pre * 0.15);
            } else s[HEALS] = -1;
            n[HEALS] = heals; k[HEALS] = 10;
            s[WINS] = wins + losses < 2 ? -1 : pct(lin(wins / (double) (wins + losses), 0.2, 0.9));
            n[WINS] = wins + losses; k[WINS] = 12;
            if (steady) for (int i = 0; i < s.length; i++) {
                if (s[i] < 0) continue;
                double trust = n[i] / (double) (n[i] + k[i]);
                s[i] = (int) Math.round(45 + (s[i] - 45) * trust);
            }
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

    /** A skill or overall score as a PvP tier (LT5 to HT1). Letter grades were used before 1.3.2-beta.22. */
    public static String grade(int score) { return tier(score); }

    /** PvP tiers, lowest first. */
    public static final String[] TIERS = {"LT5", "HT5", "LT4", "HT4", "LT3", "HT3", "LT2", "HT2", "LT1", "HT1"};

    /** The overall score as a tier, like the tier lists: LT5 lowest, HT1 highest. Skills use the same tiers. */
    public static String tier(int score) {
        int t = tierIndex(score);
        return t < 0 ? "-" : TIERS[t];
    }

    /**
     * The lowest score for each tier. The top is steep, like real tier lists: most players sit in tiers 3 to 5,
     * and HT1 (97+) or LT1 (93+) take near-perfect numbers over many fights.
     */
    public static final int[] TIER_MIN = {0, 18, 32, 45, 58, 70, 80, 87, 93, 97};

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
        int[] sc = s.scores(false);
        sc[WINS] = f.result == FightRecord.WIN ? 100 : f.result == FightRecord.LOSS ? 0 : -1;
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

    // ------------------------------------------------------------------ one shared view

    /** Fights in the "last 10" window that the trends use. */
    public static final int WINDOW = 10;
    /** A trend has to move this many points to show an arrow. */
    public static final int TREND_STEP = 3;

    /**
     * Everything that shows a tier reads it from here (the Profile page, the Profile HUD, the after-fight chat line,
     * the Coach page and coach replays), so they always agree: the headline tier is from all of a kit's fights, and
     * "last 10" compares your last 10 fights with the 10 before them.
     */
    public static final class Snapshot {
        public final CoachMode kit;                 // null = all kits
        public final List<FightRecord> fights;      // newest first
        public final Sums all, last, before;
        public final int[] sc, recent, old;         // per skill; old is all -1 without 10 earlier fights
        public final int overall, recentOverall, beforeOverall;
        public final int best, weakest;             // skill indexes from sc, or -1 (Wins is never picked)

        Snapshot(CoachMode kit, List<FightRecord> fights) {
            this.kit = kit;
            this.fights = fights;
            all = sum(fights, 0, fights.size());
            last = sum(fights, 0, WINDOW);
            before = sum(fights, WINDOW, WINDOW * 2);
            sc = all.scores();
            recent = last.scores();
            if (before.fights > 0) old = before.scores();
            else { old = new int[SKILLS.length]; java.util.Arrays.fill(old, -1); }
            overall = Profile.overall(sc);
            recentOverall = Profile.overall(recent);
            beforeOverall = before.fights > 0 ? Profile.overall(old) : -1;
            int lo = -1, hi = -1;
            for (int i = 0; i < WINS; i++) {
                if (sc[i] < 0) continue;
                if (lo < 0 || sc[i] < sc[lo]) lo = i;
                if (hi < 0 || sc[i] > sc[hi]) hi = i;
            }
            best = hi;
            weakest = lo;
        }

        public int count() { return fights.size(); }

        public boolean hasTrend() { return recentOverall >= 0 && beforeOverall >= 0; }

        public String kitName() { return kit == null ? "All kits" : kit.label; }
    }

    private static final java.util.Map<String, Snapshot> CACHE = new java.util.HashMap<>();
    private static int cacheRev = Integer.MIN_VALUE;

    /** The profile for a kit (null = all kits) from the saved fights; worked out again whenever a fight is saved. */
    public static Snapshot snapshot(CoachMode kit) {
        int rev = Store.fightsRevision();
        if (rev != cacheRev) { CACHE.clear(); cacheRev = rev; }
        return CACHE.computeIfAbsent(kit == null ? "" : kit.name(), k -> new Snapshot(kit, recent(kit)));
    }

    /** The kit a fight was tagged with, or null for fights from before kits were tagged. */
    public static CoachMode kitOf(FightRecord f) {
        if (f == null || f.mode == null) return null;
        for (CoachMode m : CoachMode.values()) if (m.name().equals(f.mode)) return m;
        return null;
    }

    /** "▲ 7", "▼ 5" or "•" for a move from {@code before} to {@code now}; "" when either is missing. */
    public static String trend(int now, int before) {
        if (now < 0 || before < 0) return "";
        int d = now - before;
        return d >= TREND_STEP ? "▲ " + d : d <= -TREND_STEP ? "▼ " + (-d) : "•";
    }

    /** -1, 0 or 1: down, flat or up, with the same step the arrows use. */
    public static int trendDir(int now, int before) {
        if (now < 0 || before < 0) return 0;
        int d = now - before;
        return d >= TREND_STEP ? 1 : d <= -TREND_STEP ? -1 : 0;
    }

    /** The tiers with their lowest scores, like "LT5 0, HT5 18, ..." (written from TIER_MIN so it can't drift). */
    public static String tierTable() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < TIERS.length; i++) b.append(i == 0 ? "" : ", ").append(TIERS[i]).append(' ').append(TIER_MIN[i]);
        return b.toString();
    }

    /** 0 (LT5) to 9 (HT1), or -1 for no score. */
    public static int tierIndex(int score) {
        if (score < 0) return -1;
        int t = 0;
        while (t < 9 && score >= TIER_MIN[t + 1]) t++;
        return t;
    }

    /**
     * After a fight (before it's saved): the same numbers the Profile page will show once it is, for the kit the
     * fight was tagged with. The headline is the overall tier over all your fights in that kit, with how this
     * fight moved it; then your last 10 against the 10 before (the page's arrows); then your best and weakest skill.
     */
    public static String afterFight(FightRecord r) {
        CoachMode kit = kitOf(r);
        if (kit == null) kit = CoachMode.current();
        List<FightRecord> prev = recent(kit);
        prev.remove(r);
        List<FightRecord> now = new ArrayList<>(prev.size() + 1);
        now.add(r);
        now.addAll(prev);
        Snapshot was = new Snapshot(kit, prev), is = new Snapshot(kit, now);
        if (is.overall < 0) return null;
        int a = is.overall, b = was.overall;
        String change = b < 0 ? "" : a > b ? " (+" + (a - b) + ")" : a < b ? " (" + (a - b) + ")" : " (no change)";
        String lastTen = is.recentOverall < 0 || is.count() < 2 ? ""
                : " | last " + Math.min(WINDOW, is.count()) + ": " + tier(is.recentOverall) + " " + is.recentOverall
                + (is.hasTrend() ? " " + trend(is.recentOverall, is.beforeOverall) : "");
        String tail = is.best < 0 ? "" : " | best " + SKILLS[is.best] + " " + tier(is.sc[is.best])
                + ", weakest " + SKILLS[is.weakest] + " " + tier(is.sc[is.weakest]);
        return kit.label + " profile: " + tier(a) + " (" + a + "/100)" + change + lastTen + tail + ".";
    }
}
