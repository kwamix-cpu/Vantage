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

    /**
     * Skill indexes. Reach and Wins are no longer graded (1.3.3-beta.17): nobody holds 3 blocks every hit, and a win
     * says more about who you queued into than how you played. Their indexes stay so older code and saves line up.
     */
    public static final int AIM = 0, SPACING = 1, REACH = 2, COMBOS = 3, CRITS = 4, SPRINT = 5, KNOCKBACK = 6, RESETS = 7,
            TRADING = 8, DEFENCE = 9, FIRST = 10, GAMESENSE = 11, DISABLES = 12, UTILITY = 13, HEALS = 14,
            POTTING = 15, POT_SPEED = 16, SHIELD = 17, ARMOUR = 18, CRYSTALS = 19, DTAPS = 20, ANCHORS = 21, TOTEMS = 22,
            MACE = 23, STUN = 24, LUNGES = 25, PROJECTILES = 26, WINS = 27, DAMAGE = 28;
    /**
     * More graded skills (1.3.5-beta.13), each built from numbers the coach already tracks, so every kit has a
     * longer list of its own. Each one belongs to a main skill ({@link #parent}) for the Numbers card.
     */
    public static final int TRACKING = 29, HIT_ACC = 30, RANGE = 31, W_TAPS = 32, TAP_TIMING = 33, STREAKS = 34,
            HIT_TIMING = 35, RESET_TIMING = 36, SWING_CONTROL = 37, SHIELD_UP = 38, AXE_SWAP = 39, FOLLOW_UPS = 40,
            PUNISHES = 41, SAFE_HEALS = 42, HEAL_TIMING = 43, UTIL_SAFE = 44, UTIL_TECH = 45, POT_LAND = 46,
            POT_SAVE = 47, CRYSTAL_USE = 48, ANCHOR_CHARGE = 49, RETOTEM = 50, SMASH_HEIGHT = 51, WIND = 52,
            JABS = 53, LUNGE_HITS = 54;
    public static final String[] SKILLS = {"Aim", "Spacing", "Reach", "Combos", "Crits", "Sprint hits", "Knockback", "Jump resets",
            "Trading", "Defence", "First hits", "Gamesense", "Disables", "Utility", "Heals",
            "Potting", "Pot speed", "Shield", "Armour", "Crystal speed", "D-taps", "Anchors", "Totems",
            "Mace slams", "Stun slams", "Lunges", "Bow and rod", "Wins", "Damage trade",
            "Tracking", "Hit accuracy", "Range control", "W-taps", "Tap timing", "Hit streaks",
            "Hit timing", "Reset timing", "Swing control", "Shield uptime", "Axe swap", "Disable follow-ups",
            "Unshield punish", "Safe healing", "Heal timing", "Safe utility", "Webs and drains", "Pot accuracy",
            "Pot saving", "Crystal hits", "Anchor charging", "Re-totem", "Smash height", "Wind charges",
            "Spear jabs", "Lunge hits"};
    public static final String[] HELP = {
            "Tracking: how much of the fight your crosshair is on their hitbox while they're in range and you're facing them (eating, potting, blocking and running away don't count). Hit accuracy counts a little. Older fights without tracking use accuracy and centre hits (1.3.4-beta.4 on)",
            "W-taps and S-taps after your hits: how often you tap, whether it's on time (within 150 ms of the hit), whether you keep the exchange (they don't hit you back first) and don't run into them. Your first-hit rate and distance count a little. Older fights without tap data use first hits and distance (1.3.4-beta.1 on)",
            "How far your hits land: further (up to 3 blocks) means you hit first",
            "Holding combos: your best combo per fight, how many hits you land in a row before they hit you back, how many of your hits are part of a 3+ hit run, and your W-taps and S-taps that keep the exchange (1.3.4-beta.2 on)",
            "How many of your hits are crits",
            "How many of your hits are sprint hits (w-taps between hits), and how few are sweep hits (charged hits from the ground without sprinting, the weakest knockback)",
            "Not getting comboed: their longest run of hits on you, and how often you deflect",
            "How often you jump reset when hit, and how many are on time",
            "Hits you land compared with hits you take",
            "Health lost per fight, and how many of their hits are crits",
            "How often you land the first hit of an exchange (fights from 1.3.2-beta.8 on)",
            "Fight IQ from your own decisions: not swinging on autopilot or out of range, deflecting, winning first hits, following up disables, healing with space and at the right time, placing utility safely and re-totemming fast. Following the coach's tips counts only a little (1.3.3-beta.12 on)",
            "Shield play: disabling their shield instead of swinging into it, following each disable up (sword crit, stun web, lava), and a fast axe-to-sword swap (1.3.3-beta.8 on)",
            "Webs, lava and water: landing them on the opponent, placing from 4 blocks instead of inside their reach, stun webs and drains (1.3.3-beta.8 on)",
            "Golden apples and heads: never eating while being hit or in their face, not wasting gaps above 9 hearts, and pre-gapping (1.3.3-beta.8 on)",
            "Healing pots that land on you, and few wasted: missed, or thrown with less than 2 hearts to heal (1.3.3-beta.9 on)",
            "How fast you pot: from switching to the pot to throwing it (1.3.3-beta.9 on)",
            "Hits your shield blocks compared with hits you take, and how rarely it gets disabled (1.3.3-beta.9 on)",
            "Armour management: how high your armour durability stays, pieces you lose, and mending it back with XP bottles (1.3.3-beta.9 on)",
            "Crystal speed: time from placing a crystal to breaking it, and how many you place get broken (1.3.3-beta.9 on)",
            "Double taps: a second crystal within half a second of the first, to catch them right after a pop (1.3.3-beta.9 on)",
            "Respawn anchors: how fast you charge one after placing it, and how often you use them (1.3.3-beta.9 on)",
            "Totem pops you deal compared with pops you take, and how fast you re-totem after a pop (1.3.3-beta.9 on)",
            "Mace smashes: hits from a fall of 1.5+ blocks out of your falling swings, and how high you fall from (1.3.3-beta.9 on)",
            "Stun slams: an axe hit on their shield followed straight away by a mace hit (1.3.3-beta.9 on)",
            "Spear: jabs that hit, and lunges that land (1.3.3-beta.9 on)",
            "Arrows and rod casts that hit the player you're fighting (1.3.3-beta.9 on)",
            "Fights won out of fights with a result (not graded)",
            "Damage you deal compared with damage you take, and how charged your hits are. Your damage is worked out per hit from your weapon, Sharpness, attack charge and crits against their armour and Protection, the way the game does it; damage taken counts absorption hearts too (1.3.3-beta.17 on)",
            "How much of the fight your crosshair stays on their hitbox while they're in range (1.3.5-beta.13)",
            "Your swings that hit (1.3.5-beta.13)",
            "Hitting from 2.5 blocks or further, a few from 3, and not swinging when they're out of range (1.3.5-beta.13)",
            "How often you W-tap or S-tap after a hit, without running back into them (1.3.5-beta.13)",
            "Taps within 150 ms of your hit, and taps that keep the exchange yours (1.3.5-beta.13)",
            "Your longest run of hits without a miss each fight (1.3.5-beta.13)",
            "How charged your hits are: waiting out the attack cooldown instead of spamming (1.3.5-beta.13)",
            "How close your jump resets are to the moment you're hit (1.3.5-beta.13)",
            "Swinging with intent: few swings on autopilot or out of range (1.3.5-beta.13)",
            "How much of the fight your shield is up (1.3.5-beta.13)",
            "How fast you swap from the axe back to the sword after a disable (1.3.5-beta.13)",
            "Disables you follow up with a sword crit, sprint hit, stun web or lava (1.3.5-beta.13)",
            "Hits landed inside their shield delay, the moment they raise it (1.3.5-beta.13)",
            "Gaps and heads eaten away from them: not while being hit or in their face (1.3.5-beta.13)",
            "Gaps not wasted at high health, and pre-gapping before a fight (1.3.5-beta.13)",
            "Webs, lava and water placed outside their reach (1.3.5-beta.13)",
            "Stun webs and lava drains per fight (1.3.5-beta.13)",
            "Healing pots that land on you (1.3.5-beta.13)",
            "Pots not wasted: missed, or thrown with under 2 hearts to heal (1.3.5-beta.13)",
            "Crystals you place that you break (1.3.5-beta.13)",
            "Anchors you charge after placing them (1.3.5-beta.13)",
            "How fast a totem is back in your hand after a pop (1.3.5-beta.13)",
            "How high you fall from on your mace smashes (1.3.5-beta.13)",
            "Wind charges used per fight to set up smashes (1.3.5-beta.13)",
            "Spear jabs that hit (1.3.5-beta.13)",
            "Spear lunges that land (1.3.5-beta.13)"};

    /** The sword skills: what Sword (and All kits) is scored on. Crits, sprint hits, knockback, trading, defence, first hits and damage trade stay ungraded. */
    private static final int[] SWORD_SKILLS = {AIM, TRACKING, HIT_ACC, SPACING, W_TAPS, TAP_TIMING, COMBOS,
            RESETS, RESET_TIMING, SWING_CONTROL, GAMESENSE, CRITS, SPRINT, KNOCKBACK, TRADING, DEFENCE, FIRST, DAMAGE};

    /* Range control, Hit timing and Hit streaks (1.3.5-beta.13) aren't graded in any kit since 1.3.5-beta.20. */

    /** Shield and axe play (1.3.5-beta.13). */
    private static final int[] SHIELD_SKILLS = {SHIELD, SHIELD_UP, DISABLES, AXE_SWAP, FOLLOW_UPS, PUNISHES};
    private static final int[] HEAL_SKILLS = {HEALS, SAFE_HEALS, HEAL_TIMING};
    private static final int[] UTIL_SKILLS = {UTILITY, UTIL_SAFE, UTIL_TECH};
    private static final int[] POT_SKILLS = {POTTING, POT_LAND, POT_SAVE};
    private static final int[] TOTEM_SKILLS = {TOTEMS, RETOTEM};
    private static final int[] MACE_SKILLS = {MACE, SMASH_HEIGHT, STUN, WIND};
    /** Melee for kits that aren't about w-taps and combos. */
    private static final int[] MELEE_SKILLS = {AIM, TRACKING, HIT_ACC, SWING_CONTROL, GAMESENSE};

    private static int[] cat(int[]... parts) {
        return java.util.Arrays.stream(parts).flatMapToInt(java.util.Arrays::stream).distinct().toArray();
    }

    /** The main skill a skill's numbers show under on the Numbers card (itself for the main skills). */
    public static int parent(int skill) {
        return switch (skill) {
            case TRACKING, HIT_ACC, HIT_TIMING -> AIM;
            case RANGE, W_TAPS, TAP_TIMING -> SPACING;
            case STREAKS -> COMBOS;
            case RESET_TIMING -> RESETS;
            case SWING_CONTROL -> GAMESENSE;
            case SHIELD_UP -> SHIELD;
            case AXE_SWAP, FOLLOW_UPS, PUNISHES -> DISABLES;
            case SAFE_HEALS, HEAL_TIMING -> HEALS;
            case UTIL_SAFE, UTIL_TECH -> UTILITY;
            case POT_LAND, POT_SAVE -> POTTING;
            case CRYSTAL_USE, DTAPS -> CRYSTALS;
            case ANCHOR_CHARGE -> ANCHORS;
            case RETOTEM -> TOTEMS;
            case SMASH_HEIGHT, WIND, STUN -> MACE;
            case JABS, LUNGE_HITS -> LUNGES;
            default -> skill;
        };
    }

    /**
     * The skill indexes each kit is scored on, in the order they show: the kit's own skills first, then the sword
     * skills that still matter in it, Damage trade last. Reach and Wins aren't graded. The overall tier, best and weakest, the Profile HUD and the
     * after-fight line all use only these, so a crystal player isn't graded on w-taps.
     */
    public static int[] visible(CoachMode kit) {
        return java.util.Arrays.stream(kitSkills(kit)).filter(i -> !UNGRADED.contains(i)).toArray();
    }

    /**
     * Skills that are tracked and coached but no longer graded in Tier Ranking (1.3.4-beta.13): Sprint hits,
     * Knockback and Defence; Damage trade, Trading, Crits, First hits, Armour and Pot speed too (1.3.5). Coaching
     * tips about the ungraded ones still show, so {@link #applies} keeps them.
     * Combos and Swing control stop being graded in 1.3.6-beta.3.
     */
    private static final java.util.Set<Integer> UNGRADED = java.util.Set.of(SPRINT, KNOCKBACK, DEFENCE,
            FIRST, DAMAGE, TRADING, CRITS, ARMOUR, POT_SPEED, COMBOS, SWING_CONTROL);

    /** Every skill that matters in a kit, graded or not: decides which coaching tips fit the kit. */
    private static int[] kitSkills(CoachMode kit) {
        if (kit == null) return SWORD_SKILLS;
        return switch (kit) {
            case SWORD -> SWORD_SKILLS;
            // 1.3.6-beta.2: each kit is graded only on what its kit has (from the server kits). Axe has a bow and
            // crossbow; Neth Pot has totems and gaps; SMP has no mace, wind charges, webs or buckets; Dia SMP has no
            // totems; Spear Mace has a shield, an axe and webs.
            case AXE -> cat(SHIELD_SKILLS, SWORD_SKILLS, new int[]{PROJECTILES});
            case NETH_POT -> cat(POT_SKILLS, TOTEM_SKILLS, HEAL_SKILLS, new int[]{POT_SPEED, ARMOUR}, SWORD_SKILLS);
            case DIA_POT -> cat(POT_SKILLS, new int[]{POT_SPEED, ARMOUR}, SWORD_SKILLS);
            case CRYSTAL -> cat(new int[]{CRYSTALS, CRYSTAL_USE, DTAPS, ANCHORS, ANCHOR_CHARGE}, TOTEM_SKILLS, HEAL_SKILLS,
                    new int[]{SWING_CONTROL, GAMESENSE, ARMOUR, DEFENCE});
            case SMP -> cat(SHIELD_SKILLS, TOTEM_SKILLS, HEAL_SKILLS, MELEE_SKILLS,
                    new int[]{SPACING, ARMOUR, CRITS, TRADING, DEFENCE, DAMAGE});
            case DIA_SMP -> cat(SHIELD_SKILLS, POT_SKILLS, HEAL_SKILLS, UTIL_SKILLS, MELEE_SKILLS,
                    new int[]{SPACING, W_TAPS, TAP_TIMING, ARMOUR, CRITS, SPRINT, TRADING, DEFENCE, DAMAGE});
            case MACE -> cat(MACE_SKILLS, SHIELD_SKILLS, TOTEM_SKILLS, HEAL_SKILLS, MELEE_SKILLS,
                    new int[]{CRITS, TRADING, DEFENCE, DAMAGE});
            case SPEAR_MACE -> cat(new int[]{LUNGES, JABS, LUNGE_HITS}, MACE_SKILLS, SHIELD_SKILLS, TOTEM_SKILLS, HEAL_SKILLS,
                    UTIL_SKILLS, MELEE_SKILLS, new int[]{CRITS, TRADING, DEFENCE, DAMAGE});
            case UHC -> cat(SHIELD_SKILLS, HEAL_SKILLS, UTIL_SKILLS, new int[]{PROJECTILES}, SWORD_SKILLS);
        };
    }

    /** Is this skill scored and shown for this kit (null = all kits)? */
    public static boolean applies(int skill, CoachMode kit) {
        for (int i : kitSkills(kit)) if (i == skill) return true;
        return false;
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
        // 1.3.3-beta.9: kit numbers (KitStats)
        public int potsThrown, potsLanded, potsWasted, potMs, potMsN, shieldBlocks, shieldTicks, fightTicks;
        public int armourLowSum, armourLowN, armourBroke, armourRepaired, xpBottles;
        public int crystalsPlaced, crystalsBroken, crystalMs, crystalMsN, dTaps, anchors, anchorCharges, anchorMs, anchorMsN;
        public int popsDealt, popsTaken, retotemMs, retotemN;
        public int maceHits, smashHits, smashTries, fallSum, fallMax, breachHits, stunSlams, stunChances, windCharges;
        public int spearSwings, spearHits, lunges, lungeHits, projShots, projHits, pearls;
        public double missReachW, oppReachW, reachMaxBest, minHpSum;
        public double reachW, damage;
        // 1.3.3-beta.17: estimated damage you dealt, the hits it was worked out for, and their attack charge (% summed)
        public double dealt;
        public int dmgHits, chargeSum, sweeps;
        // 1.3.4-beta.1: W-taps and S-taps (Taps)
        public int tapHits, taps, wTaps, sTaps, tapsOnTime, tapsKept, crowded;
        // 1.3.4-beta.2: your runs of hits before they hit back, from the fight's event list
        public int runs, runHits, longRunHits;
        // 1.3.4-beta.4: crosshair tracking ticks, and ticks on their hitbox
        public int trackTicks, trackOn;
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
                // your runs: hits in a row without one of theirs in between (misses don't break a run, a
                // 1.5 s pause does)
                int mine = 0;
                long last = -1;
                for (int i = 0; i <= f.ek.length; i++) {
                    byte k = i < f.ek.length ? f.ek[i] : 1;
                    long t = f.et != null && i < f.et.length ? f.et[i] : -1;
                    boolean pause = k == 0 && mine > 0 && t >= 0 && last >= 0 && t - last > 1500;
                    if (k == 1 || pause) {
                        if (mine > 0) { runs++; runHits += mine; if (mine >= 3) longRunHits += mine; }
                        mine = 0;
                    }
                    if (k == 0) { mine++; last = t; }
                }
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
            potsThrown += f.potsThrown; potsLanded += f.potsLanded; potsWasted += f.potsWasted; potMs += f.potMs; potMsN += f.potMsN;
            shieldBlocks += f.shieldBlocks; shieldTicks += f.shieldTicks; fightTicks += f.fightTicks;
            if (f.armourLow >= 0) { armourLowSum += f.armourLow; armourLowN++; }
            armourBroke += f.armourBroke; armourRepaired += f.armourRepaired; xpBottles += f.xpBottles;
            crystalsPlaced += f.crystalsPlaced; crystalsBroken += f.crystalsBroken; crystalMs += f.crystalMs; crystalMsN += f.crystalMsN; dTaps += f.dTaps;
            anchors += f.anchors; anchorCharges += f.anchorCharges; anchorMs += f.anchorMs; anchorMsN += f.anchorMsN;
            popsDealt += f.popsDealt; popsTaken += f.popsTaken; retotemMs += f.retotemMs; retotemN += f.retotemN;
            maceHits += f.maceHits; smashHits += f.smashHits; smashTries += f.smashTries; fallSum += f.fallSum;
            fallMax = Math.max(fallMax, f.fallMax); breachHits += f.breachHits; stunSlams += f.stunSlams; stunChances += f.stunChances;
            windCharges += f.windCharges;
            spearSwings += f.spearSwings; spearHits += f.spearHits; lunges += f.lunges; lungeHits += f.lungeHits;
            projShots += f.projShots; projHits += f.projHits; pearls += f.pearls;
            reachW += f.reachAvg * f.hitsDealt;
            damage += f.damageTaken;
            dealt += f.damageDealt;
            dmgHits += f.dmgHits;
            chargeSum += f.chargeSum;
            sweeps += f.sweeps;
            tapHits += f.tapHits; taps += f.taps; wTaps += f.wTaps; sTaps += f.sTaps;
            tapsOnTime += f.tapsOnTime; tapsKept += f.tapsKept; crowded += f.crowded;
            trackTicks += f.trackTicks; trackOn += f.trackOn;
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
         * Score per skill. The curves are set so 100 is about the best a top player does (HT1 is 94+), and with
         * {@code steady} a score built on few hits or fights is pulled toward 45 until there's enough to trust it,
         * so a lucky few exchanges can't make you HT1.
         */
        public int[] scores(boolean steady) {
            int[] s = new int[SKILLS.length];
            int[] n = new int[SKILLS.length], k = new int[SKILLS.length];
            boolean hasHits = swings >= 5 && hits > 0, hasTrack = trackTicks >= 100;
            if (hasHits || hasTrack) {
                double acc = swings == 0 ? 0 : hits / (double) swings;
                double centre = aim[0] / (double) Math.max(1, aim[0] + aim[1] + aim[2] + aim[3]);
                double old = lin(acc, 0.45, 0.95) * 0.65 + lin(centre, 0.2, 0.8) * 0.35;
                double score = old;
                if (hasTrack) {
                    // 1.3.4-beta.4: aim is mostly how much of the fight your crosshair stays on their hitbox
                    double track = lin(trackOn / (double) trackTicks, 0.35, 0.85);
                    double now = hasHits ? track * 0.8 + lin(acc, 0.45, 0.95) * 0.2 : track;
                    // blend in over the first minute of tracked fighting, so older fights don't flip it at once
                    double w = hasHits ? Math.min(1, trackTicks / 1200.0) : 1;
                    score = now * w + old * (1 - w);
                }
                s[AIM] = pct(score);
            } else s[AIM] = -1;
            n[AIM] = swings + trackTicks / 10; k[AIM] = 80;
            if (hits >= 5) {
                // Distance (1.3.3-beta.17): anywhere from 2.5 to 3 blocks is good; swinging out of range costs.
                double r = reach();
                double near = r >= 2.5 ? 1 : lin(r, 1.8, 2.5);
                double tb = lin(three / (double) hits, 0, 0.25);
                double ok = 1 - lin(over / (double) Math.max(1, swings), 0, 0.15);
                double dist = near * 0.5 + ok * 0.35 + tb * 0.15;
                // First hits are what good spacing wins you, so they count toward it too (1.3.4-beta.1)
                boolean hasFirst = firstTotal >= 4;
                double first = hasFirst ? lin(firstWon / (double) firstTotal, 0.4, 1.0) : 0;
                // Fights from before tap tracking: first hits and distance only
                double old = hasFirst ? first * 0.5 + dist * 0.5 : dist;
                double score = old;
                if (tapHits > 0) {
                    // 1.3.4-beta.1: spacing is mostly your W-taps and S-taps after each hit
                    double rate = lin(taps / (double) tapHits, 0.15, 0.75);
                    double timing = taps == 0 ? 0 : lin(tapsOnTime / (double) taps, 0.2, 0.85);
                    double keep = taps == 0 ? 0 : lin(tapsKept / (double) taps, 0.35, 0.85);
                    double room = 1 - lin(crowded / (double) tapHits, 0.1, 0.5);
                    double tap = rate * 0.3 + timing * 0.25 + keep * 0.25 + room * 0.2;
                    double now = hasFirst ? tap * 0.65 + first * 0.2 + dist * 0.15 : tap * 0.8 + dist * 0.2;
                    // blend in as tap data builds up, so old fights don't swing it on a handful of new hits
                    double w = Math.min(1, tapHits / 60.0);
                    score = now * w + old * (1 - w);
                }
                s[SPACING] = pct(score);
            } else s[SPACING] = -1;
            n[SPACING] = hits; k[SPACING] = 60;
            if (fights == 0) s[COMBOS] = -1;
            else {
                // 1.3.4-beta.2: a 9-hit combo every fight isn't the bar; 6 is. Runs of hits before they hit back
                // and taps that keep the exchange count too, so Combos moves with your spacing and first hits.
                double sum = lin(comboSum / (double) fights, 1.5, 6) * 0.35, wt = 0.35;
                if (runs >= 5) {
                    sum += lin(runHits / (double) runs, 1.2, 3.2) * 0.3; wt += 0.3;
                    sum += lin(longRunHits / (double) Math.max(1, runHits), 0.1, 0.6) * 0.2; wt += 0.2;
                }
                if (taps >= 5) { sum += lin(tapsKept / (double) taps, 0.35, 0.85) * 0.15; wt += 0.15; }
                s[COMBOS] = pct(sum / wt);
            }
            n[COMBOS] = fights; k[COMBOS] = 8;
            s[CRITS] = hits < 5 ? -1 : pct(lin(crits / (double) hits, 0.05, 0.5));
            n[CRITS] = hits; k[CRITS] = 60;
            // 1.3.3-beta.18: sweep hits (charged, on the ground, no sprint) cost a little too: the weakest knockback
            s[SPRINT] = hits < 5 ? -1 : dmgHits < 5 ? pct(lin(sprints / (double) hits, 0.3, 0.9))
                    : pct(lin(sprints / (double) hits, 0.3, 0.9) * 0.85 + (1 - lin(sweeps / (double) dmgHits, 0, 0.4)) * 0.15);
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
                // Fight IQ from your own decisions (1.3.3-beta.12): swinging with intent and in range, reading momentum
                // (deflects, first hits), following up your disables, healing with space and at the right time, placing
                // utility outside their reach, and re-totemming. Following the coach's tips only counts a little.
                double sum = 0, wt = 0;
                sum += (1 - lin(autopilot / (double) swings, 0, 0.15)) * 0.2; wt += 0.2;
                sum += (1 - lin(over / (double) swings, 0, 0.2)) * 0.15; wt += 0.15;
                if (taken >= 5) { sum += lin(deflects / (double) taken, 0, 0.25) * 0.15; wt += 0.15; }
                if (firstTotal >= 4) { sum += lin(firstWon / (double) firstTotal, 0.3, 0.9) * 0.15; wt += 0.15; }
                if (disables >= 2) { sum += lin(disableFollow / (double) disables, 0.15, 0.8) * 0.12; wt += 0.12; }
                // disengaging to heal: heals not eaten in their face or while being hit
                if (heals >= 2) { sum += (1 - lin((healsInFace + healsHit) / (double) heals, 0, 0.7)) * 0.15; wt += 0.15; }
                // resource timing: gaps and pots not wasted at high health
                int used = heals + potsThrown;
                if (used >= 3) { sum += (1 - lin((healsWasted + potsWasted) / (double) used, 0.05, 0.5)) * 0.12; wt += 0.12; }
                if (utilPlaced >= 3) { sum += (1 - lin(utilPunished / (double) utilPlaced, 0, 0.5)) * 0.08; wt += 0.08; }
                if (retotemN >= 2) { sum += (1 - lin(retotemMs / (double) retotemN, 300, 2000)) * 0.08; wt += 0.08; }
                int tips = tipsFollowed + tipsIgnored;
                if (tips >= 3) { sum += lin(tipsFollowed / (double) tips, 0.1, 0.8) * 0.05; wt += 0.05; }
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
            kitScores(s, n, k);
            // Damage trade (1.3.3-beta.17, after Lounmala's Damage Statistics mod): damage dealt vs taken, and charge
            if (dmgHits >= 5 && dealt + damage > 0) {
                double trade = lin(dealt / (dealt + damage), 0.3, 0.75);
                double power = lin(chargeSum / (double) dmgHits / 100.0, 0.7, 0.97);
                s[DAMAGE] = pct(trade * 0.7 + power * 0.3);
            } else s[DAMAGE] = -1;
            n[DAMAGE] = dmgHits; k[DAMAGE] = 60;
            moreScores(s, n, k);
            // not graded any more (1.3.3-beta.17)
            s[REACH] = s[WINS] = -1;
            if (steady) for (int i = 0; i < s.length; i++) {
                if (s[i] < 0) continue;
                double trust = n[i] / (double) (n[i] + k[i]);
                s[i] = (int) Math.round(45 + (s[i] - 45) * trust);
            }
            return s;
        }

        /**
         * The kit skills. Each needs a few uses before it gets a score, and is pulled toward the middle like the
         * others until there's enough to trust it.
         */
        private void kitScores(int[] s, int[] n, int[] k) {
            // Potting: pots that land, and few wasted
            if (potsThrown >= 3) {
                s[POTTING] = pct(lin(potsLanded / (double) potsThrown, 0.5, 0.95) * 0.6 + (1 - lin(potsWasted / (double) potsThrown, 0.05, 0.4)) * 0.4);
            } else s[POTTING] = -1;
            n[POTTING] = potsThrown; k[POTTING] = 20;
            s[POT_SPEED] = potMsN < 3 ? -1 : pct(1 - lin(potMs / (double) potMsN, 100, 700));
            n[POT_SPEED] = potMsN; k[POT_SPEED] = 20;
            // Shield: share of their hits that hit your shield, and not getting it disabled
            if (shieldBlocks + taken >= 6 && (shieldBlocks > 0 || shieldTicks > 0)) {
                double block = lin(shieldBlocks / (double) (shieldBlocks + taken), 0.05, 0.5);
                double kept = 1 - lin(shieldLost / (double) Math.max(1, shieldBlocks), 0, 0.5);
                s[SHIELD] = pct(block * 0.7 + kept * 0.3);
            } else s[SHIELD] = -1;
            n[SHIELD] = shieldBlocks + taken; k[SHIELD] = 40;
            // Armour: lowest durability each fight, pieces lost, mending it back
            if (armourLowN >= 2) {
                double low = lin(armourLowSum / (double) armourLowN, 20, 85);
                double broke = 1 - lin(armourBroke / (double) armourLowN, 0, 1);
                double mend = xpBottles == 0 ? 0.5 : lin(armourRepaired / (double) xpBottles, 1, 6);
                s[ARMOUR] = pct(low * 0.6 + broke * 0.25 + mend * 0.15);
            } else s[ARMOUR] = -1;
            n[ARMOUR] = armourLowN; k[ARMOUR] = 6;
            // Crystal speed: place to break, and crystals you place getting broken
            if (crystalMsN >= 5) {
                double speed = 1 - lin(crystalMs / (double) crystalMsN, 60, 450);
                double used = crystalsPlaced == 0 ? 0.5 : lin(crystalsBroken / (double) crystalsPlaced, 0.4, 0.95);
                s[CRYSTALS] = pct(speed * 0.7 + used * 0.3);
            } else s[CRYSTALS] = -1;
            n[CRYSTALS] = crystalMsN; k[CRYSTALS] = 40;
            s[DTAPS] = crystalsBroken < 6 ? -1 : pct(lin(dTaps / (double) crystalsBroken, 0.03, 0.35));
            n[DTAPS] = crystalsBroken; k[DTAPS] = 40;
            if (anchors >= 2) {
                double speed = anchorMsN == 0 ? 0.3 : 1 - lin(anchorMs / (double) anchorMsN, 150, 1000);
                double charged = lin(anchorCharges / (double) anchors, 0.5, 1.0);
                s[ANCHORS] = pct(speed * 0.7 + charged * 0.3);
            } else s[ANCHORS] = -1;
            n[ANCHORS] = anchors; k[ANCHORS] = 10;
            if (popsDealt + popsTaken >= 2) {
                double trade = lin(popsDealt / (double) (popsDealt + popsTaken), 0.2, 0.8);
                double re = retotemN == 0 ? 0.5 : 1 - lin(retotemMs / (double) retotemN, 200, 1500);
                s[TOTEMS] = pct(trade * 0.7 + re * 0.3);
            } else s[TOTEMS] = -1;
            n[TOTEMS] = popsDealt + popsTaken; k[TOTEMS] = 10;
            if (smashTries >= 3) {
                double acc = lin(smashHits / (double) smashTries, 0.2, 0.8);
                double height = smashHits == 0 ? 0 : lin(fallSum / 10.0 / smashHits, 2, 10);
                s[MACE] = pct(acc * 0.65 + height * 0.35);
            } else s[MACE] = -1;
            n[MACE] = smashTries; k[MACE] = 20;
            s[STUN] = stunChances < 2 ? -1 : pct(lin(stunSlams / (double) stunChances, 0.1, 0.8));
            n[STUN] = stunChances; k[STUN] = 10;
            if (spearSwings >= 5) {
                double acc = lin(spearHits / (double) spearSwings, 0.2, 0.75);
                double lunge = lunges == 0 ? 0.5 : lin(lungeHits / (double) lunges, 0.2, 0.75);
                s[LUNGES] = pct(acc * 0.5 + lunge * 0.5);
            } else s[LUNGES] = -1;
            n[LUNGES] = spearSwings; k[LUNGES] = 30;
            s[PROJECTILES] = projShots < 4 ? -1 : pct(lin(projHits / (double) projShots, 0.1, 0.6));
            n[PROJECTILES] = projShots; k[PROJECTILES] = 20;
        }

        /**
         * The finer skills (1.3.5-beta.13): each grades one part of a main skill on its own, from the same numbers,
         * so each kit is graded on more than a handful of bars. Nothing here looks at the opponent's play.
         */
        private void moreScores(int[] s, int[] n, int[] k) {
            s[TRACKING] = trackTicks < 100 ? -1 : pct(lin(trackOn / (double) trackTicks, 0.35, 0.85));
            n[TRACKING] = trackTicks / 10; k[TRACKING] = 80;
            s[HIT_ACC] = swings < 10 ? -1 : pct(lin(hits / (double) swings, 0.45, 0.95));
            n[HIT_ACC] = swings; k[HIT_ACC] = 80;
            if (hits >= 5) {
                double r = reach();
                double near = r >= 2.5 ? 1 : lin(r, 1.8, 2.5);
                double ok = 1 - lin(over / (double) Math.max(1, swings), 0, 0.15);
                double tb = lin(three / (double) hits, 0, 0.25);
                s[RANGE] = pct(near * 0.45 + ok * 0.4 + tb * 0.15);
            } else s[RANGE] = -1;
            n[RANGE] = hits; k[RANGE] = 60;
            if (tapHits >= 5) {
                double rate = lin(taps / (double) tapHits, 0.15, 0.75);
                double room = 1 - lin(crowded / (double) tapHits, 0.1, 0.5);
                s[W_TAPS] = pct(rate * 0.7 + room * 0.3);
            } else s[W_TAPS] = -1;
            n[W_TAPS] = tapHits; k[W_TAPS] = 60;
            if (taps >= 5) {
                double timing = lin(tapsOnTime / (double) taps, 0.2, 0.85);
                double keep = lin(tapsKept / (double) taps, 0.35, 0.85);
                s[TAP_TIMING] = pct(timing * 0.6 + keep * 0.4);
            } else s[TAP_TIMING] = -1;
            n[TAP_TIMING] = taps; k[TAP_TIMING] = 40;
            s[STREAKS] = fights == 0 || hits < 5 ? -1 : pct(lin(streakSum / (double) fights, 1.5, 8));
            n[STREAKS] = fights; k[STREAKS] = 8;
            s[HIT_TIMING] = dmgHits < 5 ? -1 : pct(lin(chargeSum / (double) dmgHits / 100.0, 0.7, 0.97));
            n[HIT_TIMING] = dmgHits; k[HIT_TIMING] = 60;
            s[RESET_TIMING] = resetMsN < 4 ? -1 : pct(1 - lin(resetMsSum / (double) resetMsN, 40, 250));
            n[RESET_TIMING] = resetMsN; k[RESET_TIMING] = 30;
            if (swings >= 10) {
                double auto = 1 - lin(autopilot / (double) swings, 0, 0.15);
                double range = 1 - lin(over / (double) swings, 0, 0.2);
                s[SWING_CONTROL] = pct(auto * 0.55 + range * 0.45);
            } else s[SWING_CONTROL] = -1;
            n[SWING_CONTROL] = swings; k[SWING_CONTROL] = 120;
            s[SHIELD_UP] = shieldTicks == 0 || fightTicks < 100 ? -1 : pct(lin(shieldTicks / (double) fightTicks, 0.05, 0.4));
            n[SHIELD_UP] = fightTicks / 100; k[SHIELD_UP] = 10;
            s[AXE_SWAP] = swapN < 3 ? -1 : pct(1 - lin(swapMsSum / (double) swapN, 150, 650));
            n[AXE_SWAP] = swapN; k[AXE_SWAP] = 15;
            s[FOLLOW_UPS] = disables < 3 ? -1 : pct(lin(disableFollow / (double) disables, 0.15, 0.85));
            n[FOLLOW_UPS] = disables; k[FOLLOW_UPS] = 15;
            int shieldFights = disableChances + disables + delayPunish;
            s[PUNISHES] = shieldFights < 4 || fights == 0 ? -1 : pct(lin(delayPunish / (double) fights, 0, 2));
            n[PUNISHES] = fights; k[PUNISHES] = 8;
            if (heals >= 3) {
                double hit = 1 - lin(healsHit / (double) heals, 0, 0.5);
                double face = 1 - lin(healsInFace / (double) heals, 0, 0.6);
                s[SAFE_HEALS] = pct(hit * 0.55 + face * 0.45);
                double waste = 1 - lin(healsWasted / (double) heals, 0, 0.4);
                double pre = preGapChances == 0 ? 0.5 : lin(preGap / (double) preGapChances, 0, 0.8);
                s[HEAL_TIMING] = pct(waste * 0.6 + pre * 0.4);
            } else s[SAFE_HEALS] = s[HEAL_TIMING] = -1;
            n[SAFE_HEALS] = n[HEAL_TIMING] = heals; k[SAFE_HEALS] = k[HEAL_TIMING] = 10;
            s[UTIL_SAFE] = utilPlaced < 3 ? -1 : pct(1 - lin(utilPunished / (double) utilPlaced, 0, 0.4));
            n[UTIL_SAFE] = utilPlaced; k[UTIL_SAFE] = 20;
            s[UTIL_TECH] = utilPlaced < 3 || fights == 0 ? -1 : pct(lin((stunWebs + drains) / (double) fights, 0, 2));
            n[UTIL_TECH] = utilPlaced; k[UTIL_TECH] = 20;
            s[POT_LAND] = potsThrown < 3 ? -1 : pct(lin(potsLanded / (double) potsThrown, 0.5, 0.95));
            n[POT_LAND] = potsThrown; k[POT_LAND] = 20;
            s[POT_SAVE] = potsThrown < 3 ? -1 : pct(1 - lin(potsWasted / (double) potsThrown, 0.05, 0.4));
            n[POT_SAVE] = potsThrown; k[POT_SAVE] = 20;
            s[CRYSTAL_USE] = crystalsPlaced < 5 ? -1 : pct(lin(crystalsBroken / (double) crystalsPlaced, 0.4, 0.95));
            n[CRYSTAL_USE] = crystalsPlaced; k[CRYSTAL_USE] = 40;
            s[ANCHOR_CHARGE] = anchors < 2 ? -1 : pct(lin(anchorCharges / (double) anchors, 0.5, 1.0));
            n[ANCHOR_CHARGE] = anchors; k[ANCHOR_CHARGE] = 10;
            s[RETOTEM] = retotemN < 2 ? -1 : pct(1 - lin(retotemMs / (double) retotemN, 200, 1500));
            n[RETOTEM] = retotemN; k[RETOTEM] = 10;
            s[SMASH_HEIGHT] = smashHits < 3 ? -1 : pct(lin(fallSum / 10.0 / smashHits, 2, 10));
            n[SMASH_HEIGHT] = smashHits; k[SMASH_HEIGHT] = 15;
            s[WIND] = smashTries < 3 || fights == 0 ? -1 : pct(lin(windCharges / (double) fights, 0, 3));
            n[WIND] = fights; k[WIND] = 8;
            s[JABS] = spearSwings < 5 ? -1 : pct(lin(spearHits / (double) spearSwings, 0.2, 0.75));
            n[JABS] = spearSwings; k[JABS] = 30;
            s[LUNGE_HITS] = lunges < 3 ? -1 : pct(lin(lungeHits / (double) lunges, 0.2, 0.75));
            n[LUNGE_HITS] = lunges; k[LUNGE_HITS] = 15;
        }

        /** The mean of the skills that have a score, or -1. */
        public int overall() { return Profile.overall(scores()); }
    }

    public static int overall(int[] s) {
        int sum = 0, n = 0;
        for (int v : s) if (v >= 0) { sum += v; n++; }
        return n == 0 ? -1 : Math.round(sum / (float) n);
    }

    /** The mean of a kit's own skills that have a score, or -1. */
    public static int overall(int[] s, CoachMode kit) {
        int sum = 0, n = 0;
        for (int i : visible(kit)) if (i < s.length && s[i] >= 0) { sum += s[i]; n++; }
        return n == 0 ? -1 : Math.round(sum / (float) n);
    }

    /** A skill or overall score as a PvP tier (LT5 to HT1). Letter grades were used before 1.3.2-beta.22. */
    public static String grade(int score) { return tier(score); }

    /** PvP tiers, lowest first: low, mid (1.3.5-beta.11) and high for each tier number. */
    public static final String[] TIERS = {"LT5", "MT5", "HT5", "LT4", "MT4", "HT4", "LT3", "MT3", "HT3", "LT2", "MT2", "HT2", "LT1", "MT1", "HT1"};

    /** The overall score as a tier, like the tier lists: LT5 lowest, HT1 highest. Skills use the same tiers. */
    public static String tier(int score) {
        int t = tierIndex(score);
        return t < 0 ? "-" : TIERS[t];
    }

    /**
     * The lowest score for each tier. The top is steep, like real tier lists: most players sit in tiers 3 to 5,
     * and HT1 (96+) or LT1 (88+) take near-perfect numbers over many fights. Mid tiers (MT) split each tier number
     * in three in 1.3.5-beta.11; each tier number keeps the same range of scores as before (tier 3 is 52-72).
     */
    public static final int[] TIER_MIN = {0, 9, 19, 28, 36, 44, 52, 59, 66, 73, 78, 83, 88, 92, 96};

    private static double lin(double v, double lo, double hi) { return Math.max(0, Math.min(1, (v - lo) / (hi - lo))); }

    private static int pct(double v) { return (int) Math.round(Math.max(0, Math.min(1, v)) * 100); }

    /**
     * A free hit (1.3.5): you were AFK or never fought back, so the fight says nothing about how you play. You
     * landed at most one hit and barely did anything else: under 4 swings, and no pots, gaps, crystals, shield
     * blocks, shots or utility worth counting. These don't count for Skill or Rank.
     */
    public static boolean freeHit(FightRecord f) {
        if (f == null) return false;
        int acted = f.swings + f.potsThrown + f.heals + f.crystalsPlaced + f.anchors + f.shieldBlocks
                + f.projShots + f.spearSwings + f.utilPlaced + f.smashTries;
        return f.hitsDealt <= 1 && acted < 4;
    }

    /** Fights for a kit (null = all), newest first, as the store keeps them. Free hits are left out (1.3.5). */
    public static List<FightRecord> fights(CoachMode kit) {
        List<FightRecord> out = new ArrayList<>();
        for (FightRecord f : Store.fights()) {
            if (kit != null && !kit.name().equals(f.mode)) continue;
            if (freeHit(f)) continue;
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
        return overall(sc, kitOf(f));
    }

    // ------------------------------------------------------------------ kit numbers, in words

    private static String ms(int sum, int n) { return n == 0 ? "-" : Math.round(sum / (double) n) + " ms"; }

    /** "54 / 38 ❤ per fight": estimated hearts dealt and hearts taken per fight, from fights that have the estimate. */
    public static String damageLine(Sums s) {
        if (s.dmgHits == 0 || s.fights == 0) return "-";
        return String.format("%.0f / %.0f \u2764 a fight", s.dealt / 2.0 / s.fights, s.damage / 2.0 / s.fights);
    }

    private static String of(int a, int b) { return b == 0 ? "-" : a + "/" + b; }

    /**
     * The numbers behind a kit's own skills, as label/value pairs in the order the skills show: the Profile page's
     * Totals and the Profile HUD read them from here. Empty for Sword and All kits.
     */
    public static java.util.List<String> kitTotals(CoachMode kit, Sums s) {
        java.util.List<String> o = new ArrayList<>();
        for (int i : visible(kit)) {
            switch (i) {
                case POTTING -> { o.add("Pots landed"); o.add(of(s.potsLanded, s.potsThrown)); o.add("Pots wasted"); o.add(of(s.potsWasted, s.potsThrown)); }
                case POT_SPEED -> { o.add("Pot speed"); o.add(ms(s.potMs, s.potMsN)); }
                case SHIELD -> {
                    o.add("Shield blocks"); o.add(String.valueOf(s.shieldBlocks));
                    o.add("Shield up"); o.add(s.fightTicks == 0 ? "-" : Math.round(s.shieldTicks * 100.0 / s.fightTicks) + "%");
                    o.add("Shield disabled"); o.add(String.valueOf(s.shieldLost));
                }
                case DAMAGE -> {
                    // sword kits show these in their own totals
                    if (!swordNumbers(kit)) { o.add("Damage dealt / taken"); o.add(damageLine(s)); }
                }
                case DISABLES -> { o.add("Disables"); o.add(of(s.disables, Math.max(s.disables, s.disableChances))); }
                case UTILITY -> { o.add("Utility landed"); o.add(of(s.utilLanded, s.utilPlaced)); }
                case HEALS -> { o.add("Gaps eaten"); o.add(String.valueOf(s.heals)); o.add("Gaps wasted"); o.add(of(s.healsWasted, s.heals)); }
                case ARMOUR -> {
                    o.add("Lowest armour"); o.add(s.armourLowN == 0 ? "-" : Math.round(s.armourLowSum / (double) s.armourLowN) + "% / fight");
                    o.add("Armour broken"); o.add(String.valueOf(s.armourBroke));
                    o.add("XP bottles"); o.add(String.valueOf(s.xpBottles));
                    o.add("Mended"); o.add(s.armourRepaired + "%");
                }
                case CRYSTALS -> {
                    o.add("Crystals placed / broken"); o.add(s.crystalsPlaced + " / " + s.crystalsBroken);
                    o.add("Place to break"); o.add(ms(s.crystalMs, s.crystalMsN));
                }
                case DTAPS -> { o.add("D-taps"); o.add(String.valueOf(s.dTaps)); }
                case ANCHORS -> { o.add("Anchors / charges"); o.add(s.anchors + " / " + s.anchorCharges); o.add("Anchor charge"); o.add(ms(s.anchorMs, s.anchorMsN)); }
                case TOTEMS -> { o.add("Pops dealt / taken"); o.add(s.popsDealt + " / " + s.popsTaken); o.add("Re-totem"); o.add(ms(s.retotemMs, s.retotemN)); }
                case MACE -> {
                    o.add("Smash hits"); o.add(of(s.smashHits, s.smashTries));
                    o.add("Avg fall"); o.add(s.smashHits == 0 ? "-" : String.format("%.1f blocks", s.fallSum / 10.0 / s.smashHits));
                    o.add("Highest fall"); o.add(s.fallMax == 0 ? "-" : String.format("%.1f blocks", s.fallMax / 10.0));
                    o.add("Breach hits"); o.add(String.valueOf(s.breachHits));
                    o.add("Wind charges"); o.add(String.valueOf(s.windCharges));
                }
                case STUN -> { o.add("Stun slams"); o.add(of(s.stunSlams, s.stunChances)); }
                case LUNGES -> { o.add("Spear hits"); o.add(of(s.spearHits, s.spearSwings)); o.add("Lunges landed"); o.add(of(s.lungeHits, s.lunges)); }
                case PROJECTILES -> { o.add("Bow and rod hits"); o.add(of(s.projHits, s.projShots)); }
                default -> { }
            }
        }
        if (kit != null && kit.has(CoachMode.Flag.PEARL)) { o.add("Pearls"); o.add(String.valueOf(s.pearls)); }
        return o;
    }

    /** Does this kit still use the sword numbers (accuracy, reach, crits...)? Crystal doesn't. */
    public static boolean swordNumbers(CoachMode kit) { return applies(AIM, kit); }

    /** One fight's kit numbers for the after-fight chat line, like "pots 6/8, 1 wasted"; "" for sword fights. */
    public static String kitChat(FightRecord r) {
        CoachMode kit = kitOf(r);
        if (kit == null) return "";
        java.util.List<String> out = new ArrayList<>();
        for (int i : visible(kit)) {
            switch (i) {
                case POTTING -> { if (r.potsThrown > 0) out.add("pots " + r.potsLanded + "/" + r.potsThrown + (r.potsWasted > 0 ? ", " + r.potsWasted + " wasted" : "")); }
                case POT_SPEED -> { if (r.potMsN > 0) out.add("pot " + Math.round(r.potMs / (double) r.potMsN) + " ms"); }
                case SHIELD -> { if (r.shieldBlocks > 0 || r.shieldLost > 0) out.add("blocked " + r.shieldBlocks + (r.shieldLost > 0 ? ", disabled " + r.shieldLost : "")); }
                case DISABLES -> { if (r.disables > 0) out.add("disables " + r.disables); }
                case ARMOUR -> { if (r.armourLow >= 0) out.add("armour " + r.armourLow + "%" + (r.xpBottles > 0 ? ", " + r.xpBottles + " xp" : "")); }
                case CRYSTALS -> { if (r.crystalsBroken > 0) out.add("crystals " + r.crystalsBroken + (r.crystalMsN > 0 ? " @ " + Math.round(r.crystalMs / (double) r.crystalMsN) + " ms" : "")); }
                case DTAPS -> { if (r.dTaps > 0) out.add("d-taps " + r.dTaps); }
                case ANCHORS -> { if (r.anchors > 0) out.add("anchors " + r.anchors); }
                case TOTEMS -> { if (r.popsDealt + r.popsTaken > 0) out.add("pops " + r.popsDealt + "-" + r.popsTaken); }
                case MACE -> { if (r.smashTries > 0) out.add("smashes " + r.smashHits + "/" + r.smashTries + (r.fallMax > 0 ? String.format(", top %.1f", r.fallMax / 10.0) : "")); }
                case STUN -> { if (r.stunSlams > 0) out.add("stun slams " + r.stunSlams); }
                case LUNGES -> { if (r.spearSwings > 0) out.add("spear " + r.spearHits + "/" + r.spearSwings + (r.lunges > 0 ? ", lunges " + r.lungeHits + "/" + r.lunges : "")); }
                case PROJECTILES -> { if (r.projShots > 0) out.add("bow/rod " + r.projHits + "/" + r.projShots); }
                case HEALS -> { if (r.heals > 0) out.add("gaps " + r.heals); }
                default -> { }
            }
        }
        return String.join(", ", out);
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
        /** All kits only: each kit you've played with its own tier, most fights first (empty for one kit). */
        public final List<KitTier> kits;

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
            List<KitTier> kt = kit == null ? kitTiers() : List.of();
            kits = kt;
            if (kit == null && !kt.isEmpty()) {
                // All kits (1.3.3-beta.14): the overall is every kit's own result combined, weighted by fights,
                // not sword skills scored over every fight
                overall = combined(fights);
                recentOverall = combined(fights.subList(0, Math.min(WINDOW, fights.size())));
                beforeOverall = fights.size() > WINDOW ? combined(fights.subList(WINDOW, Math.min(WINDOW * 2, fights.size()))) : -1;
            } else {
                overall = Profile.overall(sc, kit);
                recentOverall = Profile.overall(recent, kit);
                beforeOverall = before.fights > 0 ? Profile.overall(old, kit) : -1;
            }
            int lo = -1, hi = -1;
            for (int i : visible(kit)) {
                if (i == WINS) continue;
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
        String key = kit == null ? "" : kit.name();
        Snapshot s = CACHE.get(key);
        if (s != null) return s;
        if (kit == null) for (CoachMode m : CoachMode.values()) snapshot(m);   // each kit first: All kits combines them
        s = new Snapshot(kit, recent(kit));
        CACHE.put(key, s);
        return s;
    }

    /** One kit's own tier, MCTiers-style ("Sword LT4"). */
    public static final class KitTier {
        public final CoachMode kit;
        public final int fights, overall, recent, before;

        KitTier(CoachMode kit, int fights, int overall, int recent, int before) {
            this.kit = kit; this.fights = fights; this.overall = overall; this.recent = recent; this.before = before;
        }

        /** "Sword LT4". */
        public String label() { return kit.label + " " + tier(overall); }
    }

    /** Every kit you've played, with its own tier, most fights first. */
    public static List<KitTier> kitTiers() {
        List<KitTier> out = new ArrayList<>();
        for (CoachMode m : CoachMode.values()) {
            Snapshot s = snapshot(m);
            if (s.count() == 0 || s.overall < 0) continue;
            out.add(new KitTier(m, s.count(), s.overall, s.recentOverall, s.beforeOverall));
        }
        out.sort((a, b) -> b.fights - a.fights);
        return out;
    }

    /**
     * The fights' results combined over kits: each kit's own overall score from its fights in the list, weighted by
     * how many fights it has there. Fights from before kits were tagged are left out. -1 when none is tagged.
     */
    static int combined(List<FightRecord> fights) {
        java.util.Map<CoachMode, List<FightRecord>> by = new java.util.EnumMap<>(CoachMode.class);
        for (FightRecord f : fights) {
            CoachMode m = kitOf(f);
            if (m != null) by.computeIfAbsent(m, x -> new ArrayList<>()).add(f);
        }
        double sum = 0;
        int n = 0;
        for (var e : by.entrySet()) {
            int o = Profile.overall(sum(e.getValue(), 0, e.getValue().size()).scores(), e.getKey());
            if (o < 0) continue;
            sum += o * (double) e.getValue().size();
            n += e.getValue().size();
        }
        return n == 0 ? -1 : (int) Math.round(sum / n);
    }

    /** "Sword LT4, Crystal HT5, UHC LT3": your kit tiers, most-played first (at most {@code max}). */
    public static String kitTierLine(int max) {
        List<KitTier> l = kitTiers();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size() && i < max; i++) b.append(i == 0 ? "" : ", ").append(l.get(i).label());
        return b.toString();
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

    /** 0 (LT5) to 14 (HT1), or -1 for no score. */
    public static int tierIndex(int score) {
        if (score < 0) return -1;
        int t = 0;
        while (t < TIERS.length - 1 && score >= TIER_MIN[t + 1]) t++;
        return t;
    }

    /**
     * After a fight (before it's saved): the same numbers the Profile page will show once it is, for the kit the
     * fight was tagged with. The headline is the kit's rank and the points this fight gave or took (1.3.5), then
     * the skill score: the overall tier over all your fights in that kit, with how this
     * fight moved it; then your last 10 against the 10 before (the page's arrows); then your best and weakest skill.
     */
    public static String afterFight(FightRecord r) {
        CoachMode kit = kitOf(r);
        if (kit == null) kit = CoachMode.current();
        if (freeHit(r)) {
            Rank.record(r);
            return "Free hit (you didn't fight back): not counted for your " + kit.label + " Rank or Skill.";
        }
        List<FightRecord> prev = recent(kit);
        prev.remove(r);
        List<FightRecord> now = new ArrayList<>(prev.size() + 1);
        now.add(r);
        now.addAll(prev);
        Snapshot was = new Snapshot(kit, prev), is = new Snapshot(kit, now);
        // 1.3.5: the rank (Valorant-style points) leads; the skill score follows
        Rank.record(r);
        int kitsPlayed = 1;
        for (KitTier t : kitTiers()) if (t.kit != kit) kitsPlayed++;
        String rank = Rank.line(kit.label + " Rank:", kit, r.start)
                + (r.result == FightRecord.WIN || r.result == FightRecord.LOSS ? "" : " (no result, not ranked)");
        String overallRank = kitsPlayed < 2 ? "" : " | " + Rank.line("Overall", null, r.start);
        if (is.overall < 0) return rank + overallRank + ".";
        int a = is.overall, b = was.overall;
        String change = b < 0 ? "" : a > b ? " (+" + (a - b) + ")" : a < b ? " (" + (a - b) + ")" : " (no change)";
        String lastTen = is.recentOverall < 0 || is.count() < 2 ? ""
                : " | last " + Math.min(WINDOW, is.count()) + ": " + tier(is.recentOverall) + " " + is.recentOverall
                + (is.hasTrend() ? " " + trend(is.recentOverall, is.beforeOverall) : "");
        String tail = is.best < 0 ? "" : " | best " + SKILLS[is.best] + " " + tier(is.sc[is.best])
                + ", weakest " + SKILLS[is.weakest] + " " + tier(is.sc[is.weakest]);
        return rank + overallRank + " | Skill " + tier(a) + " (" + a + "/100)" + change + lastTen + tail + ".";
    }
}
