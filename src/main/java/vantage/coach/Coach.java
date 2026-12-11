package vantage.coach;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import vantage.combat.FightTracker;
import vantage.combat.HitSounds;
import vantage.compat.Mc;
import vantage.config.Prefs;
import vantage.data.FightRecord;
import vantage.replay.ReplayActor;
import vantage.ui.Theme;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Live gamesense coaching. Reads only what you could see or hear yourself: players in view (or close
 * enough to hear their footsteps), what they hold and use, projectiles they throw, the blocks around you,
 * the tab list, and your own health, armour and inventory. Nothing hidden (inventories, other players'
 * health) is ever read, so nothing here gives information a player couldn't already have.
 *
 * Prompts go to the Coach panel. After a lost fight it names the decision that most likely led to it.
 */
public final class Coach {
    private Coach() {}

    // topics, matching the focus choices (0 = everything)
    public static final int T_READS = 1, T_EDGE = 2, T_ENGAGE = 3, T_THIRD = 4, T_DISENGAGE = 5, T_MECH = 6, T_REVIEW = 9;

    /** One line on the Coach panel. */
    public record Prompt(String text, int color, long at, int topic, long lifeMs, String family) {
        public float alpha(long now) {
            long age = now - at;
            if (age < 0 || age > lifeMs) return 0;
            if (age < 150) return age / 150f;
            if (age > lifeMs - 600) return (lifeMs - age) / 600f;
            return 1;
        }
    }

    private static final ArrayDeque<Prompt> PROMPTS = new ArrayDeque<>();
    private static final Map<String, Long> COOLDOWN = new HashMap<>();
    /** Keys said with no cooldown: each is shown once (until the next fight). */
    private static final Set<String> ONCE = new HashSet<>();
    private static long lastMechAt, lastTipAt;

    // ------------------------------------------------------------------ what you've seen others do

    /** What you've seen one player use: heals and pearls, counted this session and in the current fight. */
    public static final class Reads {
        public int gaps, pots, splashes, pearls, pops;          // this session
        public int fGaps, fPots, fSplashes, fPearls, fPops;     // this fight
        boolean hadTotem;
        public long lastPearlAt, lastHealAt;
        boolean wasUsing;
        int useTicks;
        boolean useCounted;

        public int fightHeals() { return fGaps + fPots + fSplashes; }

        void fightReset() { fGaps = fPots = fSplashes = fPearls = fPops = 0; }
    }

    private static final Map<UUID, Reads> READS = new HashMap<>();
    private static final Set<Integer> SEEN_PROJECTILES = new HashSet<>();

    public static Reads reads(Player p) { return p == null ? null : READS.get(p.getUUID()); }

    // ------------------------------------------------------------------ live state for the panel

    public static int myGaps, myPots, mySplashes, myPearls, myTotems;   // in your own inventory
    private static int myPops;                               // this fight
    private static boolean myHadTotem;
    public static int myArmorPct = -1;                        // worst piece, -1 when no armour
    public static int myArmorPieces;
    public static int allies, tabCount;
    public static Player nearestEnemy;
    public static double nearestEnemyDist;
    private static int myHealsUsed;                          // this fight
    private static boolean myWasUsing;
    private static int myUseTicks;

    // session tallies for the focus mode
    public static int tallyHeals, tallyEdgeFights, tallyUnfavoured, tallyThird, tallyLate;

    // ------------------------------------------------------------------ sword: your own mechanics

    /** Your spacing right now: distance from your eyes' column to the edge of their hitbox, about what reach measures. */
    public static double spacing = -1;
    /** Ticks this fight spent too close, in range, and out of range. */
    public static int closeTicks, goodTicks, farTicks;
    /** +1 for each of your hits, -1 for each hit you took, over the last 3 seconds. */
    private static final ArrayDeque<long[]> MOMENTUM = new ArrayDeque<>();
    private static int seenHits, seenTaken;
    private static long seenResetAt;
    private static int lateResets, earlyResets, noResetHits;
    private static long lastTakenAt, resetCheckFor;
    private static int momentumLow;                       // lowest momentum this fight
    private static int prevCombo, combosStarted, combosBroken, combosDropped;
    // what the opponent does to you, read from what you see
    private static int oppCombo, maxOppCombo, oppCrits, oppCritRun, oppJumpResets, oppResetChances;
    private static int oppCritsSinceReset;
    private static int watchOppReset;                    // ticks left to see them jump after your hit
    private static boolean oppWasGrounded;
    private static double prevOppYs = Double.NaN, prevMeX = Double.NaN, prevMeZ, prevOppX = Double.NaN, prevOppZ;
    private static int straightTicks, strafeLeftTicks, strafeRightTicks, sameSideTicks, lastSide;
    private static int oppLeftTicks, oppRightTicks;
    private static int seenMisses, seenOverReach, aimMisses, comboSwingBack;
    private static int seenSprints, seenThreeBlock;
    private static int newHits, newTaken;
    // more reads for the sword situations
    private static boolean prevOppSwinging2, meWasAirborne, ledMomentum;
    private static final ArrayDeque<Long> OPP_SWINGS = new ArrayDeque<>();
    // 1.3.2-beta.5: hit timing, delay combos, exchanges, rhythm, ping, height
    private static int weakHits, weakRun, groundedComboHits, airComboHits, earlyComboHits, delayedComboHits;
    private static int exchangesWon, exchangesLost, exchangeIdx, heightUp, heightDown, oppOpenCrit;
    private static boolean exchangeOpen;
    private static long lastExchangeAt, lastOppSwingAt, prevComboHitAt;
    private static final int[] OPP_GAPS = new int[8];
    private static int oppGapN, oppGapHead;
    // 1.3.2-beta.6: deflections, punish crits, knockback read, momentum when hit, flyouts
    private static int deflects, punishCrits, kbWatch, kbN, flyouts, slowHitsTaken, strafeHitsTaken, risingHitsTaken;
    private static int fallingSprintHits, sprintHitsSeen, masteredSkips;

    // read by Adapt to check whether a tip was followed
    public static int deflects() { return deflects; }
    /** 0 equal, 1 you hit last, 2 they hit last. */
    public static int moState() { return moState; }
    public static int exchangesLost() { return exchangesLost; }
    public static int oppJumpResets() { return oppJumpResets; }
    public static int oppResetChances() { return oppResetChances; }
    public static int oppCrits() { return oppCrits; }
    public static double kbRead() { return kbN == 0 ? -1 : kbSum / kbN; }
    static int behindHitBack() { return behindHitBack; }
    static int weakHits() { return weakHits; }
    static int autopilotSwings() { return autopilotSwings; }
    static int fallingTotal() { return fallingTotal; }
    static int earlyResets() { return earlyResets; }
    static int slowOrStrafeHits() { return slowTotal + strafeTotal; }
    static int risingTotal() { return risingTotal; }
    public static int exchangesWon() { return exchangesWon; }
    // 1.3.2-beta.7: momentum timing (Redisgreen) and the full analysis
    private static int moState, moStateTicks, autopilotSwings, autopilotRun, behindHitBack, behindHitAgain, equalExchanges, equalWon;
    private static int slowTotal, strafeTotal, risingTotal, fallingTotal, flyoutTotal, deflectsGiven;
    private static float minHp;
    private static double prevSpacingMo = -1;
    private static int seenOverMo, seenTakenMo;
    private static double kbStart, kbSum, vrPrevX = Double.NaN, vrPrevZ, vrPrevY, vrMx, vrMz, vrDy;
    private static int seenCrits, airHitsTaken, knockOutOfRange, prevOverReach2;
    private static long prevMyHitAt;
    private static int zone = -1, zoneCandidate = -1, zoneTicks;
    private static boolean comboTimedOut;
    public static final double SPACE_CLOSE = 2.2, SPACE_FAR = 3.2;

    /** Recent hits minus hits taken (last 3 s): above 0 you're on top. */
    public static int momentum() {
        long cut = System.currentTimeMillis() - 3000;
        while (!MOMENTUM.isEmpty() && MOMENTUM.peekFirst()[0] < cut) MOMENTUM.pollFirst();
        int m = 0;
        for (long[] e : MOMENTUM) m += (int) e[1];
        return m;
    }

    /** Share of this fight's time spent in good spacing, or -1 before there's anything to say. */
    public static int spacingPct() {
        int total = closeTicks + goodTicks + farTicks;
        return total < 20 ? -1 : goodTicks * 100 / total;
    }

    // ------------------------------------------------------------------ fight state for the review

    private static double fightX, fightZ;
    private static float startHealth;
    private static int startArmorPct;
    private static boolean edgeWarnedThisFight, backOffWarned, chaseWarned, habitWarned;
    private static long backOffAt;
    private static float backOffHealth;
    private static double maxChase;
    private static int healAfterPressure;
    private static int higherTicks, fightTicks;
    private static long lastUnfavouredAt;
    private static String thirdName;
    private static long thirdAt;
    private static double thirdClosest;

    // the last 30 s, one entry per tick: your health, Y, and whether you were by an edge / void / lava
    private static final int HIST = 600;
    private static final float[] hHealth = new float[HIST];
    private static final double[] hY = new double[HIST];
    private static final byte[] hEdge = new byte[HIST];
    private static final long[] hTime = new long[HIST];
    private static int hHead, hCount;

    private static final int E_NONE = 0, E_DROP = 1, E_VOID = 2, E_LAVA = 3;
    private static int edgeKind;
    private static String edgeDir = "";
    private static int edgeDist;
    private static int tick;
    private static boolean wasDead;
    private static long lastFightEndAt;

    /** Distances to players a second ago, to tell who is coming toward you. */
    private static final Map<UUID, double[]> DIST = new HashMap<>();
    /** Last time each player was perceivable (seen, or close enough to hear). */

    public static String lastReview;
    public static long lastReviewAt;

    // ------------------------------------------------------------------ prompts

    /** Only the coaching that fits the gamemode you picked. */
    private static boolean topicOn(int topic) { return mode().covers(topic); }

    /**
     * Shows a prompt, without spamming: a cooldown of 0 means once per key; otherwise the key's family (the key
     * without a trailing count) waits cooldownMs. The same text never shows twice at once, and a newer prompt of
     * the same family replaces the older one. Mechanics tips, which come from conditions that stay true for a
     * while, wait at least 10 s per tip and 3 s between any two, with at most two on screen.
     */
    // Kept for the coach replay: every tip of the fight, the ones shown live and the ones the screen had no room
    // for (panel filters, tip limits, Few), with its kind (topic + K_* flags) and family.
    private static final java.util.List<Integer> TIP_T = new java.util.ArrayList<>(), TIP_COL = new java.util.ArrayList<>(), TIP_KIND = new java.util.ArrayList<>();
    private static final java.util.List<String> TIP_TEXT = new java.util.ArrayList<>(), TIP_FAM = new java.util.ArrayList<>();
    /** Flags on a kept tip, above the 4 topic bits. */
    public static final int K_HIDDEN = 16, K_DANGER = 32, K_BEFORE = 64, K_FOLLOWED = 128, K_IGNORED = 256;
    /** Tips from the 10 s before a fight opened (engage checks, reads), copied in when it starts. */
    private record Kept(long at, String text, int color, int kind, String family) {}
    private static final ArrayDeque<Kept> BEFORE = new ArrayDeque<>();
    private static final Map<String, Long> KEPT_AT = new HashMap<>();
    private static final Set<String> KEPT_ONCE = new HashSet<>();

    /** Keeps a tip for the replay: each family once per its cooldown (at least 5 s), the same text never twice in 6 s. */
    private static void keep(String key, String family, boolean once, long cooldownMs, int topic, String text, int color, int flags) {
        if (topic == T_REVIEW) return;
        long now = System.currentTimeMillis();
        if (once) {
            if (!KEPT_ONCE.add(key)) return;
        } else {
            Long last = KEPT_AT.get(family);
            if (last != null && now - last < Math.max(5000, cooldownMs)) return;
        }
        KEPT_AT.put(family, now);
        int kind = (topic & 15) | flags;
        if (!FightTracker.active()) {
            BEFORE.addLast(new Kept(now, text, color, kind, family));
            while (!BEFORE.isEmpty() && (now - BEFORE.peekFirst().at() > 10000 || BEFORE.size() > 12)) BEFORE.removeFirst();
            return;
        }
        if (TIP_T.size() >= 400) return;
        int t = (int) (now - FightTracker.start);
        for (int i = TIP_T.size() - 1; i >= 0 && t - TIP_T.get(i) < 6000; i--) {
            if (!TIP_TEXT.get(i).equals(text)) continue;
            if ((flags & K_HIDDEN) == 0) TIP_KIND.set(i, TIP_KIND.get(i) & ~K_HIDDEN);   // it did show live after all
            return;
        }
        TIP_T.add(t);
        TIP_TEXT.add(text);
        TIP_COL.add(color);
        TIP_KIND.add(kind);
        TIP_FAM.add(family);
    }

    /** Adapt settled a tip: you did what it said, or didn't. Marked in the replay with the tip it was about. */
    static void tipSettled(String family, boolean followed) {
        if (!FightTracker.active() || TIP_T.size() >= 400) return;
        for (int i = TIP_FAM.size() - 1; i >= 0; i--) {
            if (!TIP_FAM.get(i).equals(family) || (TIP_KIND.get(i) & (K_FOLLOWED | K_IGNORED | K_HIDDEN)) != 0) continue;
            TIP_T.add((int) (System.currentTimeMillis() - FightTracker.start));
            TIP_TEXT.add(TIP_TEXT.get(i));
            TIP_COL.add(followed ? Theme.GOOD : Theme.WARN);
            TIP_KIND.add((TIP_KIND.get(i) & 15) | (followed ? K_FOLLOWED : K_IGNORED));
            TIP_FAM.add(family);
            return;
        }
    }

    static void say(String key, long cooldownMs, int topic, String text, int color, boolean danger) {
        if (!topicOn(topic)) return;
        long now = System.currentTimeMillis();
        String family = key.replaceAll(":\\d+$", "");
        if (!Kit.fits(family, mode())) return;   // only coaching that fits this kit (Kit matrix)
        boolean counted = !family.equals(key);
        boolean urgent = key.startsWith("urgent:");
        boolean zoneTip = key.equals("zone");
        int amount = Prefs.Coach.AMOUNT.i();   // 0 few, 1 normal, 2 lots
        int flags = danger || urgent ? K_DANGER : 0;
        boolean once = counted || cooldownMs <= 0;
        // not shown live (no room on screen, or switched off on the panel): still kept for the coach replay
        if (topic == T_MECH && !liveTip(key, amount)) { keep(key, family, once, cooldownMs, topic, text, color, flags | K_HIDDEN); return; }
        if (!vantage.hud.Hud.COACH.allows(family)) { keep(key, family, once, cooldownMs, topic, text, color, flags | K_HIDDEN); return; }
        if (topic == T_MECH && !zoneTip) {
            long min = urgent ? (amount == 0 ? 6000 : amount == 1 ? 5000 : 4000) : (amount == 0 ? 10000 : amount == 1 ? 7000 : 4500);
            cooldownMs = Math.max(cooldownMs, min);
            if (amount == 2 && !counted && cooldownMs > 15000) cooldownMs = 15000;   // Lots: no tip waits more than 15 s to come back
        }
        if (topic == T_MECH && !urgent && !zoneTip) {
            boolean room = now - lastMechAt >= (amount == 0 ? 3000 : amount == 1 ? 2000 : 1200);
            if (room) {
                int onScreen = 0;
                for (Prompt p : PROMPTS) if (p.topic() == T_MECH && !p.family().equals(family)) onScreen++;
                room = onScreen < (amount == 0 ? 2 : 3);
            }
            if (!room) { keep(key, family, once, cooldownMs, topic, text, color, flags | K_HIDDEN); return; }
        }
        if (topic == T_MECH && !zoneTip && !counted && cooldownMs > 0) {
            cooldownMs = (long) (cooldownMs * Math.min(Adapt.cooldownScale(family), amount == 2 ? 1.5 : 3));
            // you've got this one: Few shows it 1 time in 3, Normal 1 in 2, Lots every time
            if (!urgent && amount < 2 && Adapt.mastered(family) && (++masteredSkips % (amount == 0 ? 3 : 2)) != 0) {
                keep(key, family, once, cooldownMs, topic, text, color, flags | K_HIDDEN);
                return;
            }
        }
        if (counted || cooldownMs <= 0) {
            // a count prompt (2nd heal, 3rd pop) shows once per count, replacing the last one rather than stacking
            if (!ONCE.add(key)) return;
        } else {
            Long last = COOLDOWN.get(family);
            if (last != null && now - last < cooldownMs) return;
            COOLDOWN.put(family, now);
        }
        for (Prompt p : PROMPTS) if (p.text().equals(text)) return;
        PROMPTS.removeIf(p -> p.family().equals(family));
        long life = vantage.hud.Hud.COACH.tipMs();
        PROMPTS.addFirst(new Prompt(text, color, now, topic, topic == T_REVIEW ? Math.max(12000, life * 2) : life, family));
        if ((topic == T_MECH || topic == T_READS) && !zoneTip) lastTipAt = now;
        KEPT_ONCE.remove(key);
        KEPT_AT.remove(family);
        keep(key, family, once, cooldownMs, topic, text, color, flags);   // shown live: kept for the coach replay
        if (topic == T_MECH) {
            lastMechAt = now;
            Adapt.shown(family, momentum());
        }
        while (PROMPTS.size() > Math.max(4, vantage.hud.Hud.COACH.maxTips())) PROMPTS.removeLast();
        if (danger && Prefs.Coach.SOUND.on()) HitSounds.play(7, 0.6f);
    }

    /**
     * Live sword coaching follows the moment, not each hit: what to do at the distance you're at, plus the
     * situations that need an answer now (comboed, crit out, they jump in, back off, spam or wait, momentum
     * flips, low and behind). Numbers about your hits are saved for the "work on" after the fight.
     */
    private static boolean liveTip(String key, int amount) {
        if (amount > 0) return true;   // Normal and Lots: every tip can show live, each on its own cooldown
        return key.equals("zone") || key.startsWith("urgent:") || key.startsWith("air:in") || key.startsWith("read:")
                || key.startsWith("chase:") || key.startsWith("mom:flip") || key.startsWith("reset:theirs") || key.startsWith("reset:land") || key.startsWith("jr:") || key.startsWith("plan:")
                || key.startsWith("delay:") || key.startsWith("ping:")
                || key.startsWith("shield:lost") || key.startsWith("shield:sword") || key.startsWith("shield:disabled") || key.startsWith("shield:follow")
                || key.startsWith("gap:hit") || key.startsWith("util:webbed") || key.startsWith("util:theywater") || key.startsWith("util:stun") || key.startsWith("style:")
                || key.startsWith("gap:cancel") || key.startsWith("slam:miss") || key.startsWith("pot:face") || key.startsWith("mend:time") || key.startsWith("setup:");
    }

    /** Prompts still on screen, newest first. */
    public static List<Prompt> prompts() {
        long now = System.currentTimeMillis();
        PROMPTS.removeIf(p -> now - p.at() > p.lifeMs());
        return new ArrayList<>(PROMPTS);
    }

    public static boolean busy() {
        return !prompts().isEmpty() || FightTracker.active() || nearestEnemy != null;
    }

    // ------------------------------------------------------------------ tick

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            PROMPTS.clear();
            nearestEnemy = null;
            READS.clear();
            DIST.clear();
            SEEN_PROJECTILES.clear();
            hCount = 0;
            return;
        }
        if (vantage.session.SessionPlayer.active() != null) return;
        tick++;
        Player me = mc.player;
        long now = System.currentTimeMillis();

        readSelf(me);
        if (tick % 10 == 0) readInventory(me);
        readPlayers(mc, me, now);
        readProjectiles(mc, me, now);
        if (tick % 4 == 0) readEdges(mc, me);
        if (tick % 1200 == 0) COOLDOWN.values().removeIf(t -> now - t > 120000);

        // history
        hHealth[hHead] = me.getHealth();
        hY[hHead] = me.getY();
        hEdge[hHead] = (byte) edgeKind;
        hTime[hHead] = now;
        hHead = (hHead + 1) % HIST;
        hCount = Math.min(hCount + 1, HIST);

        if (FightTracker.active()) fightTick(me, now);
        try {
            ShieldCoach.tick(me, now);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("shield coach tick failed", t);
        }
        try {
            GuideCoach.tick(me, now);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("guide coach tick failed", t);
        }

        boolean dead = me.isDeadOrDying() || me.getHealth() <= 0;
        if (dead && !wasDead && !FightTracker.active() && now - lastFightEndAt > 3000) {
            // killed without a fight being tracked (you never hit back): still worth a review
            String why = review(null, me);
            if (why != null) deliverReview(why, null);
        }
        wasDead = dead;
    }

    private static void readSelf(Player me) {
        boolean using = me.isUsingItem();
        if (using && isHeal(me.getUseItem())) {
            if (!myWasUsing) myUseTicks = 0;
            if (++myUseTicks == 20 && FightTracker.active()) myHealsUsed++;
        }
        myWasUsing = using;
        boolean totem = holdsTotem(me);
        if (myHadTotem && !totem && FightTracker.active()) myPops++;
        myHadTotem = totem;
    }

    private static boolean holdsTotem(Player p) {
        return p.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.TOTEM_OF_UNDYING) || p.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.TOTEM_OF_UNDYING);
    }

    public static CoachMode mode() { return CoachMode.current(); }

    /** Does the current kit score this Profile skill? (Kit matrix, 1.3.3-beta.13.) */
    private static boolean k(int skill) { return Kit.has(skill, mode()); }

    private static boolean melee() { return Kit.melee(mode()); }

    private static void readInventory(Player me) {
        int g = 0, p = 0, s = 0, e = 0, tot = 0;
        try {
            var inv = me.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.isEmpty()) continue;
                if (st.is(Items.GOLDEN_APPLE) || st.is(Items.ENCHANTED_GOLDEN_APPLE)) g += st.getCount();
                else if (st.is(Items.POTION)) p += st.getCount();
                else if (st.is(Items.SPLASH_POTION)) s += st.getCount();
                else if (st.is(Items.ENDER_PEARL)) e += st.getCount();
                else if (st.is(Items.TOTEM_OF_UNDYING)) tot += st.getCount();
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("coach inventory read failed", t);
        }
        myGaps = g;
        myPots = p;
        mySplashes = s;
        myPearls = e;
        myTotems = tot;

        int worst = 101, pieces = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack st = me.getItemBySlot(slot);
            if (st.isEmpty()) continue;
            pieces++;
            if (st.isDamageableItem() && st.getMaxDamage() > 0) {
                worst = Math.min(worst, 100 - st.getDamageValue() * 100 / st.getMaxDamage());
            }
        }
        myArmorPieces = pieces;
        myArmorPct = pieces == 0 ? -1 : worst > 100 ? 100 : worst;
        try {
            var conn = Minecraft.getInstance().getConnection();
            tabCount = conn == null ? 0 : conn.getOnlinePlayers().size();
        } catch (Throwable t) {
            tabCount = 0;
        }
    }

    private static boolean isHeal(ItemStack s) {
        return s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE) || s.is(Items.POTION);
    }

    private static boolean ignored(Player p, Player me) {
        return p == me || p.isRemoved() || p.isSpectator() || p instanceof ReplayActor;
    }

    /** Could you see or hear this player right now? */
    private static boolean perceivable(Player me, Player p, double d) {
        if (p.isInvisible()) return d <= 6 && !p.isCrouching();
        if (me.hasLineOfSight(p)) return true;
        // footsteps carry about a dozen blocks; sneaking is silent
        return d <= 12 && !p.isCrouching() && (p.getDeltaMovement().horizontalDistanceSqr() > 1e-4 || !p.onGround());
    }

    private static void readPlayers(Minecraft mc, Player me, long now) {
        Player opp = FightTracker.active() ? FightTracker.target() : null;
        Player nearest = null;
        double nearestD = Double.MAX_VALUE;
        int allyCount = 0;
        for (Player p : mc.level.players()) {
            if (ignored(p, me)) continue;
            double d = p.distanceTo(me);
            boolean ally = p.isAlliedTo(me);
            if (ally) {
                if (d <= 24) allyCount++;
                continue;
            }
            double[] prev = DIST.computeIfAbsent(p.getUUID(), u -> new double[]{d, now});
            boolean coming = false;
            if (now - (long) prev[1] >= 1000) {
                coming = prev[0] - d >= 1.5;
                prev[0] = d;
                prev[1] = now;
            } else {
                coming = prev[0] - d >= 1.5;
            }
            // nothing below looks further than 48 blocks: skip the line-of-sight ray for everyone else. In a
            // full lobby this was a ray of up to 128 blocks for every player, every tick, on the game thread.
            if (d > 48) continue;
            boolean sense = perceivable(me, p, d);

            if (sense && d <= 48) watchUse(p, me, now, p == opp, d);
            if (!sense) continue;

            if (d < nearestD && d <= 16) { nearest = p; nearestD = d; }

            if (opp != null && p != opp && d <= Prefs.Coach.THIRD_RANGE.i() && Prefs.Coach.THIRD.on() && (coming || d <= 10)) {
                if (thirdName == null || !thirdName.equals(p.getName().getString())) {
                    thirdName = p.getName().getString();
                    thirdAt = now;
                    thirdClosest = d;
                }
                thirdClosest = Math.min(thirdClosest, d);
                String where = direction(me, p.getX(), p.getZ());
                say("third:" + p.getUUID(), 12000, T_THIRD, "Third player: " + p.getName().getString() + ", "
                        + Math.round(d) + " blocks " + where + (coming ? ", coming in" : "") + ". Reposition or finish fast.", Theme.BAD, true);
                if (COOLDOWN.getOrDefault("third:" + p.getUUID(), 0L) == now) tallyThird++;
            }

            if (opp == null && Prefs.Coach.ENGAGE.on() && (d <= 5 || coming && d <= 12) && armed(p)) engageCheck(me, p, d, now);
        }
        allies = allyCount;
        nearestEnemy = nearest;
        nearestEnemyDist = nearestD;
        if (tick % 200 == 0) DIST.keySet().removeIf(u -> mc.level.getPlayerByUUID(u) == null);
    }

    /** Holding something to fight with (so players walking past in a lobby don't count). */
    private static boolean armed(Player p) {
        String id = vantage.replay.ReplayItems.mainHandId(p);
        if (id == null) return false;
        for (String w : new String[]{"sword", "axe", "mace", "spear", "bow", "trident", "end_crystal", "splash_potion", "golden_apple"}) {
            if (id.contains(w)) return !id.contains("pickaxe");
        }
        return false;
    }

    /** Is a fight with this player in your favour? Says why not, if it isn't. */
    private static void engageCheck(Player me, Player p, double d, long now) {
        List<String> why = new ArrayList<>();
        float hp = me.getHealth();
        if (hp < Prefs.Coach.LOW_HEALTH.i()) why.add(String.format("%.1f ❤", hp / 2.0));
        if (myArmorPct >= 0 && myArmorPct < Prefs.Coach.LOW_ARMOR.i()) why.add("worn armour");
        int theirPieces = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!p.getItemBySlot(slot).isEmpty()) theirPieces++;
        }
        if (theirPieces > myArmorPieces) why.add("less armour than them");
        if (p.getY() - me.getY() >= 2.5) why.add("they have high ground");
        int others = 0;
        for (Player o : Minecraft.getInstance().level.players()) {
            if (o == p || ignored(o, me) || o.isAlliedTo(me)) continue;
            double od = o.distanceTo(me);
            if (od <= 16 && perceivable(me, o, od)) others++;
        }
        if (others > 0) why.add(others == 1 ? "another player close" : others + " other players close");
        if (why.isEmpty()) return;
        lastUnfavouredAt = now;
        say("engage:" + p.getUUID(), 15000, T_ENGAGE, "Not in your favour vs " + p.getName().getString() + ": "
                + String.join(", ", why) + ". Heal, regear or reposition first.", Theme.WARN, false);
    }

    /** Eating and drinking you can see (the item in their hand and the animation). */
    private static void watchUse(Player p, Player me, long now, boolean isOpp, double d) {
        Reads r = READS.computeIfAbsent(p.getUUID(), u -> new Reads());
        CoachMode m = mode();
        boolean using = p.isUsingItem();
        ItemStack use = using ? p.getUseItem() : ItemStack.EMPTY;
        boolean gapUse = use.is(Items.GOLDEN_APPLE) || use.is(Items.ENCHANTED_GOLDEN_APPLE);
        boolean counts = gapUse ? m.has(CoachMode.Flag.GAP) : use.is(Items.POTION) && m.has(CoachMode.Flag.DRINK);
        if (using && counts) {
            if (!r.wasUsing) { r.useTicks = 0; r.useCounted = false; }
            r.useTicks++;
            // count it once they've eaten or drunk long enough that it wasn't a feint
            if (!r.useCounted && r.useTicks >= 24) {
                r.useCounted = true;
                boolean gap = use.is(Items.GOLDEN_APPLE) || use.is(Items.ENCHANTED_GOLDEN_APPLE);
                if (gap) { r.gaps++; r.fGaps++; } else { r.pots++; r.fPots++; }
                r.lastHealAt = now;
                onHealSeen(p, r, isOpp, gap ? (use.is(Items.ENCHANTED_GOLDEN_APPLE) ? "an enchanted golden apple" : "a golden apple") : "a potion", now);
            }
        }
        r.wasUsing = using;

        // totem pops: the totem you saw in their hand is gone
        boolean totem = holdsTotem(p);
        if (m.has(CoachMode.Flag.TOTEM)) {
            if (r.hadTotem && !totem && isOpp) {
                r.pops++;
                r.fPops++;
                if (Prefs.Coach.READS.on()) {
                    tallyHeals++;
                    say("pop:" + p.getUUID() + ":" + r.fPops, 0, T_READS, p.getName().getString() + " popped a totem (" + r.fPops
                            + " this fight). Pressure now, while they re-totem.", Theme.GOOD, false);
                }
            }
        }
        r.hadTotem = totem;
        if (!isOpp || !Prefs.Coach.READS.on()) return;

        if (m.has(CoachMode.Flag.SHIELD) && p.isBlocking()) {
            say("read:shield", 6000, T_READS, p.getName().getString()
                    + " is shielding. Hit the shield with an axe to disable it, or wait it out.", Theme.INFO, false);
        }
        String held = vantage.replay.ReplayItems.mainHandId(p);
        if (m.has(CoachMode.Flag.MACE) && p.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.MACE)
                && p.getY() - me.getY() >= 3 && Math.hypot(p.getX() - me.getX(), p.getZ() - me.getZ()) <= 6) {
            say("mace:" + p.getUUID(), 3000, T_READS, "Mace drop: " + p.getName().getString()
                    + " is above you with a mace. Move sideways now.", Theme.BAD, true);
        }
        if (m.has(CoachMode.Flag.SPEAR) && held != null && held.contains("spear")) {
            say("spear:" + p.getUUID() + ":" + FightTracker.start, 600000, T_READS, p.getName().getString()
                    + " has a spear out. It out-reaches you: close in fast or stay out of its line.", Theme.INFO, false);
        }
    }

    private static void onHealSeen(Player p, Reads r, boolean isOpp, String what, long now) {
        if (!isOpp || !Prefs.Coach.READS.on()) return;
        tallyHeals++;
        int n = r.fightHeals();
        say("heal:" + p.getUUID() + ":" + n, 0, T_READS, p.getName().getString() + " used " + what
                + " (" + n + (n == 1 ? " heal" : " heals") + " seen this fight). One fewer left.", Theme.INFO, false);
        // habit: healing right after you pressure them
        if (now - FightTracker.lastHitAt < 2500) {
            if (++healAfterPressure >= 2 && !habitWarned) {
                habitWarned = true;
                say("habit:" + p.getUUID(), 0, T_READS, "Habit: they heal right after you pressure them. Expect it and keep the pressure on.", Theme.accent(), false);
            }
        }
    }

    /** Splash potions and pearls, from the projectiles you can see leave a player's hand. */
    private static void readProjectiles(Minecraft mc, Player me, long now) {
        AABB box = me.getBoundingBox().inflate(40);
        List<Entity> seen;
        try {
            seen = mc.level.getEntitiesOfClass(Entity.class, box, e -> e instanceof Projectile);
        } catch (Throwable t) {
            return;
        }
        Set<Integer> live = new HashSet<>();
        Player opp = FightTracker.active() ? FightTracker.target() : null;
        for (Entity e : seen) {
            live.add(e.getId());
            if (!SEEN_PROJECTILES.add(e.getId())) continue;
            String type = typeId(e);
            CoachMode m = mode();
            boolean pearl = type.equals("minecraft:ender_pearl") && m.has(CoachMode.Flag.PEARL);
            boolean splash = (type.equals("minecraft:splash_potion") || type.equals("minecraft:lingering_potion") || type.equals("minecraft:potion")) && m.has(CoachMode.Flag.SPLASH);
            boolean wind = type.equals("minecraft:wind_charge") && m.has(CoachMode.Flag.WIND);
            if (!pearl && !splash && !wind) continue;
            if (!(((Projectile) e).getOwner() instanceof Player owner)) continue;
            // a potion thrown down at your own feet is a heal
            boolean selfPot = splash && owner.getXRot() >= 50;
            if (owner == me) {
                if (selfPot && FightTracker.active()) myHealsUsed++;
                continue;
            }
            if (ignored(owner, me) || owner.isAlliedTo(me)) continue;
            double d = owner.distanceTo(me);
            if (!perceivable(me, owner, d) && !me.hasLineOfSight(e)) continue;
            Reads r = READS.computeIfAbsent(owner.getUUID(), u -> new Reads());
            boolean isOpp = owner == opp;
            if (wind) {
                if (isOpp && Prefs.Coach.READS.on()) say("wind:" + owner.getUUID(), 2000, T_READS, owner.getName().getString()
                        + " used a wind charge. A mace smash may follow: don't stand under them.", Theme.WARN, false);
                continue;
            }
            if (pearl) {
                r.pearls++;
                r.fPearls++;
                r.lastPearlAt = now;
                if (isOpp && Prefs.Coach.READS.on()) {
                    // toward you or away?
                    var v = e.getDeltaMovement();
                    double tx = me.getX() - owner.getX(), tz = me.getZ() - owner.getZ();
                    boolean toward = v.x * tx + v.z * tz > 0;
                    say("pearl:" + owner.getUUID() + ":" + r.fPearls, 0, T_READS, toward
                            ? owner.getName().getString() + " pearled in. Be ready where it lands."
                            : owner.getName().getString() + " pearled away. That pearl is spent: they can't escape that way again right away.",
                            Theme.INFO, false);
                }
            } else {
                // only count splashes thrown at their own feet (a heal), not ones thrown at you
                if (!selfPot) continue;
                r.splashes++;
                r.fSplashes++;
                r.lastHealAt = now;
                onHealSeen(owner, r, isOpp, "a splash potion", now);
            }
        }
        SEEN_PROJECTILES.retainAll(live);
    }

    /** "minecraft:ender_pearl" and so on; the field names of entity types differ between versions, ids don't. */
    private static String typeId(Entity e) {
        try {
            return String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
        } catch (Throwable t) {
            return "";
        }
    }

    // ------------------------------------------------------------------ terrain

    private static final int[][] DIRS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    private static void readEdges(Minecraft mc, Player me) {
        var level = mc.level;
        int fx = (int) Math.floor(me.getX()), fy = (int) Math.floor(me.getY() + 0.01), fz = (int) Math.floor(me.getZ());
        int minY = level.getMinY();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int worst = E_NONE, worstDist = 0;
        int[] worstDir = null;
        for (int[] dir : DIRS) {
            for (int dist = 1; dist <= 2; dist++) {
                int x = fx + dir[0] * dist, z = fz + dir[1] * dist;
                int kind = E_NONE;
                // lava at your level or just below
                for (int dy = -1; dy <= 0; dy++) {
                    if (level.getFluidState(pos.set(x, fy + dy, z)).is(FluidTags.LAVA)) kind = E_LAVA;
                }
                if (kind == E_NONE && !solid(level, pos.set(x, fy, z)) && !solid(level, pos.set(x, fy - 1, z))) {
                    int drop = 0;
                    boolean landed = false;
                    for (int y = fy - 1; y >= Math.max(minY, fy - 64); y--) {
                        BlockState st = level.getBlockState(pos.set(x, y, z));
                        if (st.getFluidState().is(FluidTags.LAVA)) { kind = E_LAVA; landed = true; break; }
                        if (solid(level, pos) || !st.getFluidState().isEmpty()) { landed = true; break; }
                        drop++;
                    }
                    if (!landed) kind = E_VOID;
                    else if (kind == E_NONE && drop >= 5) kind = E_DROP;
                }
                if (kind > worst || kind == worst && kind != E_NONE && dist < worstDist) {
                    worst = kind;
                    worstDist = dist;
                    worstDir = dir;
                }
                if (kind != E_NONE) break;   // the nearer block in this direction already says it
            }
        }
        edgeKind = worst;
        edgeDist = worstDist;
        edgeDir = worstDir == null ? "" : direction(me, fx + 0.5 + worstDir[0] * 2, fz + 0.5 + worstDir[1] * 2);
        if (worst == E_NONE || !Prefs.Coach.EDGES.on()) return;
        boolean danger = FightTracker.active() || nearestEnemy != null && nearestEnemyDist <= 8;
        if (!danger) return;
        String what = worst == E_VOID ? "Void" : worst == E_LAVA ? "Lava" : "Big drop";
        say("edge:" + worst, 6000, T_EDGE, what + " " + edgeDir + " (" + worstDist + (worstDist == 1 ? " block" : " blocks")
                + "). Move the fight away from it before trading.", worst == E_DROP ? Theme.WARN : Theme.BAD, true);
        if (FightTracker.active() && !edgeWarnedThisFight) {
            edgeWarnedThisFight = true;
            tallyEdgeFights++;
        }
    }

    private static boolean solid(net.minecraft.world.level.Level level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** "ahead", "behind you", "to your left", "to your right", from where you're facing. */
    static String direction(Player me, double x, double z) {
        double dx = x - me.getX(), dz = z - me.getZ();
        double yaw = Math.toRadians(me.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);        // forward
        double ahead = dx * fx + dz * fz;
        double right = dx * -fz + dz * fx;                     // right = forward rotated 90 degrees clockwise
        if (Math.abs(ahead) >= Math.abs(right)) return ahead >= 0 ? "ahead" : "behind you";
        return right >= 0 ? "to your right" : "to your left";
    }

    // ------------------------------------------------------------------ during a fight

    /** Called by FightTracker when a fight opens. */
    public static void onFightStart(Player target) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        fightX = mc.player.getX();
        fightZ = mc.player.getZ();
        startHealth = mc.player.getHealth();
        TIP_T.clear();
        TIP_TEXT.clear();
        TIP_COL.clear();
        TIP_KIND.clear();
        TIP_FAM.clear();
        KEPT_AT.clear();
        KEPT_ONCE.clear();
        // what the coach said in the run-up (engage checks, reads), at the start of the replay
        long nowStart = System.currentTimeMillis();
        for (Kept k : BEFORE) {
            if (nowStart - k.at() > 10000) continue;
            TIP_T.add(0);
            TIP_TEXT.add(k.text());
            TIP_COL.add(k.color());
            TIP_KIND.add(k.kind() | K_BEFORE);
            TIP_FAM.add(k.family());
        }
        BEFORE.clear();
        startArmorPct = myArmorPct;
        edgeWarnedThisFight = backOffWarned = chaseWarned = habitWarned = false;
        backOffAt = 0;
        maxChase = 0;
        healAfterPressure = 0;
        higherTicks = fightTicks = 0;
        myHealsUsed = 0;
        myPops = 0;
        spacing = -1;
        closeTicks = goodTicks = farTicks = 0;
        MOMENTUM.clear();
        seenHits = seenTaken = 0;
        seenResetAt = vantage.hud.HudEvents.lastResetAt;
        lateResets = earlyResets = noResetHits = 0;
        lastTakenAt = resetCheckFor = 0;
        momentumLow = 0;
        prevCombo = combosStarted = combosBroken = combosDropped = 0;
        oppCombo = maxOppCombo = oppCrits = oppCritRun = oppJumpResets = oppResetChances = oppCritsSinceReset = 0;
        watchTicks = comboAtHit = oppResetTimingSum = oppComboResets = oppComboChances = oppResetStreak = oppMissStreak = 0;
        lastOppResetAt = 0;
        oppRingN = oppRingHead = 0;
        watchOppReset = 0;
        prevOppYs = Double.NaN;
        prevMeX = Double.NaN;
        prevOppX = Double.NaN;
        straightTicks = strafeLeftTicks = strafeRightTicks = sameSideTicks = lastSide = 0;
        oppLeftTicks = oppRightTicks = 0;
        seenMisses = seenOverReach = aimMisses = comboSwingBack = 0;
        seenSprints = seenThreeBlock = 0;
        prevOppSwinging2 = meWasAirborne = ledMomentum = false;
        weakHits = weakRun = groundedComboHits = airComboHits = earlyComboHits = delayedComboHits = 0;
        exchangesWon = exchangesLost = exchangeIdx = heightUp = heightDown = oppOpenCrit = 0;
        exchangeOpen = false;
        lastExchangeAt = lastOppSwingAt = prevComboHitAt = 0;
        oppGapN = oppGapHead = 0;
        fallingSprintHits = sprintHitsSeen = 0;
        moState = moStateTicks = autopilotSwings = autopilotRun = behindHitBack = behindHitAgain = equalExchanges = equalWon = 0;
        slowTotal = strafeTotal = risingTotal = fallingTotal = flyoutTotal = deflectsGiven = 0;
        minHp = mc.player.getHealth();
        prevSpacingMo = -1;
        seenOverMo = FightTracker.overReach;
        seenTakenMo = 0;
        deflects = punishCrits = kbWatch = kbN = flyouts = slowHitsTaken = strafeHitsTaken = risingHitsTaken = 0;
        kbStart = kbSum = 0;
        vrPrevX = Double.NaN;
        OPP_SWINGS.clear();
        seenCrits = airHitsTaken = knockOutOfRange = 0;
        prevOverReach2 = FightTracker.overReach;
        prevMyHitAt = 0;
        zone = zoneCandidate = -1;
        QUIET_SHOWN.clear();
        zoneTicks = 0;
        comboTimedOut = false;
        thirdName = null;
        thirdAt = 0;
        ONCE.clear();
        Adapt.fightStart();
        ShieldCoach.fightStart(mc.player);
        GuideCoach.fightStart(mc.player);
        if (System.currentTimeMillis() - lastUnfavouredAt < 10000) tallyUnfavoured++;
        Reads r = reads(target);
        if (r != null) r.fightReset();
        else if (target != null) READS.put(target.getUUID(), new Reads());
    }

    private static void fightTick(Player me, long now) {
        Player opp = FightTracker.target();
        fightTicks++;
        if (opp != null && !opp.isRemoved() && opp.getY() - me.getY() >= 1.5) higherTicks++;
        double chase = Math.hypot(me.getX() - fightX, me.getZ() - fightZ);
        maxChase = Math.max(maxChase, chase);
        if (mode().covers(T_MECH)) {
            swordTick(me, opp, now);
            Adapt.tick(now, momentum());
            if (fightTicks == 30) {
                String focus = Adapt.focusLine();
                if (focus != null) say("plan:focus", 0, T_MECH, focus, Theme.accent(), false);
            }
        }

        generalTick(me, opp, now);
        quietTip(me, now);
        if (!Prefs.Coach.DISENGAGE.on()) return;
        float hp = me.getHealth();
        boolean behind = FightTracker.taken > FightTracker.hits || FightTracker.advantage() < -0.2;
        if (!backOffWarned && hp < Prefs.Coach.LOW_HEALTH.i() && behind && FightTracker.taken >= 3) {
            backOffWarned = true;
            backOffAt = now;
            backOffHealth = hp;
            say("backoff", 0, T_DISENGAGE, String.format("Back off now: %.1f ❤ and losing the trade. Break line of sight, heal, come back.", hp / 2.0),
                    Theme.BAD, true);
        }
        if (backOffWarned && hp >= Prefs.Coach.LOW_HEALTH.i() + 4) backOffWarned = false;  // healed up: may warn again
        if (!chaseWarned && chase > 24 && FightTracker.direction == FightTracker.Direction.BACKWARD) {
            chaseWarned = true;
            say("chase", 0, T_DISENGAGE, "You've chased " + Math.round(chase) + " blocks. Let them go or reset; chasing runs you into others.",
                    Theme.WARN, false);
        }
    }

    private static boolean oppWasEating;
    /** Advice lines already shown as quiet-moment tips this fight. */
    private static final java.util.Set<String> QUIET_SHOWN = new java.util.HashSet<>();

    /**
     * When the fight goes quiet (no tip for a few seconds), shows one line from your gamemode's advice, picked for
     * the moment: behind, low, opening, ahead, or the distance you're at. Each line shows once per fight.
     */
    private static void quietTip(Player me, long now) {
        int amount = Prefs.Coach.AMOUNT.i();
        if (amount == 0 || fightTicks < 40) return;
        if (now - Math.max(lastTipAt, FightTracker.start) < (amount == 1 ? 7000 : 4000)) return;
        CoachMode m = mode();
        int mom = momentum();
        boolean low = me.getHealth() < Prefs.Coach.LOW_HEALTH.i();
        boolean behind = mom < 0 || FightTracker.taken >= FightTracker.hits + 3;
        boolean ahead = mom >= 2 || FightTracker.hits >= FightTracker.taken + 3;
        String[] groups;
        if (low) groups = new String[]{"When you're low", "Healing", "Heals", "Escape", "Escapes", "Totems", "Defence"};
        else if (FightTracker.elapsed() < 5000) groups = new String[]{"Opening", "Openers", "Fight plan", "Engaging"};
        else if (behind) groups = new String[]{"When they're on top", "Shield fights", "Momentum (Redisgreen)", "Momentum timing", "Jump reset strategy", "Defence", "Deflections"};
        else if (ahead) groups = new String[]{"Finishing", "Disables", "Combos", "Crits and combos", "Pressure", "Your hits"};
        else if (zone == 0) groups = new String[]{"Distance", "Spacing", "Crits", "Crits and combos"};
        else if (zone == 1) groups = new String[]{"Your hits", "Hit timing", "Hit timing and delay combos", "Delay combos", "Exchanges", "Deflections"};
        else if (zone == 2 || zone == 3) groups = new String[]{"Distance", "Spacing", "Exchanges", "Reading them", "Reading", "Their jump resets", "Knockback"};
        else groups = new String[]{"Mid fight", "Disables", "Webs and lava", "Draining", "Matchups", "Positioning", "Resources", "Fight plan", "Position and ping", "Mace", "Spear", "Axe", "Shield",
                    "Crystals", "Pearls", "Void", "Blocks", "Utility", "Terrain", "Third players"};
        String pick = pickAdvice(m, groups);
        if (pick == null) pick = pickAdvice(m, new String[]{"Mid fight", "Melee", "Quick reminders", "From the videos", "Movement", "Advanced",
                "Reading them", "Positioning", "Resources"});
        if (pick == null) pick = pickAdvice(m, null);
        if (pick == null) return;
        String text = pick.substring(pick.indexOf('|') + 1);
        lastTipAt = now;   // even if the panel filters it, wait before trying again
        QUIET_SHOWN.add(pick);
        say("plan:tip", 1, m.covers(T_MECH) ? T_MECH : T_READS, "Tip: " + text, Theme.accent(), false);
    }

    /** A random advice line from the first of these groups that still has one not shown this fight (any group if null). */
    private static String pickAdvice(CoachMode m, String[] groups) {
        List<String> fits = new ArrayList<>();
        if (groups == null) {
            for (String a : m.advice()) if (!QUIET_SHOWN.contains(a)) fits.add(a);
        } else {
            for (String g : groups) for (String a : m.advice()) if (a.startsWith(g + "|") && !QUIET_SHOWN.contains(a)) fits.add(a);
        }
        return fits.isEmpty() ? null : fits.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(fits.size()));
    }

    /** Advice for every mode with heals, totems or maces: punish their heal, heal yourself, use your height. */
    private static void generalTick(Player me, Player opp, long now) {
        CoachMode m = mode();
        boolean oppOk = opp != null && !opp.isRemoved();
        double d = oppOk ? opp.distanceTo(me) : 99;

        // they're eating or drinking: slowed and not swinging
        boolean eating = oppOk && opp.isUsingItem() && isHeal(opp.getUseItem());
        if (eating && !oppWasEating && m.heals() && d <= 10) {
            say("plan:eat", 6000, T_READS, d <= 4 ? "They're healing in your range. Hit now: they're slowed and can't swing."
                    : "They're healing " + Math.round(d) + " blocks away. Rush in now, before they finish.", Theme.GOOD, false);
        }
        oppWasEating = eating;

        // you're low and still have heals
        float hp = me.getHealth();
        if (m.heals() && hp < Prefs.Coach.LOW_HEALTH.i() && (myGaps + mySplashes + myPots) > 0 && !me.isUsingItem()) {
            String what = m.has(CoachMode.Flag.SPLASH) && mySplashes > 0 ? mySplashes + " pots" : myGaps > 0 ? myGaps + " gaps" : myPots + " drinks";
            say("plan:heal", 10000, T_DISENGAGE, String.format("%.1f \u2764 with %s left. Make space, break line of sight, then heal.", hp / 2.0, what), Theme.WARN, false);
        }

        // you popped a totem
        if (m.has(CoachMode.Flag.TOTEM) && myPops > 0 && !holdsTotem(me) && myTotems > 0) {
            say("plan:retotem:" + myPops, 0, T_READS, "You popped. Re-totem now and back off before trading again (" + myTotems + " left).", Theme.BAD, true);
        }

        // you have height with a mace
        if (m.has(CoachMode.Flag.MACE) && oppOk && me.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.MACE)
                && me.getY() - opp.getY() >= 3 && Math.hypot(me.getX() - opp.getX(), me.getZ() - opp.getZ()) <= 5) {
            say("plan:smash", 5000, T_READS, "You have the height and a mace. Line up over them and drop.", Theme.GOOD, false);
        }

        // they pearled away and are far: probably low
        Reads r = reads(opp);
        if (oppOk && r != null && r.lastPearlAt > 0 && now - r.lastPearlAt < 4000 && d > 15) {
            say("plan:pearled", 15000, T_READS, "They pearled out, probably to heal. Follow only if it's safe; otherwise heal and regear too.", Theme.INFO, false);
        }
    }

    /** Spacing, jump resets, reach, crits and momentum, with prompts when one of them slips. */
    private static void swordTick(Player me, Player opp, long now) {
        // spacing
        if (opp != null && !opp.isRemoved()) {
            double dx = opp.getX() - me.getX(), dz = opp.getZ() - me.getZ();
            spacing = Math.max(0, Math.hypot(dx, dz) - opp.getBbWidth() / 2);
            if (spacing < SPACE_CLOSE) closeTicks++;
            else if (spacing <= SPACE_FAR) goodTicks++;
            else if (spacing <= 6) farTicks++;
        } else {
            spacing = -1;
        }

        // momentum: new hits and hits taken since last tick
        int hits = FightTracker.hits, taken = FightTracker.taken;
        newHits = hits - seenHits;
        newTaken = taken - seenTaken;
        for (int i = seenHits; i < hits; i++) MOMENTUM.addLast(new long[]{now, 1});
        for (int i = seenTaken; i < taken; i++) MOMENTUM.addLast(new long[]{now, -1});
        if (taken > seenTaken) { lastTakenAt = now; resetCheckFor = now; }
        seenHits = hits;
        seenTaken = taken;
        int mom = momentum();
        momentumLow = Math.min(momentumLow, mom);

        // jump resets: each new attempt, and hits taken with no attempt at all
        long resetAt = vantage.hud.HudEvents.lastResetAt;
        vantage.combat.JumpResets.Attempt a = vantage.hud.HudEvents.lastReset;
        if (resetAt != seenResetAt && a != null) {
            seenResetAt = resetAt;
            if (a.result() == vantage.combat.JumpResets.Result.LATE) {
                lateResets++;
                say("reset:late", 4000, T_MECH, "Jump reset late (+" + a.deltaMs() + " ms). Jump the moment you get hit, not after.", Theme.WARN, false);
            } else if (a.result() == vantage.combat.JumpResets.Result.EARLY) {
                earlyResets++;
                say("reset:early", 4000, T_MECH, "Jump reset early (" + a.deltaMs() + " ms). Wait for the hit, then jump.", Theme.WARN, false);
            }
        }
        if (resetCheckFor > 0 && now - resetCheckFor > 600) {
            boolean tried = vantage.hud.HudEvents.lastResetAt >= resetCheckFor - 100;
            resetCheckFor = 0;
            if (!tried) noResetHits++;
            if (noResetHits >= 3 && FightTracker.resetsTried == 0) {
                say("reset:none", 15000, T_MECH, "You've taken " + taken + " hits without jump resetting. Jump as you're hit to cut the knockback.", Theme.WARN, false);
            }
        }

        // your combo: how it starts, grows and ends
        int combo = FightTracker.combo;
        if (combo >= 3 && prevCombo < 3) combosStarted++;
        if (combo >= 5) {
            say("combo:" + combo, 0, T_MECH, combo + "-hit combo. Hold it: w-tap each hit and strafe with them so they can't turn.", Theme.GOOD, false);
        }
        if (prevCombo >= 3 && combo == 0 && taken > 0) {
            combosBroken++;
            say("combo:broken", 10000, T_MECH, "Your " + prevCombo + "-hit combo was broken by their hit. After each hit, w-tap so they land out of their reach.",
                    Theme.WARN, false);
        }
        if (prevCombo >= 3 && combo >= prevCombo && !comboTimedOut && !FightTracker.comboLive()) {
            comboTimedOut = true;
            combosDropped++;
            say("combo:dropped", 10000, T_MECH, "You let a " + prevCombo + "-hit combo go. Sprint back in after the knockback instead of waiting.",
                    Theme.WARN, false);
        }
        if (combo < prevCombo || combo > prevCombo) comboTimedOut = combo >= 3 && !FightTracker.comboLive();
        prevCombo = combo;
        if (hits >= 10 && FightTracker.bestCombo <= 2) {
            say("combo:none", 20000, T_MECH, "You're trading hit for hit (best combo " + FightTracker.bestCombo
                    + "). Hit first, then w-tap so your next hit lands before theirs.", Theme.WARN, false);
        }

        // spacing prompts
        distanceAdvice(opp, now, mom);
        if (FightTracker.overReach >= 3) {
            say("space:far", 20000, T_MECH, "Swinging out of range (" + FightTracker.overReach
                    + " misses past 3 blocks). Wait for them to step in, then hit.", Theme.WARN, false);
        }

        // reach
        if (hits >= 6 && hits % 3 == 0 && FightTracker.reachAvg() < 2.5) {
            say("reach:short", 12000, T_MECH, String.format("Your hits land at %.2f on average: you're letting them in. Hit first at 2.8 to 3.", FightTracker.reachAvg()),
                    Theme.WARN, false);
        }
        if (FightTracker.oppReachN >= 3 && FightTracker.oppReachAvg() - FightTracker.reachAvg() > 0.25 && hits >= 3) {
            say("reach:outreached", 15000, T_MECH, String.format("They out-reach you (%.2f vs your %.2f). Step in on their whiff, don't walk into their hit.",
                    FightTracker.oppReachAvg(), FightTracker.reachAvg()), Theme.WARN, false);
        }

        // crits
        if (hits >= 8 && FightTracker.crits == 0) {
            say("crit:none", 20000, T_MECH, "No crits yet. When they back off or you get a free hit, jump and hit on the way down.", Theme.INFO, false);
        } else if (FightTracker.crits > 0 && hits >= 6 && FightTracker.crits * 100 / hits >= 35) {
            say("crit:good", 30000, T_MECH, "Crits " + FightTracker.crits + "/" + hits + ". Good, keep timing them on the way down.", Theme.GOOD, false);
        }

        // momentum
        situations(me, opp, now, hits, taken, mom);
        timingAndReads(me, opp, now, hits, taken, mom);
        videoReads(me, opp, now, mom);
        momentumTiming(me, opp, now);
        if (mom >= 3) {
            say("mom:you", 5000, T_MECH, "Your momentum: " + mom + " hits. Keep w-tapping and stay on them.", Theme.GOOD, false);
        }
    }



    /**
     * One of your hits on a player, as you swung it: whether the sword was charged, and whether they were on
     * the ground (able to jump reset) when it landed. Called from Combat after FightTracker has counted it.
     */
    public static void onMyHit(Player target, vantage.combat.HitQuality q) {
        if (!FightTracker.active()) return;
        long now = System.currentTimeMillis();
        if (q == vantage.combat.HitQuality.WEAK) { weakHits++; weakRun++; } else weakRun = 0;
        if (FightTracker.combo >= 2 && prevComboHitAt > 0) {
            if (target.onGround()) groundedComboHits++; else airComboHits++;
            long gap = now - prevComboHitAt;
            if (gap < 560) earlyComboHits++; else if (gap >= 650 && gap <= 1000) delayedComboHits++;
        }
        prevComboHitAt = now;
        // Theobald's rule: a sprint hit on a falling player keeps them on their downward path, with little knockback
        if (q.sprint()) {
            sprintHitsSeen++;
            if (!target.onGround() && target.getY() - target.yo < -0.05) { fallingSprintHits++; fallingTotal++; }
        }
        // deflection: a sprint hit right after they hit you; punish crit: a crit off the knockback they gave you
        if (lastTakenAt > 0 && now - lastTakenAt < 600 && q.sprint()) deflects++;
        if (lastTakenAt > 0 && now - lastTakenAt < 900 && q.crit()) punishCrits++;
        // how far this hit pushes them: measured 8 ticks later
        if ((q.sprint() || q.crit()) && spacing >= 0) { kbWatch = 8; kbStart = spacing; }
    }

    /**
     * Hit timing and delay combos, who wins the first hit of each exchange, their swing rhythm, ping from the
     * tab list, height, and how they open. Everything here comes from what you can see on screen.
     */
    private static void timingAndReads(Player me, Player opp, long now, int hits, int taken, int mom) {
        boolean oppOk = opp != null && !opp.isRemoved();

        // --- hit timing: swinging before the sword recharges
        boolean retreating = FightTracker.direction == FightTracker.Direction.BACKWARD && spacing > 3;
        if (weakRun >= 2 && !retreating) {
            weakRun = 0;
            say("delay:weak", 12000, T_MECH, "You're hitting before your sword recharges (" + weakHits
                    + " weak hits). Let the cooldown fill; save quick weak hits for catching someone running away.", Theme.WARN, false);
        }

        // --- delay combos: against resetters, hit them in the air instead of on the ground
        int resetPct = oppResetChances == 0 ? 0 : oppJumpResets * 100 / oppResetChances;
        if (oppResetChances >= 4 && resetPct >= 40 && groundedComboHits >= 3 && groundedComboHits > airComboHits * 2) {
            say("delay:combo", 15000, T_MECH, "They jump reset your combo. Delayed sprint hit: after 2 to 4 hits, pause slightly so their jump is mistimed and they get launched.",
                    Theme.INFO, false);
        }
        if (FightTracker.combo >= 3 && delayedComboHits >= 2 && airComboHits >= 2 && resetPct >= 30) {
            say("delay:good", 30000, T_MECH, "Delayed sprint hits are working: they jump early and get launched. Keep that rhythm.", Theme.GOOD, false);
        }
        if (FightTracker.combo >= 2 && earlyComboHits >= 4 && resetPct >= 40) {
            earlyComboHits = 0;
            say("delay:rush", 15000, T_MECH, "You're rushing combo hits into their resets. Count a beat after the cooldown fills, then hit.", Theme.WARN, false);
        }

        // --- exchanges: a burst of hits after a quiet spell. Who lands the first one?
        boolean act = newHits > 0 || newTaken > 0;
        if (act) {
            if (!exchangeOpen || now - lastExchangeAt > 1500) {
                exchangeOpen = true;
                exchangeIdx++;
                if (newHits > 0 && newTaken == 0) exchangesWon++;
                else if (newTaken > 0 && newHits == 0) {
                    exchangesLost++;
                    // how they open: a crit from the air
                    if (oppCritRun > 0) oppOpenCrit++;
                }
            }
            lastExchangeAt = now;
        } else if (exchangeOpen && now - lastExchangeAt > 1500) {
            exchangeOpen = false;
        }
        int ex = exchangesWon + exchangesLost;
        if (ex >= 4 && exchangesLost * 100 / ex >= 70) {
            say("plan:first", 20000, T_MECH, "They land the first hit in " + exchangesLost + " of " + ex
                    + " exchanges. Stop walking in: sit at 3.2 and let them step into your hit.", Theme.WARN, false);
        } else if (ex >= 4 && exchangesWon * 100 / ex >= 75 && mom <= 0) {
            say("plan:firstwon", 20000, T_MECH, "You win the first hit (" + exchangesWon + "/" + ex
                    + ") but lose the trade after. W-tap right after the opener so they can't hit back.", Theme.INFO, false);
        }
        if (oppOpenCrit >= 2) {
            say("read:opener", 30000, T_MECH, "Read: they open exchanges with a jump crit (" + oppOpenCrit
                    + " times). When they jump, s-tap back, then hit them as they land.", Theme.accent(), false);
        }

        // --- their swing rhythm: steady gaps between swings can be timed
        if (oppGapN >= 6 && FightTracker.elapsed() > 6000) {
            int sum = 0, min = Integer.MAX_VALUE, max = 0;
            for (int i = 0; i < oppGapN; i++) { sum += OPP_GAPS[i]; min = Math.min(min, OPP_GAPS[i]); max = Math.max(max, OPP_GAPS[i]); }
            int avg = sum / oppGapN;
            if (avg >= 450 && max - min <= 160) {
                say("read:rhythm", 30000, T_MECH, "Read: they swing on a steady beat (about every " + avg
                        + " ms). Step back just before their swing, then step in and hit while they recharge.", Theme.accent(), false);
            }
        }

        // --- ping from the tab list (both bars are visible to everyone)
        if (oppOk && FightTracker.elapsed() > 1500) {
            int mine = latency(me), theirs = latency(opp);
            if (mine > 0 && theirs > 0) {
                if (mine - theirs >= 50) {
                    say("ping:worse", 0, T_MECH, "Your ping is " + mine + " vs their " + theirs
                            + " ms. Give yourself extra space to rebuild momentum, and swing faster in trades: on high ping your hits stack before knockback lands.", Theme.WARN, false);
                } else if (theirs - mine >= 50) {
                    say("ping:better", 0, T_MECH, "Ping edge: " + mine + " vs their " + theirs
                            + " ms. You land first hits, but you also take knockback instantly: back out early instead of getting locked in combos. Ping is only a rough guide, so watch how they take knockback.", Theme.GOOD, false);
                } else if (mine <= 15 && theirs <= 15) {
                    say("ping:low", 0, T_MECH, "Both on very low ping: these fights come down to 3-block hits. Back out early when pressured and stun their rush with a timed hit.", Theme.INFO, false);
                }
            }
        }

        // --- height: who has the higher ground in range
        if (oppOk && spacing >= 0 && spacing < 4 && me.onGround() && opp.onGround()) {
            double dy = me.getY() - opp.getY();
            if (dy >= 0.9) { heightUp++; heightDown = 0; }
            else if (dy <= -0.9) { heightDown++; heightUp = 0; }
            else { heightUp = heightDown = 0; }
            if (heightUp == 30) say("plan:high", 20000, T_MECH, "You have the high ground. Stay on it: your hits come down on them and theirs land short.", Theme.GOOD, false);
            if (heightDown == 30) say("plan:low", 20000, T_MECH, "They're above you. Get off the low ground: strafe around to their level before trading.", Theme.WARN, false);
        }

        // --- they're out of range after your combo: re-engage on your terms
        if (FightTracker.combo >= 4 && spacing > 4 && now - FightTracker.lastHitAt > 700 && now - FightTracker.lastHitAt < 1500) {
            say("plan:recombo", 15000, T_MECH, "Combo ran them out of range. Don't sprint straight in: strafe, let them come to you, and start a new one with the first hit.",
                    Theme.INFO, false);
        }
    }

    /**
     * From Intel, Verniq and edgin: deflections and punish crits, how much knockback they take (knockback or
     * crits?), flyouts out of your combos, and your momentum when you get hit.
     */
    private static void videoReads(Player me, Player opp, long now, int mom) {
        boolean oppOk = opp != null && !opp.isRemoved();

        // --- knockback read (Verniq): how far do your hits push them?
        if (kbWatch > 0 && oppOk && spacing >= 0) {
            if (--kbWatch == 0) {
                double gain = spacing - kbStart;
                kbSum += gain;
                kbN++;
                if (gain >= 3.0 && !opp.onGround()) { flyouts++; flyoutTotal++; }
                double avg = kbSum / kbN;
                if (kbN >= 4 && avg < 1.0) {
                    say("read:kb:low", 30000, T_MECH, String.format("Read: they take little knockback (about %.1f blocks a hit). Lean on crits, backed up by sprint hits.", Math.max(0, avg)),
                            Theme.accent(), false);
                } else if (kbN >= 4 && avg >= 2.0) {
                    say("read:kb:high", 30000, T_MECH, String.format("Read: they take big knockback (about %.1f blocks a hit). Go for sprint hits and combos.", avg),
                            Theme.accent(), false);
                }
            }
        }
        if (flyouts >= 2) {
            flyouts = 0;
            say("plan:flyout", 15000, T_MECH, "They fly out of your combo. Sprint sweep: skip the sprint reset on the next hit so the low knockback keeps them close, or lunge after them.",
                    Theme.INFO, false);
        }

        // --- your momentum as you get hit (edgin): moving in at speed cuts the knockback
        if (newTaken > 0 && oppOk && !Double.isNaN(vrPrevX)) {
            double lx = opp.getX() - me.getX(), lz = opp.getZ() - me.getZ(), len = Math.hypot(lx, lz);
            if (len > 1e-3) {
                double mx = vrMx, mz = vrMz;          // your movement the tick before the hit, before knockback
                double fwd = (mx * lx + mz * lz) / len, side = Math.abs((mx * -lz + mz * lx) / len);
                boolean reset = now - vantage.hud.HudEvents.lastResetAt < 300;
                if (!reset && fwd < 0.08 && side < 0.08) { slowHitsTaken++; slowTotal++; }
                if (!reset && side > 0.12 && fwd < 0.05) { strafeHitsTaken++; strafeTotal++; }
                if (!reset && vrDy > 0.05) { risingHitsTaken++; risingTotal++; }
            }
            if (slowHitsTaken >= 3) {
                slowHitsTaken = 0;
                say("plan:momentum", 15000, T_MECH, "You're getting hit while standing still. Keep moving in at full speed: forward momentum cuts the knockback you take.",
                        Theme.WARN, false);
            }
            if (strafeHitsTaken >= 3) {
                strafeHitsTaken = 0;
                say("plan:strafekb", 15000, T_MECH, "You get hit mid-strafe with no forward speed and fly further. Strafe less aimlessly: keep W and press them.",
                        Theme.WARN, false);
            }
            if (risingHitsTaken >= 2) {
                risingHitsTaken = 0;
                say("plan:rising", 15000, T_MECH, "Hits while you're rising launch you up and slow your recovery. Jump so you're already falling when they swing.",
                        Theme.WARN, false);
            }
        }

        // --- sprint hits on falling players (Theobald)
        if (fallingSprintHits >= 3 && fallingSprintHits * 100 / Math.max(1, sprintHitsSeen) >= 40) {
            fallingSprintHits = 0;
            say("plan:falling", 20000, T_MECH, "Your sprint hits land while they're falling, which sticks them to the floor. Wait until they land or rise, then sprint-hit.",
                    Theme.WARN, false);
        }

        // --- jump reset spam (Intel, edgin): early jumps take full knockback
        if (earlyResets >= 3 && earlyResets > lateResets) {
            say("jr:spam", 20000, T_MECH, "Your resets are early (" + earlyResets + "). Don't spam jump: watch their swing and jump on impact.", Theme.WARN, false);
        }

        // --- they out-space you (Verniq): change the fight
        int ex = exchangesWon + exchangesLost;
        if (FightTracker.oppReachN >= 3 && FightTracker.oppReachAvg() - FightTracker.reachAvg() > 0.2 && ex >= 3 && exchangesLost > exchangesWon) {
            say("read:spacer", 30000, T_MECH, "They out-space you on 3-block hits. Hit select after a jump reset, or make them aim: unpredictable strafes and shift timing.",
                    Theme.accent(), false);
        }

        // --- crit spam on you and you never deflect
        if (oppCrits >= 2 && deflects == 0 && FightTracker.taken >= 4) {
            say("plan:deflect", 20000, T_MECH, "Deflect their crits: sprint-hit them the moment their hit lands. You recover first, so it stuns them.",
                    Theme.INFO, false);
        }
        if (deflects >= 3 && mom > 0) {
            say("plan:deflectgood", 40000, T_MECH, "Your deflections are working (" + deflects + "). If they start resetting them, hop crit instead.", Theme.GOOD, false);
        }
        if (!Double.isNaN(vrPrevX)) { vrMx = me.getX() - vrPrevX; vrMz = me.getZ() - vrPrevZ; vrDy = me.getY() - vrPrevY; }
        vrPrevX = me.getX();
        vrPrevY = me.getY();
        vrPrevZ = me.getZ();
    }

    private static final int MO_EQUAL = 0, MO_AHEAD = 1, MO_BEHIND = 2;

    /**
     * Redisgreen's momentum timing. Who hit last decides the exchange: right after your hit you have the
     * momentum, so hit first; with equal momentum, hit select slightly (a hair after them); with less
     * momentum, hit right after they hit you. The farther out they come from, the faster you must react.
     * Swinging the same way whatever the momentum is autopilot.
     */
    private static void momentumTiming(Player me, Player opp, long now) {
        boolean oppOk = opp != null && !opp.isRemoved();
        minHp = Math.min(minHp, me.getHealth());
        long myHit = FightTracker.lastHitAt;
        int st = myHit > 0 && now - myHit < 700 && myHit >= lastTakenAt ? MO_AHEAD
                : lastTakenAt > 0 && now - lastTakenAt < 700 && lastTakenAt > myHit ? MO_BEHIND : MO_EQUAL;
        if (st != moState) {
            // leaving "behind": did you hit back, or get hit again?
            if (moState == MO_BEHIND) { if (st == MO_AHEAD) behindHitBack++; }
            moState = st;
            moStateTicks = 0;
        }
        moStateTicks++;
        int takenNow = FightTracker.taken;
        if (takenNow > seenTakenMo && st == MO_BEHIND && moStateTicks > 1) behindHitAgain++;
        seenTakenMo = takenNow;

        double closing = prevSpacingMo >= 0 && spacing >= 0 ? prevSpacingMo - spacing : 0;
        prevSpacingMo = spacing;
        if (!oppOk || spacing < 0) return;

        // autopilot: swinging after their hit knocked you out of range
        int over = FightTracker.overReach;
        if (over > seenOverMo && st == MO_BEHIND) { autopilotSwings++; autopilotRun++; }
        seenOverMo = over;
        if (autopilotRun >= 3) {
            autopilotRun = 0;
            say("plan:autopilot", 15000, T_MECH, "Don't swing on autopilot: you're swinging after their hit knocked you out of range. Read the momentum, then hit.",
                    Theme.WARN, false);
        }

        // what the momentum says to do, at the moment it matters
        if (st == MO_BEHIND && moStateTicks == 3 && spacing <= 3.6) {
            say("plan:mo:behind", 10000, T_MECH, "Less momentum: they hit last. Don't swing first; hit right after their next hit lands.", Theme.WARN, false);
        } else if (st == MO_AHEAD && moStateTicks == 2 && FightTracker.combo == 1) {
            say("plan:mo:ahead", 15000, T_MECH, "You hit first, so you have the momentum. Hit again first: w-tap and stay on them.", Theme.GOOD, false);
        } else if (st == MO_EQUAL && moStateTicks >= 20 && spacing > 3.0 && spacing < 4.5 && closing > 0.05) {
            say("plan:mo:equal", 12000, T_MECH, "Equal momentum coming in. Slight hit select: swing a hair after they do, not before.", Theme.INFO, false);
        }
        // far and closing fast: a short window
        if (spacing > 3.6 && spacing < 7 && closing > 0.45) {
            say("plan:mo:fast", 15000, T_MECH, "They're closing fast from range. Your window is short: react early and be ready to hit as they arrive.",
                    Theme.INFO, false);
        }
    }

    /** One line with everything the coach measured in this fight. */
    static String breakdown(FightRecord r) {
        List<String> p = new ArrayList<>();
        p.add("hits " + r.hitsDealt + "-" + r.taken);
        if (r.swings > 0) p.add("accuracy " + r.hitsDealt * 100 / r.swings + "%");
        int ex = exchangesWon + exchangesLost;
        boolean mel = melee();
        if (mel && ex > 0) p.add("first hits " + exchangesWon + "/" + ex);
        int sp = closeTicks + goodTicks + farTicks;
        if (mel && sp > 0) p.add("in range " + goodTicks * 100 / sp + "%, too close " + closeTicks * 100 / sp + "%");
        if (r.hitsDealt > 0 && k(Profile.CRITS)) p.add("crits " + r.crits + (k(Profile.SPRINT) ? ", sprint hits " + r.sprints : "") + (mel ? ", 3-block " + r.threeBlock : ""));
        if (k(Profile.COMBOS)) p.add("best combo " + r.bestCombo + ", theirs " + maxOppCombo);
        if (k(Profile.RESETS) && r.resetsTried > 0) p.add("resets " + r.resetsOk + "/" + r.resetsTried);
        if (k(Profile.RESETS) && oppResetChances > 0) p.add("their resets " + oppJumpResets + "/" + oppResetChances);
        if (mel && (deflects > 0 || oppCrits > 0)) p.add("deflects " + deflects + ", their crits " + oppCrits);
        if (k(Profile.KNOCKBACK) && kbN > 0) p.add(String.format("they take %.1f blocks of KB", Math.max(0, kbSum / kbN)));
        if (r.taken > 0) p.add(String.format("HP lost %.1f \u2764 (%.1f a hit), lowest %.1f \u2764", r.damageTaken / 2.0, r.damageTaken / 2.0 / r.taken, minHp / 2.0));
        if (mel && autopilotSwings > 0) p.add("autopilot swings " + autopilotSwings);
        ShieldCoach.breakdown(p);
        GuideCoach.breakdown(p);
        return String.join(" | ", p);
    }

    /** What went well, so the "work on" isn't only the bad parts. */
    static String strength(FightRecord r) {
        int hits = r.hitsDealt, ex = exchangesWon + exchangesLost, sp = closeTicks + goodTicks + farTicks;
        if (k(Profile.COMBOS) && r.bestCombo >= 5) return r.bestCombo + "-hit combo";
        if (k(Profile.KNOCKBACK) && deflects >= 3) return "deflections (" + deflects + ")";
        if (melee() && ex >= 4 && exchangesWon * 100 / ex >= 65) return "first hits (" + exchangesWon + "/" + ex + ")";
        if (k(Profile.RESETS) && r.resetsTried >= 4 && r.resetsOk * 100 / r.resetsTried >= 70) return "jump reset timing (" + r.resetsOk + "/" + r.resetsTried + ")";
        if (k(Profile.CRITS) && hits >= 6 && r.crits * 100 / hits >= 30) return "crits (" + r.crits + "/" + hits + ")";
        if (k(Profile.AIM) && r.swings >= 8 && hits * 100 / r.swings >= 75) return "accuracy (" + hits * 100 / r.swings + "%)";
        if (k(Profile.SPACING) && hits >= 4 && r.threeBlock * 100 / hits >= 40) return "3-block hits (" + r.threeBlock + ")";
        if (k(Profile.SPACING) && sp >= 100 && goodTicks * 100 / sp >= 60) return "spacing (" + goodTicks * 100 / sp + "% in range)";
        if (melee() && behindHitBack >= 3 && behindHitBack > behindHitAgain) return "hitting back after their hit (" + behindHitBack + ")";
        return null;
    }

    private static int latency(Player p) {
        try {
            var c = Minecraft.getInstance().getConnection();
            var info = c == null ? null : c.getPlayerInfo(p.getUUID());
            return info == null ? -1 : info.getLatency();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int watchTicks, comboAtHit, oppResetTimingSum, oppComboResets, oppComboChances, oppResetStreak, oppMissStreak;
    private static long lastOppResetAt;
    private static final boolean[] OPP_RESET_RING = new boolean[6];
    private static int oppRingN, oppRingHead;

    /** One of your hits: did they jump reset it, and how quickly. Then what to do about their habit. */
    private static void resolveOppReset(boolean reset, int ticks, long now) {
        oppResetChances++;
        OPP_RESET_RING[oppRingHead] = reset;
        oppRingHead = (oppRingHead + 1) % OPP_RESET_RING.length;
        oppRingN = Math.min(oppRingN + 1, OPP_RESET_RING.length);
        if (comboAtHit >= 2) oppComboChances++;
        if (reset) {
            oppJumpResets++;
            oppResetTimingSum += ticks;
            oppResetStreak++;
            oppMissStreak = 0;
            lastOppResetAt = now;
            if (comboAtHit >= 2) oppComboResets++;
        } else {
            oppMissStreak++;
            oppResetStreak = 0;
        }
        int pct = oppJumpResets * 100 / Math.max(1, oppResetChances);
        int recent = 0;
        for (int i = 0; i < oppRingN; i++) if (OPP_RESET_RING[i]) recent++;

        if (oppResetStreak >= 3) {
            say("reset:theirs:every", 15000, T_MECH, "They've jump reset " + oppResetStreak + " hits in a row. Counter: a delayed sprint hit to make them jump early, or a standing crit.",
                    Theme.INFO, false);
        } else if (oppResetChances >= 5 && pct >= 40) {
            double avg = oppResetTimingSum / (double) Math.max(1, oppJumpResets);
            if (avg <= 1.5) {
                say("reset:theirs:clean", 20000, T_MECH, "Their resets are well timed (" + pct + "%). Don't trade in close range; win with spacing and 3-block hits.", Theme.INFO, false);
            } else if (avg >= 3) {
                say("reset:theirs:late", 20000, T_MECH, "Their resets are late (" + pct + "% tried). Keep your normal timing: your hits still push them.", Theme.GOOD, false);
            } else {
                say("reset:theirs", 20000, T_MECH, "They jump reset " + oppJumpResets + " of your " + oppResetChances
                        + " hits. Delay your hits: let them jump, then hit as they come down (pick your hits).", Theme.INFO, false);
            }
        }
        if (oppComboChances >= 3 && oppComboResets * 100 / oppComboChances >= 60 && pct < 60) {
            say("reset:theirs:combo", 20000, T_MECH, "They only reset once you start a combo. Open with a crit or a delayed hit instead of a sprint hit.", Theme.INFO, false);
        }
        if (oppJumpResets >= 3 && oppMissStreak >= 5) {
            say("reset:theirs:stopped", 20000, T_MECH, "They've stopped jump resetting. Go for sprint hits and w-tap combos now.", Theme.GOOD, false);
        }
        if (oppResetChances >= 8 && pct <= 10) {
            say("reset:theirs:never", 30000, T_MECH, "They don't jump reset. Sprint hits and w-taps will combo them: go for long combos.", Theme.GOOD, false);
        }
        if (oppRingN >= 6 && recent >= 5 && oppResetChances > 8 && pct < 50) {
            say("reset:theirs:adapt", 20000, T_MECH, "They've started resetting your hits (" + recent + " of the last 6). Switch to delayed hits.", Theme.WARN, false);
        }
    }

    /**
     * Whether to jump reset the hits coming in. Resetting keeps you close (good when you want to trade back);
     * taking the knockback, or a flyout, buys distance (good when you're behind or low).
     */
    private static void jumpResetStrategy(Player me, long now, int mom, float hp, boolean critHit) {
        if (edgeKind != E_NONE) {
            say("jr:edge", 6000, T_MECH, "Jump reset every hit here: you're next to an edge and the knockback could carry you off.", Theme.BAD, true);
        } else if (hp <= 6 && mom < 0) {
            say("jr:low", 8000, T_MECH, "Don't jump reset now: let the knockback carry you out (or flyout), then rebuild your spacing.", Theme.WARN, false);
        } else if (airHitsTaken >= 2 && FightTracker.resetsTried >= 3) {
            say("jr:mix", 12000, T_MECH, "They're timing their hits around your resets. Mix it up: reset only every other hit.", Theme.WARN, false);
        } else if (critHit) {
            say("jr:crit", 8000, T_MECH, "Crits knock you further: reset these, then back out with S before their next jump.", Theme.WARN, false);
        } else if (oppCombo == 2) {
            say("jr:combo", 8000, T_MECH, "They're starting a combo. Reset the next hit to stop it before it builds.", Theme.WARN, false);
        } else if (oppCombo == 1 && mom >= 0 && spacing >= 0 && spacing <= 3.0) {
            say("jr:trade", 12000, T_MECH, "Even trade: reset their hit to stay in range and hit back first.", Theme.INFO, false);
        }
    }

    /**
     * What to do at the distance you're at right now. The zone has to hold for a third of a second before
     * it counts, so walking through a zone doesn't trigger it.
     */
    private static void distanceAdvice(Player opp, long now, int mom) {
        if (spacing < 0 || opp == null) return;
        int z = spacing < SPACE_CLOSE ? 0 : spacing <= 3.0 ? 1 : spacing <= 3.6 ? 2 : spacing <= 6 ? 3 : 4;
        if (z != zoneCandidate) { zoneCandidate = z; zoneTicks = 0; }
        if (++zoneTicks < 7) return;
        boolean changed = z != zone;
        zone = z;
        if (!changed && zoneTicks % 20 != 0) return;     // same zone: look again once a second for a new situation
        FightTracker.Direction dir = FightTracker.direction;
        String d = String.format("%.1f", spacing);
        long cd = changed ? 1500 : 5000;
        switch (z) {
            case 0 -> say("zone", cd, T_MECH, oppCritRun >= 1
                    ? "Too close (" + d + ") and they're critting. Back out with S so their next crit lands short."
                    : mom < 0
                    ? "Too close (" + d + ") and losing it. Back out with S or flyout to about 3 blocks."
                    : "Too close (" + d + "). Standing crit or s-tap out; you can't 3-block from here.", Theme.WARN, false);
            case 1 -> say("zone", cd, T_MECH, mom > 0
                    ? "In range (" + d + ") and on top. W-tap each hit to keep them here."
                    : mom < 0 ? "In range (" + d + ") but they're winning the trades. S-tap out to the edge of reach."
                    : "In range (" + d + "). Hit first, then w-tap; strafe so their swing lands badly.", Theme.INFO, false);
            case 2 -> say("zone", cd, T_MECH, dir == FightTracker.Direction.FORWARD
                    ? "Edge of reach (" + d + ") and they're stepping in. Hit now for the 3-block hit."
                    : "Edge of reach (" + d + "). Hold here and let them step in; don't walk into their hit.", Theme.INFO, false);
            case 3 -> say("zone", cd, T_MECH, dir == FightTracker.Direction.FORWARD
                    ? "Closing (" + d + " blocks). Strafe as you come in and be first into 3 blocks."
                    : "Gap of " + d + " blocks. Sprint back in with a strafe, or jump so you land a crit as you arrive.", Theme.INFO, false);
            default -> say("zone", cd, T_MECH, dir == FightTracker.Direction.BACKWARD
                    ? "They're getting away (" + d + " blocks). Reset your spacing; don't chase into a bad spot."
                    : "Out of range (" + d + " blocks). Reset: come back in strafing, not in a straight line.", Theme.INFO, false);
        }
    }

    /**
     * Situations in a sword fight and what to do about them, from what you can see: their hits on you (and
     * whether they came from the air), their jumps after your hits, both players' strafing, your swings.
     */
    private static void situations(Player me, Player opp, long now, int hits, int taken, int mom) {
        boolean oppOk = opp != null && !opp.isRemoved();
        double oppDy = oppOk && !Double.isNaN(prevOppYs) ? opp.getY() - prevOppYs : 0;

        // --- their combo on you, and whether their hits are crits (they hit you on the way down)
        if (newHits > 0 && oppCombo >= 2) {
            say("plan:broke", 10000, T_MECH, "You broke their combo. Now w-tap and keep them in range before they reset.", Theme.GOOD, false);
        }
        if (newHits > 0) {
            oppCombo = 0;
            oppCritRun = 0;
            comboSwingBack = 0;
        }
        if (newTaken > 0) {
            oppCombo += newTaken;
            maxOppCombo = Math.max(maxOppCombo, oppCombo);
            boolean crit = oppOk && !opp.onGround() && oppDy < -0.01;
            if (crit) { oppCrits++; oppCritRun++; oppCritsSinceReset++; } else oppCritRun = 0;
            // swinging back while they combo you (more swings than hits since their combo started)
        }
        int newMisses = FightTracker.misses - seenMisses, newOver = FightTracker.overReach - seenOverReach;
        seenMisses = FightTracker.misses;
        seenOverReach = FightTracker.overReach;
        if (newMisses > newOver) aimMisses += newMisses - newOver;
        if (oppCombo >= 2 && newMisses > 0) comboSwingBack += newMisses;

        if (oppCombo >= 3) {
            boolean resetting = FightTracker.lastReset != null && now - vantage.hud.HudEvents.lastResetAt < 1500;
            String what;
            if (comboSwingBack >= 3 || vantage.hud.HudEvents.cps() >= 12) {
                what = "Stop swinging back into it. Hit select: hold S, let them step in, then time one hit.";
            } else if (!resetting) {
                what = "Jump reset each hit to cut the knockback, then strafe out of their line.";
            } else if (edgeKind != E_NONE) {
                what = "You're near an edge: don't flyout. Jump reset and strafe away from the drop.";
            } else if (spacing >= 0 && spacing < SPACE_CLOSE) {
                what = "Hold S and strafe hard to one side, or flyout (S + jump as you're hit) to buy spacing.";
            } else if (straightTicks >= 20) {
                what = "Deflect: sprint-hit them the moment their next hit lands, or s-tap deflect if you're too close.";
            } else {
                what = "Resets aren't breaking it: switch strafe direction and hold S to make them over-run you.";
            }
            say("urgent:comboed", 6000, T_MECH, "They're comboing you (" + oppCombo + " hits). " + what, Theme.BAD, true);
        }

        // --- crit out: their hits keep landing from the air
        if (oppCritRun >= 2 || oppCrits >= 3 && oppCrits * 2 >= Math.max(1, taken)) {
            String what = spacing >= 0 && spacing < SPACE_CLOSE
                    ? "Back out with S as they jump so the crit lands short, then hit them as they land."
                    : "Deflect: sprint-hit them right after their crit lands. You recover first, so it stuns them.";
            say("urgent:critout", 8000, T_MECH, "You're getting crit (" + oppCrits + " of their hits were crits). " + what, Theme.BAD, true);
        }

        // --- do they jump reset your hits? Watch a few ticks after each of your hits
        if (newHits > 0 && oppOk) {
            if (watchOppReset > 0) resolveOppReset(false, 0, now);
            watchOppReset = 5;
            watchTicks = 0;
            comboAtHit = FightTracker.combo;
            oppWasGrounded = opp.onGround();
        } else if (watchOppReset > 0 && oppOk) {
            watchOppReset--;
            watchTicks++;
            if (oppWasGrounded && !opp.onGround() && oppDy > 0.2) {
                watchOppReset = 0;
                resolveOppReset(true, watchTicks, now);
            } else if (watchOppReset == 0) {
                resolveOppReset(false, 0, now);
            }
            oppWasGrounded = opp.onGround();
        }
        // they're coming down from a reset: the moment to hit
        if (oppOk && lastOppResetAt > 0 && now - lastOppResetAt > 250 && now - lastOppResetAt < 500 && oppDy < 0 && spacing >= 0 && spacing <= 3.2) {
            say("reset:land", 8000, T_MECH, "They're coming down from their reset. Wait until they touch the ground, then sprint-hit: a hit on a falling player barely moves them.", Theme.GOOD, false);
        }

        // --- strafing: yours (sideways movement around them) and theirs
        if (oppOk && !Double.isNaN(prevMeX) && spacing >= 0 && spacing < 4) {
            double lx = opp.getX() - me.getX(), lz = opp.getZ() - me.getZ();
            double len = Math.hypot(lx, lz);
            if (len > 1e-3) {
                double sx = -lz / len, sz = lx / len;                         // sideways, relative to the line between you
                double mine = (me.getX() - prevMeX) * sx + (me.getZ() - prevMeZ) * sz;
                int side = mine > 0.04 ? 1 : mine < -0.04 ? -1 : 0;
                if (side == 0) straightTicks++; else straightTicks = 0;
                if (side != 0 && side == lastSide) sameSideTicks++; else if (side != 0) sameSideTicks = 0;
                if (side != 0) lastSide = side;
                if (!Double.isNaN(prevOppX)) {
                    double theirs = (opp.getX() - prevOppX) * sx + (opp.getZ() - prevOppZ) * sz;
                    if (theirs > 0.04) oppRightTicks++; else if (theirs < -0.04) oppLeftTicks++;
                }
            }
            if (straightTicks >= 40 && mom < 0) {
                say("strafe:none", 15000, T_MECH, "You're walking straight at them and getting hit. Strafe, and switch sides so it isn't predictable.",
                        Theme.WARN, false);
            }
            if (sameSideTicks >= 100) {
                sameSideTicks = 0;
                say("strafe:same", 15000, T_MECH, "You've strafed the same way for 5 s. Switch it up; one-way strafing is easy to track.", Theme.INFO, false);
            }
            int ot = oppLeftTicks + oppRightTicks;
            if (ot >= 120) {
                int pct = Math.max(oppLeftTicks, oppRightTicks) * 100 / ot;
                if (pct >= 72) {
                    // positive "theirs" moves them to your right as you face them
                    String side = oppRightTicks > oppLeftTicks ? "right" : "left";
                    say("read:strafe", 60000, T_MECH, "Read: they strafe to your " + side + " " + pct + "% of the time. Lead your aim to your "
                            + side + " and strafe the other way.", Theme.accent(), false);
                }
            }
        }

        // --- aim: misses while they were in range
        if (aimMisses >= 4 && FightTracker.swings >= 8 && FightTracker.hits * 100 / FightTracker.swings < 60) {
            say("aim:track", 15000, T_MECH, aimMisses + " swings missed while they were in range. Track their chest as they strafe instead of flicking.",
                    Theme.WARN, false);
        }
        int[] aim = FightTracker.aim;
        if (hits >= 8 && aim[1] * 100 / Math.max(1, hits) >= 50) {
            say("aim:edge", 20000, T_MECH, "Half your hits land on the edge of their hitbox. Aim at the centre so strafes don't make you miss.", Theme.INFO, false);
        }

        // --- w-tapping: are your hits sprint hits?
        if (hits >= 8 && FightTracker.sprints * 100 / hits < 40) {
            say("wtap", 20000, T_MECH, "Only " + FightTracker.sprints + " of " + hits
                    + " hits were sprint hits. W-tap (let go of W for a moment) between hits so each one knocks back.", Theme.WARN, false);
        }
        // --- they rush in after your hit: s-tap to keep spacing
        if (oppOk && FightTracker.direction == FightTracker.Direction.FORWARD && spacing >= 0 && spacing < SPACE_CLOSE
                && now - FightTracker.lastHitAt < 600 && mom <= 0) {
            say("stap", 15000, T_MECH, "They rush in right after your hit. S-tap after hitting so they walk into your next one.", Theme.INFO, false);
        }
        // --- 3-block hits: in range but always hitting close
        if (hits >= 8 && FightTracker.threeBlock == 0 && goodTicks > closeTicks) {
            say("3block", 30000, T_MECH, "No 3-block hits yet. Hit right at the edge of reach as they step in; they can't hit back from there.",
                    Theme.INFO, false);
        }


        // ================= more situations =================
        float hp = me.getHealth();
        boolean meAir = !me.onGround();

        // their swings: a whiff is a swing that didn't hurt you
        if (oppOk) {
            boolean sw = opp.swinging;
            if (sw && !prevOppSwinging2) {
                OPP_SWINGS.addLast(now);
                if (lastOppSwingAt > 0 && now - lastOppSwingAt < 1500) {
                    OPP_GAPS[oppGapHead] = (int) (now - lastOppSwingAt);
                    oppGapHead = (oppGapHead + 1) % OPP_GAPS.length;
                    oppGapN = Math.min(oppGapN + 1, OPP_GAPS.length);
                }
                lastOppSwingAt = now;
                if (newTaken == 0 && spacing > 2.9 && spacing < 4.2) {
                    say("plan:whiff", 8000, T_MECH, "They whiffed. Punish it: step in and sprint-hit to stun them and start a combo.", Theme.GOOD, false);
                }
            }
            prevOppSwinging2 = sw;
            while (!OPP_SWINGS.isEmpty() && now - OPP_SWINGS.peekFirst() > 2000) OPP_SWINGS.pollFirst();
            if (OPP_SWINGS.size() >= 14 && mom <= 0) {
                say("read:spam", 15000, T_MECH, "They're spamming. Sit at the edge of range, let them whiff, then time your hit.", Theme.INFO, false);
            }
        }

        // they jump at you: get ahead of the crit
        if (oppOk && !opp.onGround() && spacing >= 0 && spacing < 4.5 && FightTracker.direction == FightTracker.Direction.FORWARD && oppDy > 0.05) {
            say("air:in", 8000, T_MECH, "They're jumping in. Uppercut them on the way up, or s-tap so their crit lands short.", Theme.WARN, false);
        }

        // they back off or wait at range
        if (oppOk && FightTracker.direction == FightTracker.Direction.BACKWARD && spacing > SPACE_FAR && now - FightTracker.lastHitAt < 1500) {
            say("chase:crit", 12000, T_MECH, "They're backing off. Lunge: build full sprint for a moment, then sprint-jump after them.", Theme.INFO, false);
        }
        if (oppOk && FightTracker.direction == FightTracker.Direction.IDLE && spacing > 3.0 && spacing < 4.5
                && now - FightTracker.lastHitAt > 1500 && now - lastTakenAt > 1500) {
            say("read:wait", 15000, T_MECH, "They're waiting at range. Bait: step in and s-tap out to draw their swing, then hit.", Theme.INFO, false);
        }

        // when to jump reset, judged on the hit you just took
        if (newTaken > 0) jumpResetStrategy(me, now, mom, hp, oppCrits > 0 && oppCritRun > 0);

        // you got hit in the air (jumping into them, not a jump reset)
        if (newTaken > 0 && meWasAirborne) {
            airHitsTaken++;
            if (airHitsTaken >= 2) {
                say("air:hit", 15000, T_MECH, "You're getting swatted out of the air. Jump only when the timing is yours: a mistimed jump loses the exchange.", Theme.WARN, false);
            }
        }
        meWasAirborne = meAir;

        // your crits: use them to start combos
        int newCrits = FightTracker.crits - seenCrits;
        seenCrits = FightTracker.crits;
        if (newCrits > 0 && FightTracker.combo >= 2) {
            say("crit:combo", 15000, T_MECH, "Crit landed mid-combo. Go for a no-KB crit next (no sprint) so they stay in range, or a double crit.",
                    Theme.GOOD, false);
        }
        if (newCrits > 0 && spacing >= 0 && spacing < 1.5) {
            say("crit:standing", 20000, T_MECH, "They're right on you: standing crit. Sprint hit, jump straight up, crit on the way down.", Theme.INFO, false);
        }

        // knockback sends them out of range: sprint cut
        if (newHits > 0) prevMyHitAt = now;
        int over = FightTracker.overReach;
        if (over > prevOverReach2 && prevMyHitAt > 0 && now - prevMyHitAt < 800) knockOutOfRange++;
        prevOverReach2 = over;
        if (knockOutOfRange >= 2) {
            say("sprintcut", 20000, T_MECH, "Your knockback sends them out of range. Sprint cut on the follow-up so they stay close.", Theme.INFO, false);
        }

        // slow follow-ups: double hits
        int iv = FightTracker.intervalAvg();
        if (hits >= 6 && iv > 750 && FightTracker.combo >= 2) {
            say("doublehit", 20000, T_MECH, "Your hits are " + iv + " ms apart. Follow up faster while they're still in range (double hits).", Theme.INFO, false);
        }

        // spamming with poor accuracy
        if (vantage.hud.HudEvents.cps() >= 12 && FightTracker.swings >= 10 && FightTracker.hits * 100 / FightTracker.swings < 50) {
            say("hitselect", 15000, T_MECH, "You're spamming and missing half. Hit select: fewer, timed swings land more.", Theme.WARN, false);
        }

        // momentum flips
        if (mom >= 2) ledMomentum = true;
        if (ledMomentum && mom <= -2) {
            ledMomentum = false;
            say("mom:flip", 10000, T_MECH, "Momentum just flipped to them. Reset spacing with S before trading again.", Theme.WARN, false);
        }

        // the shape of the fight: opening, ahead, behind, long and even
        long el = FightTracker.elapsed();
        int lead = FightTracker.hits - FightTracker.taken;
        if (el < 2500 && spacing > 3.6) {
            say("plan:open", 30000, T_MECH, "Opening: come in strafing and take the first hit at the edge of reach.", Theme.INFO, false);
        } else if (lead >= 5 && hp > 10) {
            say("plan:ahead", 20000, T_MECH, "You're " + lead + " hits ahead. Play safe at the edge of reach; don't give them a free combo back.", Theme.GOOD, false);
        } else if (lead <= -5) {
            say("plan:behind", 20000, T_MECH, (-lead) + " hits behind. Change something: switch strafe, delay your hits, and fight for the first hit of each exchange.", Theme.WARN, false);
        } else if (el > 30000 && Math.abs(lead) <= 2) {
            say("plan:long", 30000, T_MECH, "Long, even fight. Break their timing: switch strafe direction and delay a hit or two.", Theme.INFO, false);
        }

        // low and behind
        if (hp <= 6 && mom < 0) {
            say("urgent:low", 10000, T_MECH, String.format("%.1f ❤ and behind. Play for spacing: flyout or hold S, make them come to you, then hit select.", hp / 2.0),
                    Theme.BAD, true);
        }

        prevOppYs = oppOk ? opp.getY() : Double.NaN;
        prevMeX = me.getX();
        prevMeZ = me.getZ();
        prevOppX = oppOk ? opp.getX() : Double.NaN;
        prevOppZ = oppOk ? opp.getZ() : 0;
    }

    /**
     * Called by FightTracker when a fight is filed. For a loss, works out the decision that most likely led
     * to it and returns it (also shown in chat and on the panel), or null.
     */
    public static String onFightEnd(FightRecord r) {
        lastFightEndAt = System.currentTimeMillis();
        r.firstWon = exchangesWon;
        r.firstTotal = exchangesWon + exchangesLost;
        r.deflects = deflects;
        r.oppCrits = oppCrits;
        r.oppJumpResets = oppJumpResets;
        r.oppResetChances = oppResetChances;
        r.autopilot = autopilotSwings;
        r.minHp = minHp;
        r.tipsFollowed = Adapt.followedThisFight;
        r.tipsIgnored = Adapt.ignoredThisFight;
        ShieldCoach.fill(r);
        if (!TIP_T.isEmpty()) {
            r.tipT = TIP_T.stream().mapToInt(Integer::intValue).toArray();
            r.tipColor = TIP_COL.stream().mapToInt(Integer::intValue).toArray();
            r.tipText = TIP_TEXT.toArray(new String[0]);
            r.tipKind = TIP_KIND.stream().mapToInt(Integer::intValue).toArray();
            r.tipFam = TIP_FAM.toArray(new String[0]);
        }
        Adapt.save();
        if (r.result == FightRecord.ENDED) return null;
        String work = Prefs.Coach.REVIEW.on() ? workOn(r) : null;
        r.workOn = work;
        if (r.result == FightRecord.WIN) {
            if (work != null) deliverWorkOn(work, r);
            deliverProfile(r);
            return work == null ? null : "work on " + work;
        }
        if (backOffAt > 0) tallyLate++;
        Minecraft mc = Minecraft.getInstance();
        String why = review(r, mc.player);
        if (why != null) {
            r.review = why;
            deliverReview(why, r);
        }
        if (work != null) deliverWorkOn(work, r);
        deliverProfile(r);
        return why;
    }

    private static void deliverWorkOn(String work, FightRecord r) {
        if (!Prefs.Coach.REVIEW.on()) return;
        boolean won = r.result == FightRecord.WIN;
        say("workon:" + System.currentTimeMillis(), 0, T_REVIEW, (won ? "Won. " : "") + "Work on: " + work, won ? Theme.GOOD : Theme.accent(), false);
        if (Prefs.Coach.CHAT.on()) Mc.chat(Component.literal("\u00a75[Vantage Coach] " + (won ? "\u00a7aWon vs \u00a7f" + r.opponent + "\u00a7a. " : "")
                + "\u00a7bWork on: \u00a7f" + work + (r.has3d() ? " \u00a78(/vantage coach to watch it coached)" : "")));
        if (mode().covers(T_MECH)) {
            r.breakdown = breakdown(r);
            if (Prefs.Coach.CHAT.on()) Mc.chat(Component.literal("\u00a75[Vantage Coach] \u00a77" + r.breakdown));
        }
    }

    /**
     * The profile line after every fight with a result, whether or not there was something to work on, so the
     * chat always shows where the fight left your tier (the same numbers the Profile page shows).
     */
    private static void deliverProfile(FightRecord r) {
        if (!Prefs.Coach.REVIEW.on()) return;
        String prof;
        try {
            prof = Profile.afterFight(r);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("profile line failed", t);
            return;
        }
        r.profileLine = prof;
        if (prof != null && Prefs.Coach.CHAT.on()) Mc.chat(Component.literal("\u00a75[Vantage Coach] \u00a7d" + prof));
    }

    /**
     * What to practise after this fight, won or lost: the two weakest parts of it, with the numbers that show
     * it. Mechanics first in Sword, resources and decisions in the other modes.
     */
    static String workOn(FightRecord r) {
        List<String> out = new ArrayList<>();
        CoachMode m = mode();
        int hits = r.hitsDealt, swings = r.swings;
        if (m.has(CoachMode.Flag.SHIELD) || m.has(CoachMode.Flag.UTIL) || m.has(CoachMode.Flag.GAP)) ShieldCoach.workOn(out, r);
        GuideCoach.workOn(out);
        if (m.covers(T_MECH)) {
            if (k(Profile.KNOCKBACK) && maxOppCombo >= 4) out.add("escaping combos (they hit you " + maxOppCombo + " times in a row): jump reset, hold S, strafe out");
            if (melee() && oppCrits >= 3) out.add("not getting crit (" + oppCrits + " of their hits were crits): s-tap or uppercut as they jump");
            if (k(Profile.RESETS) && r.taken >= 4 && r.resetsTried == 0) out.add("jump resets (none in " + r.taken + " hits taken)");
            else if (k(Profile.RESETS) && r.resetsTried >= 3 && r.resetsOk * 2 < r.resetsTried) out.add("jump reset timing (" + r.resetsOk + "/" + r.resetsTried + " on time)");
            if (k(Profile.AIM) && swings >= 8 && hits * 100 / swings < 55) out.add("accuracy (" + hits * 100 / swings + "%): hit select and track their chest");
            if (k(Profile.SPACING) && r.overReach >= 3) out.add("waiting for range (" + r.overReach + " swings out of reach)");
            if (k(Profile.SPACING) && hits >= 6 && r.reachAvg > 0 && r.reachAvg < 2.6) out.add(String.format("spacing: your hits landed at %.2f, aim for about 3", r.reachAvg));
            if (k(Profile.COMBOS) && hits >= 8 && r.bestCombo <= 2) out.add("starting combos (best was " + r.bestCombo + "): hit first, then w-tap");
            else if (combosBroken + combosDropped >= 2) out.add("holding combos (" + (combosBroken + combosDropped) + " lost): w-tap each hit, sprint back in");
            if (k(Profile.SPRINT) && hits >= 8 && r.sprints * 100 / hits < 40) out.add("w-tapping (" + r.sprints + "/" + hits + " sprint hits)");
            if (k(Profile.CRITS) && hits >= 8 && r.crits == 0) out.add("crits (none landed): jump-hit on free hits");
            if (k(Profile.KNOCKBACK) && airHitsTaken >= 2) out.add("not jumping into hits (" + airHitsTaken + " taken in the air)");
            if (k(Profile.SPACING) && hits >= 6 && r.threeBlock == 0) out.add("3-block hits (none): hit at the edge of reach as they step in");
            if (k(Profile.COMBOS) && oppResetChances >= 5 && oppJumpResets * 100 / oppResetChances >= 40 && r.intervalAvg > 0 && r.intervalAvg < 550)
                out.add("adapting to their jump resets (" + oppJumpResets + "/" + oppResetChances + "): delay your hits until they land");
            if (k(Profile.AIM) && aimMisses >= 4) out.add("aim tracking (" + aimMisses + " misses while they were in range)");
            if (k(Profile.SPRINT) && knockOutOfRange >= 2) out.add("sprint cuts (your knockback sent them out of range " + knockOutOfRange + " times)");
            String skipped = Adapt.ignoredLine();
            if (skipped != null) out.add(skipped);
            if (melee() && autopilotSwings >= 3) out.add("reading momentum (" + autopilotSwings + " autopilot swings after their hit knocked you out of range)");
            if (melee() && behindHitAgain >= 3 && behindHitAgain > behindHitBack) out.add("hitting after their hit (" + behindHitAgain + " times they hit you twice in a row): swing right after theirs lands");
            if (melee() && r.taken >= 4 && r.damageTaken / r.taken > 3.0) out.add(String.format("taking big hits (%.1f \u2764 a hit): don't trade into crits, space and deflect", r.damageTaken / 2.0 / r.taken));
            if (r.result == FightRecord.WIN && minHp <= 4) out.add(String.format("closing out fights (you won on %.1f \u2764): play safe once you're ahead", minHp / 2.0));
            int spT = closeTicks + goodTicks + farTicks;
            if (k(Profile.SPACING) && spT >= 100 && closeTicks * 100 / spT >= 35) out.add("spacing (" + closeTicks * 100 / spT + "% of the fight too close): back out to about 3 blocks");
            if (k(Profile.KNOCKBACK) && oppCrits >= 3 && deflects == 0) out.add("deflecting their crits (" + oppCrits + " crits, no deflections)");
            if (k(Profile.KNOCKBACK) && fallingTotal >= 3) out.add("knockback timing (" + fallingTotal + " sprint hits on falling players): wait until they land or rise");
            if (k(Profile.COMBOS) && flyoutTotal >= 2) out.add("holding combos when they fly out (" + flyoutTotal + "): sprint sweep or lunge");
            if (k(Profile.KNOCKBACK) && slowTotal + strafeTotal >= 4) out.add("momentum when hit (" + (slowTotal + strafeTotal) + " hits taken standing or strafing): keep moving in");
            if (k(Profile.KNOCKBACK) && risingTotal >= 3) out.add("jump timing (" + risingTotal + " hits taken while rising)");
            if (k(Profile.RESETS) && earlyResets >= 3) out.add("jump reset timing (" + earlyResets + " early): jump on impact, don't spam");
            if (melee() && weakHits >= 3) out.add("hit timing (" + weakHits + " hits before your sword recharged): let the cooldown fill");
            int ex = exchangesWon + exchangesLost;
            if (melee() && ex >= 4 && exchangesLost * 100 / ex >= 60) out.add("first hits (they won " + exchangesLost + " of " + ex + " exchanges): wait at 3.2 and let them step in");
            if (k(Profile.COMBOS) && oppResetChances >= 4 && oppJumpResets * 100 / oppResetChances >= 40 && groundedComboHits > airComboHits * 2 && groundedComboHits >= 3)
                out.add("delay combos (" + groundedComboHits + " combo hits landed on the ground, where they could reset)");
            if (k(Profile.COMBOS) && r.intervalAvg > 750 && hits >= 6) out.add("faster follow-ups (" + r.intervalAvg + " ms between hits): double hits");
        } else {
            Reads rd = reads(FightTracker.target());
            if (m.heals() && rd != null && rd.fightHeals() >= 2 && myHealsUsed == 0) out.add("healing between exchanges (they healed " + rd.fightHeals() + "x, you didn't)");
            if (m.has(CoachMode.Flag.TOTEM) && myPops >= 2) out.add("resetting after a totem pop (you popped " + myPops + ")");
            if (startHealth > 0 && startHealth < Prefs.Coach.LOW_HEALTH.i()) out.add(String.format("only engaging healthy (started at %.1f \u2764)", startHealth / 2.0));
            if (maxChase > 24) out.add("not over-chasing (" + Math.round(maxChase) + " blocks)");
            if (thirdName != null) out.add("watching for third players (" + thirdName + " joined)");
            if (edgeWarnedThisFight) out.add("keeping fights off edges");
            if (k(Profile.AIM) && swings >= 8 && hits * 100 / swings < 55) out.add("accuracy (" + hits * 100 / swings + "%)");
            if (k(Profile.RESETS) && r.taken >= 4 && r.resetsTried == 0) out.add("jump resets (none in " + r.taken + " hits taken)");
        }
        if (out.isEmpty()) {
            if (r.result != FightRecord.WIN) return null;
            return "nothing stood out. Keep it up" + (k(Profile.COMBOS) && r.bestCombo >= 4 ? ": your " + r.bestCombo + "-hit combo was the difference." : ".");
        }
        String st = m.covers(T_MECH) ? strength(r) : null;
        String tail = st == null ? "" : " Strong: " + st + ".";
        if (out.size() == 1) return out.get(0) + "." + tail;
        if (out.size() == 2) return out.get(0) + "; and " + out.get(1) + "." + tail;
        return out.get(0) + "; " + out.get(1) + "; and " + out.get(2) + "." + tail;
    }

    private static void deliverReview(String why, FightRecord r) {
        lastReview = why;
        lastReviewAt = System.currentTimeMillis();
        if (!Prefs.Coach.REVIEW.on()) return;
        say("review:" + lastReviewAt, 0, T_REVIEW, "Why you lost: " + why, Theme.WARN, false);
        if (Prefs.Coach.CHAT.on()) Mc.chat(Component.literal("§5[Vantage Coach] §eWhy you lost" + (r != null ? " vs §f" + r.opponent + "§e" : "")
                + ": §f" + why + (r != null && r.has3d() ? " §8(watch it coached: Coach Replays in the menu, or /vantage coach)" : "")));
    }

    /** Seconds before now of the oldest history entry matching, or -1. */
    private static int secondsAgo(long at) { return (int) Math.max(0, (System.currentTimeMillis() - at) / 1000); }

    /**
     * Names the decision, usually 5-20 seconds before the end, that most likely cost the fight. The first
     * reason that applies wins; a second one is added when it also clearly applies.
     */
    static String review(FightRecord r, Player me) {
        if (!Prefs.Coach.REVIEW.on() || me == null) return null;
        long now = System.currentTimeMillis();
        List<String> reasons = new ArrayList<>();

        // 1. knocked off an edge or into the void / lava
        int nearEdgeTicks = 0, last5 = Math.min(hCount, 100), voidish = E_NONE;
        double maxY = -1e9, minY = 1e9;
        for (int i = 0; i < Math.min(hCount, 200); i++) {
            int idx = Math.floorMod(hHead - 1 - i, HIST);
            if (i < last5) {
                if (hEdge[idx] != E_NONE) { nearEdgeTicks++; voidish = Math.max(voidish, hEdge[idx]); }
                maxY = Math.max(maxY, hY[idx]);
                minY = Math.min(minY, hY[idx]);
            }
        }
        boolean fell = maxY - minY >= 6;
        if (nearEdgeTicks > 0 && fell) {
            reasons.add((voidish == E_VOID ? "you fought next to the void" : voidish == E_LAVA ? "you fought next to lava" : "you fought on an edge")
                    + " and got knocked off. Take the fight to open, flat ground first.");
        }

        // 2. a third player joined
        if (thirdName != null && r != null && thirdAt >= r.start && thirdClosest <= 10) {
            reasons.add(thirdName + " joined " + secondsAgo(thirdAt) + " s before the end. When a third player shows up, back off and let them fight each other.");
        }

        // 3. took the fight while behind
        if (r != null && startHealth > 0 && startHealth < Prefs.Coach.LOW_HEALTH.i()) {
            reasons.add(String.format("you took this fight at %.1f ❤. Heal or reset before engaging.", startHealth / 2.0));
        } else if (r != null && startArmorPct >= 0 && startArmorPct < Prefs.Coach.LOW_ARMOR.i()) {
            reasons.add("you took this fight with worn armour (" + startArmorPct + "%). Regear before engaging.");
        }

        // 4. stayed in after the moment to leave
        if (r != null && backOffAt > 0 && now - backOffAt >= 2000) {
            reasons.add(String.format("%d s before the end you were at %.1f ❤ and losing the trade. That was the moment to back off.",
                    secondsAgo(backOffAt), backOffHealth / 2.0));
        }

        // 5. chased too far
        if (r != null && maxChase > 24) {
            reasons.add("you chased " + Math.round(maxChase) + " blocks from where it started. Long chases pull you into bad spots.");
        }

        // 6. out-healed
        Reads rd = r != null ? reads(FightTracker.target()) : null;
        if (rd != null && mode().heals() && rd.fightHeals() >= 2 && myHealsUsed == 0) {
            reasons.add("they healed " + rd.fightHeals() + " times and you never did. Heal between exchanges, not after.");
        }

        // 6b. totems
        if (r != null && mode().has(CoachMode.Flag.TOTEM) && myPops >= 2 && (rd == null || rd.fPops == 0)) {
            reasons.add("you popped " + myPops + " totems and they popped none. Reset after your first pop instead of trading on.");
        }

        // 6c. sword mechanics
        if (r != null && mode().covers(T_MECH)) {
            int total = closeTicks + goodTicks + farTicks;
            if (k(Profile.SPACING) && total > 40 && closeTicks * 100 / total >= 45) {
                reasons.add("you spent " + closeTicks * 100 / total + "% of the fight inside " + SPACE_CLOSE + " blocks. Keep about 3 blocks and make them come to you.");
            }
            if (k(Profile.SPACING) && r.oppReachN >= 3 && r.oppReachAvg - r.reachAvg > 0.25) {
                reasons.add(String.format("they out-reached you (%.2f vs %.2f). Space so they whiff first.", r.oppReachAvg, r.reachAvg));
            }
            if (k(Profile.RESETS) && r.taken >= 4 && r.resetsTried == 0) {
                reasons.add("you took " + r.taken + " hits and never jump reset. Jump as you're hit to cut knockback.");
            } else if (k(Profile.RESETS) && lateResets + earlyResets >= 2 && lateResets + earlyResets > r.resetsOk) {
                reasons.add("your jump resets were off (" + lateResets + " late, " + earlyResets + " early). Jump the moment the hit lands.");
            }
            if (k(Profile.COMBOS) && r.bestCombo <= 2 && r.hitsDealt >= 8) {
                reasons.add("you never strung more than " + r.bestCombo + " hits together. Hit first and w-tap to start combos instead of trading.");
            } else if (k(Profile.COMBOS) && combosBroken + combosDropped >= 2) {
                reasons.add("you lost " + (combosBroken + combosDropped) + " combos (" + combosBroken + " broken by their hit, " + combosDropped
                        + " let go). Keep w-tapping and stay in range to hold them.");
            }
            if (melee() && oppCrits >= 4 && oppCrits * 2 >= r.taken) {
                reasons.add(oppCrits + " of their " + r.taken + " hits were crits. Back out with S as they jump in, or hit them first while they're in the air.");
            }
            if (k(Profile.COMBOS) && oppResetChances >= 5 && oppJumpResets * 100 / oppResetChances >= 40) {
                reasons.add("they jump reset " + oppJumpResets + " of your " + oppResetChances + " hits"
                        + (oppJumpResets > 0 && oppResetTimingSum / (double) oppJumpResets <= 1.5 ? ", well timed" : "")
                        + ". Delay your hits until they've jumped, or win with spacing instead of trades.");
            }
            if (k(Profile.KNOCKBACK) && momentumLow <= -4) {
                reasons.add("they strung " + Math.max(-momentumLow, maxOppCombo) + " hits together on you. Jump reset, hold S and strafe out of a combo instead of swinging back into it.");
            }
        }

        // 6d. shields, utility and heals
        if (r != null) ShieldCoach.review(reasons);
        if (r != null) GuideCoach.review(reasons);

        // 7. high ground
        if (r != null && mode() != CoachMode.CRYSTAL && fightTicks > 40 && higherTicks * 2 > fightTicks) {
            reasons.add("they held the high ground most of the fight. Get level or higher before trading.");
        }

        if (reasons.isEmpty()) {
            if (r == null) return "no clear decision stood out. Check where the hits came from in your recording.";
            return "no decision stood out: you landed " + r.hitsDealt + " hits and took " + r.taken
                    + ". This one came down to mechanics.";
        }
        String out = cap(reasons.get(0));
        if (reasons.size() > 1) out += " Also: " + reasons.get(1);
        return out;
    }

    private static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    // ------------------------------------------------------------------ for the panel

    public static String focusName() { return Prefs.Coach.FOCUS_NAMES[Prefs.Coach.FOCUS.i()]; }

    /** No separate focus any more: picking a gamemode turns on everything for it. */
    public static String focusTally() { return null; }

    /** Demo prompts for the HUD editor and menu previews. */
    public static List<Prompt> demoPrompts() {
        long now = System.currentTimeMillis();
        if (mode() == CoachMode.SWORD) {
            return List.of(new Prompt("They're comboing you (3 hits). Jump reset each hit to cut the knockback, then strafe out of their line.",
                            Theme.BAD, now - 1000, T_MECH, 600000, "demo1"),
                    new Prompt("They jump reset 4 of your 7 hits. Delay your hits: let them jump, then hit as they come down.",
                            Theme.INFO, now - 1000, T_MECH, 600000, "demo2"));
        }
        if (mode().has(CoachMode.Flag.SHIELD)) {
            return List.of(new Prompt("Shield disabled: swap to sword and crit, or stun web under them. Secondary every disable.",
                            Theme.GOOD, now - 1000, T_MECH, 600000, "demo1"),
                    new Prompt("You got hit placing utility inside their reach. Place webs and lava from 4 blocks.",
                            Theme.WARN, now - 1000, T_MECH, 600000, "demo2"));
        }
        return List.of(new Prompt("Opponent pearled away. That pearl is spent.", Theme.INFO, now - 1000, T_READS, 600000, "demo1"),
                new Prompt("Void behind you (1 block). Move the fight away from it.", Theme.BAD, now - 1000, T_EDGE, 600000, "demo2"));
    }
}
