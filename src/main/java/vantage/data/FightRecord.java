package vantage.data;

import vantage.replay.Arena;
import vantage.ui.Theme;

/**
 * One saved fight: its stats, and the recording the replays are built from. Field names are the
 * saved file's keys (config/vantage/notebook.json); renaming one would lose that data in old saves.
 */
public final class FightRecord {
    public static final int ENDED = 0, WIN = 1, LOSS = 2;

    public String opponent = "";
    public String opponentUuid;          // for the opponent's skin in the 3D replay
    public long start;
    public long durationMs;
    public int result;

    // stats
    public int hitsDealt, swings, misses, crits, sprints, threeBlock, taken;
    public int bestCombo, bestStreak;
    public double reachAvg, reachMax, damageTaken;
    public double damageDealt;           // estimated damage you dealt, in half-hearts (1.3.3-beta.17 on)
    public int dmgHits, chargeSum;       // hits the estimate covers, and their attack charge in % summed
    public int sweeps;                   // sweep hits: charged sword hits from the ground, no sprint, no crit (1.3.3-beta.18 on)
    // 1.3.4-beta.1: W-taps and S-taps after your hits (Taps); 0 in older fights (tapHits 0 = not tracked)
    public int tapHits, taps, wTaps, sTaps, tapsOnTime, tapsKept, crowded;
    // 1.3.4-beta.4: ticks you were fighting them in range, and ticks your crosshair was on their hitbox (0 = not tracked)
    public int trackTicks, trackOn;
    public double missReachAvg, missReachMax;
    public int overReach;
    // the opponent's reach on hits they landed on you, ping-corrected (OppReach); 0 in fights before 1.3
    public int oppReachN, oppLongHits;
    public double oppReachAvg, oppReachMax;
    public int resetsOk, resetsTried;
    public int[] resetMs;                // each jump reset attempt: jump time minus hit time, in ms (negative = early)
    public int intervalAvg;
    public int[] aim = new int[4];       // center, edge, high, low

    // hit registration (Optimizer page)
    public int regOk, regFail, regCooldown, regDelay;

    // Where the fight happened. Local only: removed from shared pages.
    public String dimension;
    public double originX, originY, originZ;

    // Recording, one sample per tick (null for fights whose replay was dropped)
    public int[] t;
    public float[] px, py, pz, ox, oy, oz;
    public short[] pyaw, oyaw;
    public float[] ppitch, opitch, phead, ohead;
    public byte[] fl;                    // Track.F_* flags per sample
    public float[] ph, oh;               // your health and theirs per sample, in half-hearts, -1 unknown (1.3.4-beta.8 on)
    public byte[] pi, oi;                // held item per sample, index into items (-1 = empty)
    public String[] items;
    public int[] hudAt;                  // your HUD each time it changed: sample index (1.3.5-beta.14 on)
    public String[] hud;                 // ... and the HUD there (ReplayHud line: hotbar, hunger, XP, armour)
    public String[] pGear, oGear;        // armour and off-hand at the start
    public Extra[] extras;               // other players near the fight
    public String arena;                 // file in config/vantage/arenas with the fight's blocks
    public int[] et;                     // event times
    public byte[] ek;                    // 0 hit, 1 taken, 2 miss, 3 jump reset ok, 4 jump reset failed
    public byte[] eq;                    // hit tier (HitQuality) for hits
    public float[] er;                   // reach for hits
    public String review;
    // 1.3.2-beta.8: kit, hit heatmap, distance spread and coach reads, for the skill profile
    public String mode;                  // CoachMode name picked when the fight ended (null on older fights)
    public int[] heat;                   // your hits on their hitbox: 8 rows (head to feet) x 5 columns (your left to right)
    public int[] reachHist;              // your hits by distance: <2, 2-2.5, 2.5-2.8, 2.8-3, 3+
    public int firstWon, firstTotal, deflects, oppCrits, oppJumpResets, oppResetChances, autopilot;
    public int[] tipT, tipColor;          // live coach tips during the fight: ms from the start, colour (1.3.2-beta.24 on)
    public String[] tipText;
    public int[] tipKind;                // per tip: coach topic (low 4 bits) + Coach.K_* flags (1.3.2-beta.28 on)
    public String[] tipFam;              // per tip: its family, e.g. "reset:late" (1.3.2-beta.28 on)
    public String breakdown, profileLine; // the after-fight breakdown and profile lines from chat (1.3.2-beta.28 on)
    public int tipsFollowed, tipsIgnored;   // coach tips settled this fight (1.3.2-beta.22 on)
    public float minHp = -1;
    // 1.3.2-beta.9: every swing's spot on their hitbox silhouette, and accuracy by the angle you saw their box at
    public short[] dots;                 // u*100, v*100, hit (1/0) per swing; u -1..1 across, v 0..1 feet to head
    public int[] angleHits, angleSwings; // flat (<12 deg), angled, corner (30-45 deg)
    public String workOn;                // live coaching: what to practise after this fight (wins and losses)                // live coaching: the decision that most likely lost this fight (losses only)
    // 1.3.3-beta.8: shield, utility and heals (ShieldCoach), 0 in older fights
    public int disables, disableChances, swordIntoShield, disableFollow, swapMs, swapN, delayPunish, shieldLost;
    public int utilPlaced, utilLanded, utilPunished, stunWebs, drains, badWater;
    public int heals, healsHit, healsWasted, healsInFace, preGap, preGapChances;
    public byte[] eg;                    // your hits: did the server register them? 0 unknown, 1 yes, 2 ghost hit, 3 their hit cooldown (HitReg.REG_*)

    // 1.3.3-beta.9: kit numbers for the Profile's kit skills (KitStats); 0 on older fights
    public int potsThrown, potsLanded, potsWasted, potMs, potMsN;          // healing pots; potMs: swap-to-throw time, summed
    public int shieldBlocks, shieldTicks, fightTicks;                      // hits your shield blocked, ticks it was up, fight ticks
    public int armourLow = -1, armourBroke, armourRepaired, xpBottles;     // lowest armour durability %, pieces broken, % mended
    public int crystalsPlaced, crystalsBroken, crystalMs, crystalMsN, dTaps; // crystalMs: place-to-break, summed
    public int anchors, anchorCharges, anchorMs, anchorMsN;                // anchorMs: place-to-charge, summed
    public int popsDealt, popsTaken, retotemMs, retotemN;                  // totem pops; retotemMs: pop to totem back in hand, summed
    public int maceHits, smashHits, smashTries, fallSum, fallMax, breachHits, stunSlams, stunChances, windCharges; // fall in tenths of a block
    public int spearSwings, spearHits, lunges, lungeHits;
    public int projShots, projHits;                                        // your arrows and rod casts, and the ones that hit
    public int pearls;
    /** Ended by a teleport or vanish alone, confirmed after a wait (no death or kill message) (1.3.6-beta.5). */
    public boolean weakEnd;

    public transient volatile Arena arenaLive;
    /** The arena being built and written on the IO thread right after the fight; null once done or released. */
    public transient volatile java.util.concurrent.Future<Arena> arenaJob;
    public transient Object[] liveGearYou, liveGearOpp; // exact item stacks, this session only

    /** Another player near the fight, sampled with the fighters. Absent samples have X_PRESENT clear. */
    public static final class Extra {
        public static final int X_PRESENT = 1, X_SWING = 2, X_CROUCH = 4, X_HURT = 8;
        public String name, uuid;
        public String[] gear;
        public float[] x, y, z, pitch, head;
        public short[] yaw;
        public byte[] fl, item;
    }

    public boolean hasReplay() { return t != null && t.length >= 2 && px != null && ox != null; }

    public boolean has3d() {
        return hasReplay() && py != null && oy != null && py.length == t.length && dimension != null;
    }

    public void dropReplay() {
        t = null; px = null; py = null; pz = null; ox = null; oy = null; oz = null;
        pyaw = null; oyaw = null; ppitch = null; opitch = null; phead = null; ohead = null; ph = null; oh = null;
        fl = null; pi = null; oi = null; items = null; hudAt = null; hud = null; pGear = null; oGear = null; extras = null;
        et = null; ek = null; eq = null; er = null; eg = null;
        liveGearYou = null; liveGearOpp = null;
        Arena.delete(arena);
        arena = null;
        arenaLive = null;
        arenaJob = null;
    }

    public String resultText() { return result == WIN ? "WIN" : result == LOSS ? "LOSS" : "ENDED"; }

    public int resultColor() { return result == WIN ? Theme.GOOD : result == LOSS ? Theme.BAD : Theme.DIM; }

    public int accuracy() { return swings <= 0 ? -1 : (int) Math.round(hitsDealt * 100.0 / swings); }

    public String aimText() {
        int[] a = aim == null ? new int[4] : aim;
        return "C" + a[0] + " E" + a[1] + " H" + a[2] + " L" + a[3];
    }

    /** Cycles ENDED, WIN, LOSS (for correcting a result by hand). */
    public void cycleResult() { result = result == ENDED ? WIN : result == WIN ? LOSS : ENDED; }
}
