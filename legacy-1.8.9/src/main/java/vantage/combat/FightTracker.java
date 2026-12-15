package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import vantage.coach.GameMode;
import vantage.coach.ModeDetect;
import vantage.coach.Scoring;
import vantage.data.FightLog;
import vantage.data.FightRecord;
import vantage.hud.FightSummary;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Watches your fights from the client: which of your swings land (the target's hurt animation starts shortly
 * after), hits you take, combos, crits, sprint resets, block-hits, jump resets, rods, arrows, pots and heals.
 * A fight starts on the first hit either way and ends on a death, a Hypixel win/lose title, leaving the world,
 * or a quiet spell. Finished fights are graded, saved and summarised.
 */
public final class FightTracker {
    private static final int QUIET_TICKS = 200;      // 10 s without hits ends a fight
    private static final int BOW_QUIET_TICKS = 400;
    private static final int EXCHANGE_GAP = 20;      // 1 s with no hits starts a new exchange
    private static final int CONFIRM_TICKS = 8;      // how long a swing may wait for its hit to show (ping)

    private static FightRecord fight;
    private static EntityPlayer opponent;
    private static String opponentName;
    private static int tick, startTick, lastHitTick, lastMyLandTick, lastTakenTick = -999;
    private static int myCombo, theirCombo;
    private static boolean sprintResetSinceHit = true;
    private static int lastJumpTick = -999;
    private static boolean wasOnGround = true;
    private static float lastHealth = -1;
    private static int lastRodHitTick = -999, rodHeldTick = -999, lastArrowTick = -999, lastHitSoundTick = -999;
    private static boolean resetCountedForHit;

    private static final Map<Integer, Integer> lastHurt = new HashMap<Integer, Integer>();
    private static final ArrayDeque<Swing> swings = new ArrayDeque<Swing>();
    private static final List<Pot> pots = new ArrayList<Pot>();
    private static int blockCheckUntil = -1;
    private static boolean blockCounted = true;
    private static final Map<Long, Integer> clickSeconds = new HashMap<Long, Integer>();

    /** Live numbers for the HUD and coach. */
    public static int liveLanded, liveTaken, liveCombo, liveTheirCombo;
    public static double lastReach;
    public static long lastReachAt;

    private static final class Swing {
        final EntityPlayer target; final int tick; final double reach; final boolean crit, sprint, wTap;
        Swing(EntityPlayer target, int tick, double reach, boolean crit, boolean sprint, boolean wTap) {
            this.target = target; this.tick = tick; this.reach = reach; this.crit = crit; this.sprint = sprint; this.wTap = wTap;
        }
    }

    private static final class Pot { final int tick; final float health; float best; Pot(int t, float h) { tick = t; health = h; best = h; } }

    private FightTracker() {}

    public static boolean active() { return fight != null; }

    public static EntityPlayer opponent() { return fight == null ? null : opponent; }

    public static String opponentName() { return opponentName; }

    public static FightRecord current() { return fight; }

    public static int ticksSinceTaken() { return tick - lastTakenTick; }

    // ---------------------------------------------------------------- events from Vantage's event handler

    /** You attacked an entity (fires as you swing at something in your crosshair). */
    public static void onAttack(Entity target) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP me = mc.thePlayer;
        if (!(target instanceof EntityOtherPlayerMP) || me == null) return;
        EntityPlayer t = (EntityPlayer) target;
        if (t.isInvisible() && t.getHealth() <= 0) return;
        double reach = reach(me, t);
        lastReach = reach;
        lastReachAt = System.currentTimeMillis();
        if (fight != null && t != opponent && tick - lastHitTick > 60) switchOpponent(t);
        if (fight != null && t != opponent) return; // someone else in a team fight: ignore
        if (t.hurtResistantTime > 10) {
            if (fight != null) fight.iframeSwings++;
            return;
        }
        boolean crit = me.fallDistance > 0.0F && !me.onGround && !me.isOnLadder() && !me.isInWater()
                && !me.isPotionActive(Potion.blindness) && me.ridingEntity == null;
        boolean sprint = me.isSprinting();
        swings.add(new Swing(t, tick, reach, crit, sprint, sprint && sprintResetSinceHit));
        sprintResetSinceHit = false;
        if (fight != null) fight.attacksInRange++;
    }

    /** A left click (any, hit or not). */
    public static void onLeftClick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (fight == null || mc.thePlayer == null) return;
        fight.clicks++;
        long sec = System.currentTimeMillis() / 1000L;
        Integer n = clickSeconds.get(sec);
        clickSeconds.put(sec, n == null ? 1 : n + 1);
        MovingObjectPosition mop = mc.objectMouseOver;
        boolean onEntity = mop != null && mop.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY;
        if (!onEntity && opponent != null && mc.thePlayer.getDistanceToEntity(opponent) < 4.2) fight.missedSwings++;
    }

    /** Right click in the air or on a block with this item. */
    public static void onUse(ItemStack stack, boolean onBlock) {
        Minecraft mc = Minecraft.getMinecraft();
        if (stack == null || mc.thePlayer == null) return;
        if (stack.getItem() == Items.fishing_rod) {
            rodHeldTick = tick;
            if (mc.thePlayer.fishEntity == null && fight != null) fight.rodThrows++;
        } else if (stack.getItem() instanceof ItemPotion && ItemPotion.isSplash(stack.getMetadata()) && heals(stack)) {
            if (fight != null) {
                fight.potsThrown++;
                if (mc.thePlayer.getHealth() >= mc.thePlayer.getMaxHealth() - 4) fight.potsWasted++;
            }
            pots.add(new Pot(tick, mc.thePlayer.getHealth()));
        } else if (onBlock && stack.getItem() instanceof ItemBlock && fight != null) {
            fight.blocksPlaced++;
        }
    }

    public static void onArrowLoose() {
        lastArrowTick = tick;
        if (fight != null) fight.arrowsShot++;
    }

    /** The "ding" Minecraft plays when your arrow hits a player. */
    public static void onArrowHitSound() {
        lastHitSoundTick = tick;
        if (fight != null) fight.arrowsHit++;
    }

    public static void onEaten(ItemStack stack) {
        Minecraft mc = Minecraft.getMinecraft();
        if (fight == null || stack == null || stack.getItem() != Items.golden_apple && !isHead(stack)) return;
        fight.heals++;
        boolean underFire = tick - lastTakenTick < 20;
        boolean full = mc.thePlayer.getHealth() >= mc.thePlayer.getMaxHealth() - 1 && stack.getMetadata() == 0 && !isHead(stack);
        if (underFire || full) fight.badHeals++;
    }

    /** A title appeared (Hypixel shows VICTORY!, GAME OVER! and so on). */
    public static void onTitle(String title) {
        if (fight == null || title == null) return;
        String t = title.toUpperCase();
        if (t.contains("VICTORY") || t.contains("WINNER") || t.contains("YOU WIN")) end("WIN");
        else if (t.contains("GAME OVER") || t.contains("YOU DIED") || t.contains("DEFEAT") || t.contains("YOU LOST")) end("LOSS");
    }

    public static void onWorldChange() {
        if (fight != null) end("UNKNOWN");
        lastHurt.clear();
        swings.clear();
        pots.clear();
        opponent = null;
        lastHealth = -1;
    }

    // ---------------------------------------------------------------- per tick

    public static void tick(Minecraft mc) {
        tick++;
        EntityPlayerSP me = mc.thePlayer;
        if (me == null || mc.theWorld == null) return;

        if (!me.isSprinting() || me.movementInput == null || me.movementInput.moveForward <= 0) sprintResetSinceHit = true;
        if (me.getHeldItem() != null && me.getHeldItem().getItem() == Items.fishing_rod) rodHeldTick = tick;

        // jumps (for jump resets)
        if (wasOnGround && !me.onGround && me.motionY > 0.3) {
            lastJumpTick = tick;
            if (fight != null && tick - lastTakenTick <= 2 && !resetCountedForHit) { fight.resets++; resetCountedForHit = true; }
        }
        wasOnGround = me.onGround;

        // your health
        float hp = me.getHealth();
        if (fight != null && lastHealth >= 0 && hp < lastHealth) fight.healthLost += lastHealth - hp;
        lastHealth = hp;
        for (Iterator<Pot> it = pots.iterator(); it.hasNext(); ) {
            Pot p = it.next();
            if (hp > p.best) p.best = hp;
            if (tick - p.tick >= 30) {
                if (fight != null && p.best - p.health >= 2) fight.potsLanded++;
                it.remove();
            }
        }

        // hits you take
        int myPrev = prevHurt(me);
        if (me.hurtTime > myPrev && me.hurtTime >= 9) onHurt(mc, me);

        // hits on other players
        for (EntityPlayer p : mc.theWorld.playerEntities) {
            if (p == me) continue;
            int prev = prevHurt(p);
            if (p.hurtTime > prev && p.hurtTime >= 9) onOtherHurt(p);
        }

        // swings that never showed a hit
        while (!swings.isEmpty() && tick - swings.peekFirst().tick > CONFIRM_TICKS) swings.pollFirst();

        // block-hit after your hit
        if (fight != null && !blockCounted && tick <= blockCheckUntil && me.isBlocking()) {
            fight.blockHits++;
            blockCounted = true;
        }

        if (fight == null) return;
        boolean bowMode = ModeDetect.current() == GameMode.BOW;
        if (me.getHealth() <= 0 || me.isDead || mc.currentScreen instanceof GuiGameOver) { end("LOSS"); return; }
        if (opponent != null && (opponent.isDead || opponent.getHealth() <= 0)) {
            if (tick - lastMyLandTick < 80 || mc.theWorld.getEntityByID(opponent.getEntityId()) == null) { fight.oppEndHealth = 0; end("WIN"); return; }
        }
        if (tick - lastHitTick > (bowMode ? BOW_QUIET_TICKS : QUIET_TICKS)) end("UNKNOWN");
    }

    private static int prevHurt(EntityPlayer p) {
        Integer prev = lastHurt.put(p.getEntityId(), p.hurtTime);
        return prev == null ? p.hurtTime : prev;
    }

    private static void onHurt(Minecraft mc, EntityPlayerSP me) {
        EntityPlayer attacker = nearestAttacker(mc, me);
        if (attacker == null) return;  // fall damage, fire, poison...
        if (fight == null) start(mc, attacker);
        else if (attacker != opponent) {
            if (tick - lastHitTick > 60) switchOpponent(attacker); else return;
        }
        if (tick - lastHitTick > EXCHANGE_GAP) fight.exchanges++;
        fight.taken++;
        liveTaken = fight.taken;
        theirCombo++;
        liveTheirCombo = theirCombo;
        if (theirCombo > fight.longestTaken) fight.longestTaken = theirCombo;
        myCombo = 0;
        liveCombo = 0;
        lastTakenTick = tick;
        lastHitTick = tick;
        resetCountedForHit = false;
        if (tick - lastJumpTick <= 1) { fight.resets++; resetCountedForHit = true; }
    }

    private static void onOtherHurt(EntityPlayer p) {
        Minecraft mc = Minecraft.getMinecraft();
        Swing s = null;
        for (Iterator<Swing> it = swings.iterator(); it.hasNext(); ) {
            Swing w = it.next();
            if (w.target == p) { s = w; it.remove(); break; }
        }
        if (s != null) { landed(mc, p, s); return; }
        // not a sword hit: a rod hook or an arrow of yours?
        EntityPlayerSP me = mc.thePlayer;
        boolean rod = me.fishEntity != null && me.fishEntity.getDistanceToEntity(p) < 2.5 || (tick - rodHeldTick < 3 && me.getDistanceToEntity(p) < 8);
        if (rod && (fight == null || p == opponent)) {
            if (fight == null) start(mc, p);
            fight.rodHits++;
            lastRodHitTick = tick;
            markHitTick(true);
            return;
        }
        if (tick - lastArrowTick < 60 && tick - lastHitSoundTick <= 2 && fight == null) {
            start(mc, p);
            fight.arrowsShot++;
            fight.arrowsHit++;
            markHitTick(true);
        } else if (tick - lastHitSoundTick <= 2 && fight != null && p == opponent) {
            markHitTick(true);
        }
    }

    private static void landed(Minecraft mc, EntityPlayer p, Swing s) {
        if (fight == null) { start(mc, p); fight.attacksInRange++; }
        markHitTick(true);
        fight.landed++;
        liveLanded = fight.landed;
        fight.reachSum += s.reach;
        fight.reachCount++;
        if (s.reach > fight.maxReach) fight.maxReach = s.reach;
        if (s.crit) fight.crits++;
        if (s.sprint) fight.sprintHits++;
        if (s.wTap) fight.wTapHits++;
        myCombo++;
        liveCombo = myCombo;
        theirCombo = 0;
        liveTheirCombo = 0;
        if (myCombo == 3) fight.comboHits += 3; else if (myCombo > 3) fight.comboHits++;
        if (myCombo > fight.bestCombo) fight.bestCombo = myCombo;
        if (tick - lastRodHitTick <= 30) { fight.rodFollowUps++; lastRodHitTick = -999; }
        lastMyLandTick = tick;
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held != null && held.getItem() instanceof ItemSword) { blockCheckUntil = tick + 6; blockCounted = false; }
    }

    /** A hit of yours landed (any kind): counts toward first hits and keeps the fight alive. */
    private static void markHitTick(boolean mine) {
        if (tick - lastHitTick > EXCHANGE_GAP) {
            fight.exchanges++;
            if (mine) fight.firstHits++;
        }
        lastHitTick = tick;
    }

    private static EntityPlayer nearestAttacker(Minecraft mc, EntityPlayerSP me) {
        EntityPlayer best = null;
        double bestD = 7.0;
        if (opponent != null && !opponent.isDead && me.getDistanceToEntity(opponent) < 7.0) return opponent;
        for (EntityPlayer p : mc.theWorld.playerEntities) {
            if (p == me || p.isInvisible() && p.getHealth() <= 0) continue;
            double d = me.getDistanceToEntity(p);
            if (d < bestD && (p.isSwingInProgress || p.swingProgress > 0)) { best = p; bestD = d; }
        }
        if (best == null && tick - lastArrowTick > 0) {
            // arrows and rods from range: the opponent you were already fighting
            if (opponent != null && !opponent.isDead) return opponent;
        }
        return best;
    }

    private static void start(Minecraft mc, EntityPlayer p) {
        fight = new FightRecord();
        fight.time = System.currentTimeMillis();
        fight.mode = ModeDetect.current().name();
        fight.server = mc.getCurrentServerData() == null ? "singleplayer" : mc.getCurrentServerData().serverIP;
        startTick = tick;
        lastHitTick = tick;
        myCombo = theirCombo = 0;
        liveLanded = liveTaken = liveCombo = liveTheirCombo = 0;
        clickSeconds.clear();
        switchOpponent(p);
        lastHealth = mc.thePlayer.getHealth();
    }

    private static void switchOpponent(EntityPlayer p) {
        opponent = p;
        opponentName = p.getName();
        if (fight != null) fight.opponent = opponentName;
        myCombo = theirCombo = 0;
    }

    public static void end(String result) {
        FightRecord f = fight;
        fight = null;
        swings.clear();
        if (f == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        f.result = result;
        f.durationMs = (tick - startTick) * 50L;
        if (mc.thePlayer != null) f.endHealth = mc.thePlayer.getHealth();
        if (opponent != null && f.oppEndHealth < 0) f.oppEndHealth = opponent.getHealth();
        int sum = 0, n = 0;
        for (int c : clickSeconds.values()) if (c >= 2) { sum += c; n++; }
        f.avgCps = n == 0 ? 0 : (double) sum / n;
        opponent = null;
        liveCombo = liveTheirCombo = 0;
        if (f.landed + f.taken + f.rodHits + f.arrowsHit < 3) return; // a stray hit, not a fight
        Scoring.grade(f);
        FightLog.save(f);
        FightSummary.show(f);
    }

    // ---------------------------------------------------------------- helpers

    /** Distance from your eyes to the nearest point of their hitbox. */
    public static double reach(EntityPlayer me, Entity t) {
        Vec3 eye = me.getPositionEyes(1.0F);
        AxisAlignedBB bb = t.getEntityBoundingBox().expand(t.getCollisionBorderSize(), t.getCollisionBorderSize(), t.getCollisionBorderSize());
        double x = clamp(eye.xCoord, bb.minX, bb.maxX), y = clamp(eye.yCoord, bb.minY, bb.maxY), z = clamp(eye.zCoord, bb.minZ, bb.maxZ);
        return eye.distanceTo(new Vec3(x, y, z));
    }

    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }

    @SuppressWarnings("unchecked")
    private static boolean heals(ItemStack s) {
        List<PotionEffect> fx = Items.potionitem.getEffects(s);
        if (fx == null) return false;
        for (PotionEffect e : fx) if (e.getPotionID() == Potion.heal.id || e.getPotionID() == Potion.regeneration.id) return true;
        return false;
    }

    private static boolean isHead(ItemStack s) {
        return s.getItem() == Items.skull || s.hasDisplayName() && s.getDisplayName().toLowerCase().contains("golden head");
    }
}
