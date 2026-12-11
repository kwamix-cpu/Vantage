package vantage.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import vantage.data.FightRecord;
import vantage.replay.ReplayItems;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The kit-specific numbers for each fight, for the Profile's kit skills: potting, your shield, armour and mending,
 * crystals and anchors, totems, mace and spear, bow and rod. Measurement only: it reads what you, your inventory and
 * the server's packets show, and never presses a key or acts for you.
 *
 * Items you use are read from your inventory going down (a crystal, anchor, glowstone, XP bottle, pearl, wind charge
 * or healing pot fewer than last tick), so swapping slots in the same tick doesn't hide them. Shield blocks and breaks
 * come from the server's shield sounds; totem pops from its totem event.
 */
public final class KitStats {
    private KitStats() {}

    // ------------------------------------------------------------------ this fight
    static int potsThrown, potsLanded, potsWasted, potMsSum, potMsN;
    static int shieldBlocks, shieldTicks, fightTicks;
    static int armourLow = -1, armourBroke, armourRepaired, xpBottles;
    static int crystalsPlaced, crystalsBroken, crystalMsSum, crystalMsN, dTaps;
    static int anchors, anchorCharges, anchorMsSum, anchorMsN;
    static int popsDealt, popsTaken, retotemMsSum, retotemN;
    static int maceHits, smashHits, smashTries, fallSum, fallMax, breachHits, stunSlams, stunChances, windCharges;
    static int spearSwings, spearHits, lunges, lungeHits;
    static int projShots, projHits;
    static int pearls;

    // ------------------------------------------------------------------ state between ticks
    private static final Map<String, Integer> LAST_COUNT = new HashMap<>();
    private static boolean countsReady;
    private static boolean heldPot;
    private static long potSwitchAt;
    private static final ArrayDeque<float[]> PENDING_POTS = new ArrayDeque<>();   // {health at throw, ticks left}
    private static float lastHealth = -1;
    private static final Map<Integer, Long> CRYSTALS = new HashMap<>();             // entity id -> first seen
    private static final long[] PLACES = new long[8];                                // your last crystal places
    private static int placeN;
    private static long lastCrystalPlace, lastCrystalBreak, lastAnchorPlace, lastAnchorCharge;
    private static final Set<Integer> SEEN = new HashSet<>();                       // my arrows and hooks already counted
    private static final Map<Integer, Long> PROJ_NEAR = new HashMap<>();             // player id -> last time your arrow or hook was by them
    private static long lastSpearSwing, lastLungeAt, lastMeleeAt, lastAxeOnShield;
    private static boolean axeShieldUsed;
    private static final Map<Integer, Integer> OPP_HURT = new HashMap<>();          // player id -> hurtTime last tick
    private static final int[] armourPct = new int[4];
    private static final String[] armourId = new String[4];
    private static long poppedAt;
    private static final ConcurrentLinkedQueue<Object> PACKETS = new ConcurrentLinkedQueue<>();

    private static final EquipmentSlot[] ARMOUR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final String[] COUNTED = {"end_crystal", "respawn_anchor", "glowstone", "experience_bottle", "ender_pearl", "wind_charge", "pot"};

    /** A new fight started: zero this fight's numbers. */
    static void reset() {
        potsThrown = potsLanded = potsWasted = potMsSum = potMsN = 0;
        shieldBlocks = shieldTicks = fightTicks = 0;
        armourLow = -1;
        armourBroke = armourRepaired = xpBottles = 0;
        crystalsPlaced = crystalsBroken = crystalMsSum = crystalMsN = dTaps = 0;
        anchors = anchorCharges = anchorMsSum = anchorMsN = 0;
        popsDealt = popsTaken = retotemMsSum = retotemN = 0;
        maceHits = smashHits = smashTries = fallSum = fallMax = breachHits = stunSlams = stunChances = windCharges = 0;
        spearSwings = spearHits = lunges = lungeHits = 0;
        projShots = projHits = 0;
        pearls = 0;
        PENDING_POTS.clear();
        java.util.Arrays.fill(armourId, null);
        poppedAt = 0;
    }

    /** The fight ended: copy its numbers into the saved fight. */
    static void writeTo(FightRecord r) {
        r.potsThrown = potsThrown; r.potsLanded = potsLanded; r.potsWasted = potsWasted; r.potMs = potMsSum; r.potMsN = potMsN;
        r.shieldBlocks = shieldBlocks; r.shieldTicks = shieldTicks; r.fightTicks = fightTicks;
        r.armourLow = armourLow; r.armourBroke = armourBroke; r.armourRepaired = armourRepaired; r.xpBottles = xpBottles;
        r.crystalsPlaced = crystalsPlaced; r.crystalsBroken = crystalsBroken; r.crystalMs = crystalMsSum; r.crystalMsN = crystalMsN; r.dTaps = dTaps;
        r.anchors = anchors; r.anchorCharges = anchorCharges; r.anchorMs = anchorMsSum; r.anchorMsN = anchorMsN;
        r.popsDealt = popsDealt; r.popsTaken = popsTaken; r.retotemMs = retotemMsSum; r.retotemN = retotemN;
        r.maceHits = maceHits; r.smashHits = smashHits; r.smashTries = smashTries; r.fallSum = fallSum; r.fallMax = fallMax;
        r.breachHits = breachHits; r.stunSlams = stunSlams; r.stunChances = stunChances; r.windCharges = windCharges;
        r.spearSwings = spearSwings; r.spearHits = spearHits; r.lunges = lunges; r.lungeHits = lungeHits;
        r.projShots = projShots; r.projHits = projHits;
        r.pearls = pearls;
    }

    // ------------------------------------------------------------------ hooks

    /** Every packet, on the network thread: only keeps the few it needs for the next tick. */
    public static void onPacket(Object packet) {
        boolean want = packet instanceof ClientboundSoundPacket sp ? sp.getSound().value() == SoundEvents.SHIELD_BLOCK.value()
                : packet instanceof ClientboundEntityEventPacket ep && ep.getEventId() == 35;
        if (want) {
            if (PACKETS.size() < 256) PACKETS.add(packet);
        }
    }

    /** Any Attack click by you, hit or miss (from Combat). */
    static void onSwing(Player me) {
        if (me == null) return;
        long now = System.currentTimeMillis();
        String held = id(me.getMainHandItem());
        if (held.endsWith("spear")) {
            lastSpearSwing = now;
            if (FightTracker.active()) spearSwings++;
            if (hasEnchant(me.getMainHandItem(), Enchantments.LUNGE)) {
                lastLungeAt = now;
                if (FightTracker.active()) lunges++;
            }
        }
        if (held.equals("mace") && FightTracker.active() && me.fallDistance >= 1.5) smashTries++;
    }

    /** You attacked an entity (from Combat, before vanilla resets the charge); players and end crystals. */
    static void onAttack(Player me, Entity target) {
        long now = System.currentTimeMillis();
        if ("minecraft:end_crystal".equals(typeId(target))) {
            Long seen = CRYSTALS.remove(target.getId());
            if (FightTracker.active()) {
                crystalsBroken++;
                if (seen != null && now - seen <= 2000 && placedAround(seen)) { crystalMsSum += (int) (now - seen); crystalMsN++; }
                if (now - lastCrystalBreak <= 500) dTaps++;
            }
            lastCrystalBreak = now;
            return;
        }
        if (!(target instanceof Player p) || !FightTracker.isRealPlayer(p)) return;
        lastMeleeAt = now;
        ItemStack hand = me.getMainHandItem();
        String held = id(hand);
        boolean blocking = p.isBlocking();
        if (held.endsWith("_axe") && blocking) {
            lastAxeOnShield = now;
            axeShieldUsed = false;
            if (FightTracker.active()) stunChances++;
        }
        if (held.equals("mace")) {
            maceHits++;
            if (now - lastAxeOnShield <= 250 && !axeShieldUsed) { stunSlams++; axeShieldUsed = true; }
            double fall = me.fallDistance;
            if (fall >= 1.5) {
                smashHits++;
                smashTries = Math.max(smashTries, smashHits);
                int t = (int) Math.round(fall * 10);
                fallSum += t;
                fallMax = Math.max(fallMax, t);
            }
            if (hasEnchant(hand, Enchantments.BREACH)) breachHits++;
        }
    }

    // ------------------------------------------------------------------ every tick

    public static void tick(Minecraft mc) {
        Player me = mc.player;
        if (me == null || mc.level == null) {
            PACKETS.clear();
            countsReady = false;
            lastHealth = -1;
            return;
        }
        long now = System.currentTimeMillis();
        boolean fight = FightTracker.active();
        packets(mc, me, now, fight);
        inventory(me, now, fight);
        health(me);
        if (fight) {
            fightTicks++;
            if (me.isBlocking()) shieldTicks++;
            armour(me);
        }
        // nearby players: only scan entities when someone you could fight is close
        if (fight || someoneNear(mc, me)) {
            entities(mc, me, now, fight);
            hurts(mc, me, now);
        } else {
            CRYSTALS.clear();
            OPP_HURT.clear();
            PROJ_NEAR.clear();
        }
    }

    private static void packets(Minecraft mc, Player me, long now, boolean fight) {
        Object o;
        Player opp = FightTracker.target();
        while ((o = PACKETS.poll()) != null) {
            try {
                if (o instanceof ClientboundSoundPacket sp) {
                    if (!fight) continue;
                    if (sp.getSound().value() != SoundEvents.SHIELD_BLOCK.value()) continue;
                    // the block sound plays where the blocker stands: yours if it's on you and not on them
                    double dMe = dist2(me, sp.getX(), sp.getY(), sp.getZ());
                    double dOpp = opp == null || opp.isRemoved() ? Double.MAX_VALUE : dist2(opp, sp.getX(), sp.getY(), sp.getZ());
                    if (dMe <= 1.5 * 1.5 && dMe < dOpp) shieldBlocks++;
                } else if (o instanceof ClientboundEntityEventPacket ep) {
                    Entity e = ep.getEntity(mc.level);
                    if (e == null) continue;
                    if (e == me) {
                        if (fight) popsTaken++;
                        poppedAt = now;
                    } else if (fight && e == opp) popsDealt++;
                }
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("kit packet read failed", t);
            }
        }
    }

    private static double dist2(Player p, double x, double y, double z) {
        double dx = p.getX() - x, dy = p.getY() - y, dz = p.getZ() - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Items used this tick, from your inventory's counts going down. */
    private static void inventory(Player me, long now, boolean fight) {
        Map<String, Integer> c = new HashMap<>();
        var inv = me.getInventory();
        int size = inv.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            String id = id(st);
            String key = id.equals("splash_potion") ? (healing(st) ? "pot" : null) : id;
            if (key == null) continue;
            for (String k : COUNTED) if (k.equals(key)) { c.merge(k, st.getCount(), Integer::sum); break; }
        }
        // the pot in your hand: when you switched to it, for pot speed
        boolean potNow = id(me.getMainHandItem()).equals("splash_potion") && healing(me.getMainHandItem());
        if (potNow && !heldPot) potSwitchAt = now;
        heldPot = potNow;
        if (countsReady && me.isAlive()) {
            for (String k : COUNTED) {
                int was = LAST_COUNT.getOrDefault(k, 0), is = c.getOrDefault(k, 0);
                int used = was - is;
                if (used <= 0 || used > 8) continue;   // more than 8 at once is a drop or a chest, not use
                used(k, used, me, now, fight);
            }
        }
        LAST_COUNT.clear();
        LAST_COUNT.putAll(c);
        countsReady = true;
    }

    private static void used(String k, int n, Player me, long now, boolean fight) {
        switch (k) {
            case "end_crystal" -> {
                lastCrystalPlace = now;
                PLACES[placeN++ % PLACES.length] = now;
                if (fight) crystalsPlaced += n;
            }
            case "respawn_anchor" -> {
                lastAnchorPlace = now;
                if (fight) anchors += n;
            }
            case "glowstone" -> {
                lastAnchorCharge = now;
                if (fight) {
                    anchorCharges += n;
                    if (now - lastAnchorPlace <= 3000) { anchorMsSum += (int) (now - lastAnchorPlace); anchorMsN++; lastAnchorPlace = 0; }
                }
            }
            case "experience_bottle" -> { if (fight) xpBottles += n; }
            case "ender_pearl" -> { if (fight) pearls += n; }
            case "wind_charge" -> { if (fight) windCharges += n; }
            case "pot" -> {
                if (!fight) return;
                potsThrown += n;
                if (now - potSwitchAt <= 2000) { potMsSum += (int) (now - potSwitchAt); potMsN++; }
                potSwitchAt = now;   // a second pot from the same stack: timed from this throw
                for (int i = 0; i < n; i++) PENDING_POTS.add(new float[]{me.getHealth(), 30});
            }
            default -> { }
        }
    }

    /** Each pot thrown waits up to 1.5 s for its heal; one that never heals you, or heals you from near full, is wasted. */
    private static void health(Player me) {
        float h = me.getHealth(), max = me.getMaxHealth();
        float rise = lastHealth < 0 ? 0 : h - lastHealth;
        lastHealth = h;
        if (PENDING_POTS.isEmpty()) return;
        if (rise >= 2.5f) {
            float[] p = PENDING_POTS.poll();
            potsLanded++;
            if (p[0] > max - 4) potsWasted++;    // more than half the pot healed nothing
        }
        for (float[] p : PENDING_POTS) p[1]--;
        while (!PENDING_POTS.isEmpty() && PENDING_POTS.peek()[1] <= 0) {
            float[] p = PENDING_POTS.poll();
            // full health already: nothing to heal, so it couldn't show a rise
            if (p[0] >= max - 0.5f) potsLanded++;
            potsWasted++;
        }
    }

    /** Your armour: its lowest point this fight, pieces that broke, and durability won back (mending). */
    private static void armour(Player me) {
        int sum = 0, n = 0;
        for (int i = 0; i < 4; i++) {
            ItemStack st = me.getItemBySlot(ARMOUR[i]);
            String id = st.isEmpty() ? null : id(st);
            int pct = -1;
            if (id != null && st.isDamageableItem() && st.getMaxDamage() > 0) {
                pct = Math.round(100f * (st.getMaxDamage() - st.getDamageValue()) / st.getMaxDamage());
                sum += pct;
                n++;
            }
            if (armourId[i] != null) {
                if (id == null && armourPct[i] >= 0 && armourPct[i] <= 10) armourBroke++;
                else if (id != null && id.equals(armourId[i]) && pct > armourPct[i] && armourPct[i] >= 0) armourRepaired += pct - armourPct[i];
            }
            armourId[i] = id;
            armourPct[i] = pct;
        }
        if (n > 0) {
            int avg = sum / n;
            armourLow = armourLow < 0 ? avg : Math.min(armourLow, avg);
        }
        // re-totem: how long a totem took to be back in your off-hand after a pop
        if (poppedAt > 0) {
            long since = System.currentTimeMillis() - poppedAt;
            if (id(me.getOffhandItem()).equals("totem_of_undying") && since > 0) {
                retotemMsSum += (int) since;
                retotemN++;
                poppedAt = 0;
            } else if (since > 5000) poppedAt = 0;
        }
    }

    /** Did you place a crystal within a second of this time? Your inventory and the crystal arrive in either order. */
    private static boolean placedAround(long t) {
        for (long p : PLACES) if (p != 0 && Math.abs(p - t) <= 1000) return true;
        return false;
    }

    private static boolean someoneNear(Minecraft mc, Player me) {
        for (Player p : mc.level.players()) {
            if (p != me && !p.isSpectator() && p.distanceToSqr(me) <= 16 * 16) return true;
        }
        return false;
    }

    /** End crystals as they appear (for place-to-break), and your arrows and rod hooks as they leave. */
    private static void entities(Minecraft mc, Player me, long now, boolean fight) {
        AABB box = me.getBoundingBox().inflate(16);
        Set<Integer> live = new HashSet<>();
        Player opp = FightTracker.target();
        try {
            for (Entity e : mc.level.getEntities((Entity) null, box, x -> true)) {
                String type = typeId(e);
                if (type.equals("minecraft:end_crystal")) {
                    live.add(e.getId());
                    // when it appeared; it's yours if you placed a crystal around then (checked when you break it)
                    CRYSTALS.putIfAbsent(e.getId(), now);
                } else if ((type.endsWith("arrow") || type.equals("minecraft:fishing_bobber")) && e instanceof Projectile pr && pr.getOwner() == me) {
                    live.add(-1 - e.getId());
                    if (SEEN.add(e.getId()) && fight) projShots++;
                    for (Player p : mc.level.players()) if (p != me && e.distanceToSqr(p) <= 3 * 3) PROJ_NEAR.put(p.getId(), now);
                }
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("kit entity scan failed", t);
        }
        PROJ_NEAR.values().removeIf(t -> now - t > 1000);
        CRYSTALS.keySet().removeIf(id -> !live.contains(id));
        SEEN.removeIf(id -> !live.contains(-1 - id));
    }

    /**
     * Players getting hurt: hits that don't come from your melee (a crystal or anchor you set off, an arrow or rod, a
     * spear jab) are counted here, and can start a fight the same way your first melee hit does.
     */
    private static void hurts(Minecraft mc, Player me, long now) {
        Map<Integer, Integer> next = new HashMap<>();
        for (Player p : mc.level.players()) {
            if (p == me || p.distanceToSqr(me) > 16 * 16) continue;
            int ht = p.hurtTime;
            next.put(p.getId(), ht);
            Integer was = OPP_HURT.get(p.getId());
            if (was == null || ht <= was || !FightTracker.isRealPlayer(p)) continue;
            if (now - lastMeleeAt <= 350) continue;   // your melee hit (its hurt shows up after your ping): already counted
            // a crystal you broke goes off at once; an anchor goes off when you click it after charging
            boolean explosive = now - lastCrystalBreak <= 400 || now - lastAnchorCharge <= 1500;
            Long pn = PROJ_NEAR.get(p.getId());
            boolean proj = pn != null && now - pn <= 300;
            boolean spear = now - lastSpearSwing <= 300 && p.distanceToSqr(me) <= 6 * 6;
            if (!explosive && !proj && !spear) continue;
            if (!FightTracker.engage(p)) continue;
            // the hit that started the fight came before its swing or shot could be counted
            if (proj) { projHits++; projShots = Math.max(projShots, projHits); }
            if (spear) {
                spearHits++;
                spearSwings = Math.max(spearSwings, spearHits);
                if (now - lastLungeAt <= 600) { lungeHits++; lunges = Math.max(lunges, lungeHits); }
            }
        }
        OPP_HURT.clear();
        OPP_HURT.putAll(next);
    }

    // ------------------------------------------------------------------ helpers

    private static String id(ItemStack st) {
        String id = st == null || st.isEmpty() ? null : ReplayItems.id(st);
        if (id == null) return "";
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    private static boolean healing(ItemStack st) {
        try {
            PotionContents pc = st.get(DataComponents.POTION_CONTENTS);
            if (pc == null) return false;
            for (MobEffectInstance e : pc.getAllEffects()) if (e.getEffect().value() == MobEffects.INSTANT_HEALTH.value()) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasEnchant(ItemStack st, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        try {
            for (var h : st.getEnchantments().keySet()) if (h.is(key)) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String typeId(Entity e) {
        try {
            return String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
        } catch (Throwable t) {
            return "";
        }
    }
}
