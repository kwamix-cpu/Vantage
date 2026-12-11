package vantage.coach;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import vantage.combat.FightTracker;
import vantage.ui.Theme;

import java.util.List;

/**
 * Live coaching from the 1.3.3-beta.11 guides (see guides.txt), for what ShieldCoach and Coach don't already read:
 * Neth Pot gap timing, gap cancels, mirror gaps and saturation; mending at about 400 durability, mending with space,
 * and pushing a player who takes armour off to mend; over-potting and potting in their face; predicting a shield
 * after a gap; backstabs, double crits and the crossbow or bow finish; walls and double webs in UHC; holes and low
 * ground in Crystal; mace smashes, missed drops and stun slams; and a once-a-session settings check.
 *
 * Fair play: it reads only what you can see yourself (what players hold and wear, whether they're eating or
 * shielding, blocks in the world, your own items, health, hunger and settings) and only gives advice. Nothing here
 * presses a key, clicks, swaps an item or acts for you.
 */
public final class GuideCoach {
    private GuideCoach() {}

    // ------------------------------------------------------------------ this fight's counts

    static int gapsHigh, gapCancels, gapCancelPunished, mirrorChances, mirrors;
    static int mends, mendsInFace, overPots, potsInFace, selfPots;
    static int backstabs, doubleCrits, slams, missedDrops, finishes, finishChances;
    private static int armourOffSeen, satLowTicks;

    static int gapsHigh() { return gapsHigh; }
    static int overPots() { return overPots; }
    static int potsInFace() { return potsInFace; }
    static int mendsInFace() { return mendsInFace; }

    // ------------------------------------------------------------------ live state

    private static int tick;
    private static boolean eating;
    private static int eatTicks;
    private static float eatHp;
    private static long cancelAt;
    private static boolean oppEating;
    private static int oppEatTicks;
    private static long oppGapDoneAt;
    private static boolean myGapSinceTheirs;
    private static final int[] oppArmourPct = {-1, -1, -1, -1};
    private static final EquipmentSlot[] ARMOUR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static boolean mendSaid, evenSaid, bufferSaid;
    private static long lastCritAt, lastMyHitAt, lastMaceHitAt;
    private static double peakFall;
    private static final double[] oppDist = new double[8];
    private static int oppDistHead, oppDistN;
    private static boolean setupSaid;

    private static CoachMode mode() { return CoachMode.current(); }

    private static boolean is(CoachMode... ms) {
        CoachMode m = mode();
        for (CoachMode x : ms) if (m == x) return true;
        return false;
    }

    private static boolean potMode() { return is(CoachMode.NETH_POT, CoachMode.DIA_POT); }

    private static boolean mendMode() { return is(CoachMode.NETH_POT, CoachMode.DIA_POT, CoachMode.SMP, CoachMode.DIA_SMP); }

    private static boolean isGap(ItemStack s) { return s != null && (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE)); }

    private static double flat(Player a, Player b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }

    private static String held(Player p) {
        String h = vantage.replay.ReplayItems.mainHandId(p);
        return h == null ? "" : h;
    }

    /** Is p looking away from other? */
    private static boolean facingAway(Player p, Player other) {
        Vec3 look = p.getViewVector(1f);
        double dx = other.getX() - p.getX(), dz = other.getZ() - p.getZ();
        double len = Math.hypot(dx, dz);
        if (len < 1e-3) return false;
        return (look.x * dx + look.z * dz) / len < -0.3;
    }

    private static int count(Player me, net.minecraft.world.item.Item item) {
        var inv = me.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    // ------------------------------------------------------------------ fight start

    static void fightStart(Player me) {
        gapsHigh = gapCancels = gapCancelPunished = mirrorChances = mirrors = 0;
        mends = mendsInFace = overPots = potsInFace = selfPots = 0;
        backstabs = doubleCrits = slams = missedDrops = finishes = finishChances = 0;
        armourOffSeen = satLowTicks = 0;
        cancelAt = oppGapDoneAt = 0;
        oppEating = false;
        oppEatTicks = 0;
        myGapSinceTheirs = true;
        for (int i = 0; i < 4; i++) oppArmourPct[i] = -1;
        mendSaid = evenSaid = bufferSaid = false;
        lastCritAt = lastMyHitAt = lastMaceHitAt = 0;
        peakFall = 0;
        oppDistN = 0;
        if (me == null) return;
        CoachMode m = mode();
        // a totem in your off hand before the fight starts (kit notes: never be caught empty)
        if (m.has(CoachMode.Flag.TOTEM) && !me.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && count(me, Items.TOTEM_OF_UNDYING) > 0) {
            Coach.say("totem:offhand", 30000, Coach.T_READS, "No totem in your off hand. Put one there before the first exchange.", Theme.WARN, false);
        }
        if (!setupSaid) {
            setupSaid = true;
            setupCheck(m);
        }
    }

    /** Once a session: the settings from the guides (Intel Edits, GOCKK). Reads only your own options. */
    private static void setupCheck(CoachMode m) {
        if (!m.covers(Coach.T_MECH)) return;
        try {
            var o = Minecraft.getInstance().options;
            if (o.autoJump().get()) {
                Coach.say("setup:autojump", 0, Coach.T_MECH, "Auto-jump is on. Switch it off: it jumps for you mid-fight and ruins resets and crits.", Theme.INFO, false);
                return;
            }
            if (o.fovEffectScale().get() > 0.01) {
                Coach.say("setup:fov", 0, Coach.T_MECH, "FOV effects are on. Turn them off so sprinting and speed don't change your view mid-fight.", Theme.INFO, false);
                return;
            }
            if (String.valueOf(o.attackIndicator().get()).toUpperCase(java.util.Locale.ROOT).contains("OFF")) {
                Coach.say("setup:indicator", 0, Coach.T_MECH, "The attack indicator is off. Put it on the crosshair so you can see your charge.", Theme.INFO, false);
                return;
            }
            if (potMode() && o.damageTiltStrength().get() > 0.5) {
                Coach.say("setup:tilt", 0, Coach.T_MECH, "Damage tilt is high. Lower it so your screen stays steady while you pot and strafe.", Theme.INFO, false);
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("settings check failed", t);
        }
    }

    // ------------------------------------------------------------------ every tick

    static void tick(Player me, long now) {
        tick++;
        boolean fight = FightTracker.active();
        Player opp = fight ? FightTracker.target() : null;
        boolean oppOk = opp != null && !opp.isRemoved();
        CoachMode m = mode();
        if (!fight || !oppOk) {
            eating = false;
            oppEating = false;
            return;
        }
        double d = flat(me, opp);
        oppDist[oppDistHead] = d;
        oppDistHead = (oppDistHead + 1) % oppDist.length;
        oppDistN = Math.min(oppDistN + 1, oppDist.length);

        if (m.has(CoachMode.Flag.GAP)) {
            myEating(me, opp, d, now);
            theirEating(me, opp, d, now);
        }
        if (mendMode() && tick % 5 == 0) {
            myArmour(me, opp, d);
            theirArmour(opp, d);
        }
        if (mendMode() && tick % 10 == 0) saturation(me);
        if (is(CoachMode.SMP, CoachMode.DIA_SMP)) disengageHeal(me, d, now);
        if (m == CoachMode.UHC && tick % 4 == 0) wall(me, opp, d);
        if (is(CoachMode.AXE, CoachMode.UHC, CoachMode.SMP, CoachMode.DIA_SMP) && tick % 5 == 0) finish(me, opp, d);
        if (m == CoachMode.CRYSTAL && tick % 5 == 0) crystal(me, opp, d);
        if (m.has(CoachMode.Flag.MACE)) mace(me, opp, d, now);
    }

    /** Running: looking away and getting further over the last few ticks. */
    private static boolean running(Player me, Player opp) {
        if (oppDistN < oppDist.length) return false;
        double newest = oppDist[(oppDistHead + oppDist.length - 1) % oppDist.length], oldest = oppDist[oppDistHead];
        return facingAway(opp, me) && newest - oldest > 0.8;
    }

    /** Your gaps in Neth and Dia Pot: eating low (Xicz), and cancelling when they run. */
    private static void myEating(Player me, Player opp, double d, long now) {
        boolean using = me.isUsingItem() && isGap(me.getUseItem());
        if (using && !eating) {
            eating = true;
            eatTicks = 0;
            eatHp = me.getHealth();
            if (!myGapSinceTheirs && oppGapDoneAt > 0 && now - oppGapDoneAt < 6000) mirrors++;
            myGapSinceTheirs = true;
        }
        if (using) {
            eatTicks++;
            if (potMode() && eatTicks >= 6 && d >= 2.5 && d <= 7 && running(me, opp)) {
                Coach.say("gap:cancel", 8000, Coach.T_MECH, "They turned to run while you eat. Cancel the gap (let go of right click) and sprint-crit their back.",
                        Theme.INFO, false);
            }
            return;
        }
        if (!eating) return;
        eating = false;
        if (eatTicks >= 6 && eatTicks < 28) {
            gapCancels++;
            cancelAt = now;
        } else if (eatTicks >= 28 && mode() == CoachMode.NETH_POT && eatHp > 13) {
            gapsHigh++;
        }
    }

    /** Their gaps: mirror it when it's out of reach (GOCKK, kit notes), and expect the shield after it (Nevoy). */
    private static void theirEating(Player me, Player opp, double d, long now) {
        boolean using = opp.isUsingItem() && isGap(opp.getUseItem());
        if (using) {
            if (!oppEating) oppEatTicks = 0;
            oppEating = true;
            oppEatTicks++;
            return;
        }
        if (!oppEating) {
            // a gap of theirs went unanswered
            if (mode() == CoachMode.NETH_POT && oppGapDoneAt > 0 && now - oppGapDoneAt > 1500 && now - oppGapDoneAt < 6000 && !myGapSinceTheirs
                    && d > 5 && Coach.myGaps > 0 && !me.isUsingItem()) {
                Coach.say("gap:mirror", 15000, Coach.T_MECH, "They gapped out of your reach. Mirror it: eat yours now so saturation and absorption stay even.",
                        Theme.INFO, false);
            }
            return;
        }
        oppEating = false;
        if (oppEatTicks < 24) return;
        oppGapDoneAt = now;
        myGapSinceTheirs = me.isUsingItem() && isGap(me.getUseItem());
        if (mode() == CoachMode.NETH_POT && d > 5) mirrorChances++;
        boolean theyShield = opp.getOffhandItem().is(Items.SHIELD);
        if (theyShield && mode().has(CoachMode.Flag.SHIELD) && d <= 8 && ShieldCoach.isSword(held(me))) {
            boolean axe = false;
            var inv = me.getInventory();
            for (int i = 0; i < 9 && !axe; i++) {
                String id = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(inv.getItem(i).getItem()));
                axe = ShieldCoach.isAxe(id);
            }
            if (axe) Coach.say("shield:predict", 15000, Coach.T_READS, "They just ate: their shield usually comes up next. Have the axe ready.", Theme.INFO, false);
        }
    }

    /** Your armour: mend at about 400 (GOCKK, Nevoy), then even it out, and keep a few bottles spare. */
    private static void myArmour(Player me, Player opp, double d) {
        int low = Integer.MAX_VALUE, minPct = 100, maxPct = 0, pieces = 0;
        String lowName = null;
        for (EquipmentSlot s : ARMOUR) {
            ItemStack st = me.getItemBySlot(s);
            if (st.isEmpty() || !st.isDamageableItem() || st.getMaxDamage() <= 0) continue;
            pieces++;
            int left = st.getMaxDamage() - st.getDamageValue();
            int pct = 100 * left / st.getMaxDamage();
            minPct = Math.min(minPct, pct);
            maxPct = Math.max(maxPct, pct);
            // around 400 for netherite; for diamond, about the same share of the piece
            boolean due = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem())).contains("netherite") ? left <= 400 : pct <= 70;
            if (due && left < low) {
                low = left;
                lowName = s == EquipmentSlot.HEAD ? "helmet" : s == EquipmentSlot.CHEST ? "chestplate" : s == EquipmentSlot.LEGS ? "leggings" : "boots";
            }
        }
        boolean bottles = count(me, Items.EXPERIENCE_BOTTLE) > 0;
        if (lowName != null && !mendSaid && bottles) {
            mendSaid = true;
            Coach.say("mend:time", 0, Coach.T_MECH, "Your " + lowName + " is down to " + low + " durability. Time to mend: make space and mend every piece together.",
                    Theme.INFO, false);
        }
        if (mends >= 3 && pieces >= 3 && maxPct - minPct >= 25 && !evenSaid && is(CoachMode.SMP, CoachMode.DIA_SMP, CoachMode.NETH_POT)) {
            evenSaid = true;
            Coach.say("mend:even", 0, Coach.T_MECH, "Stage two: your pieces are uneven (" + minPct + "% to " + maxPct
                    + "%). Take the healthy ones off so the XP goes to the rest, and keep a few bottles spare.", Theme.INFO, false);
        }
    }

    /** They took armour off mid-fight (not broken): they're mending. Push (Nevoy, kit notes). */
    private static void theirArmour(Player opp, double d) {
        for (int i = 0; i < 4; i++) {
            ItemStack st = opp.getItemBySlot(ARMOUR[i]);
            int pct = st.isEmpty() || !st.isDamageableItem() || st.getMaxDamage() <= 0 ? -1 : 100 * (st.getMaxDamage() - st.getDamageValue()) / st.getMaxDamage();
            if (st.isEmpty() && oppArmourPct[i] > 15 && d <= 24) {
                armourOffSeen++;
                Coach.say("mend:aggro", 6000, Coach.T_READS, "They took armour off to mend. Push now"
                        + (mode() == CoachMode.SMP || mode() == CoachMode.NETH_POT ? ": pearl onto them if you can't reach." : "."), Theme.GOOD, false);
            }
            oppArmourPct[i] = st.isEmpty() ? -1 : pct;
        }
        if (held(opp).endsWith("experience_bottle") && d <= 16) {
            Coach.say("mend:theirs", 8000, Coach.T_READS, "They're mending. Push in while they throw XP.", Theme.GOOD, false);
        }
    }

    /** Hunger below 18 stops natural regen (GOCKK: saturation management). */
    private static void saturation(Player me) {
        int food = me.getFoodData().getFoodLevel();
        if (food >= 18 || me.isUsingItem()) { satLowTicks = 0; return; }
        if (++satLowTicks < 3) return;
        String what = mode() == CoachMode.DIA_POT ? "eat your steak" : "eat (a gap or food)";
        Coach.say("gap:sat", 30000, Coach.T_MECH, "Hunger at " + food + "/20: natural regen stops below 18. " + Character.toUpperCase(what.charAt(0)) + what.substring(1)
                + " between exchanges.", Theme.INFO, false);
    }

    /** SMP: you made space while low; heal back to full saturation before you re-engage (Nevoy). */
    private static void disengageHeal(Player me, double d, long now) {
        if (me.getHealth() > 12 || d < 8 || me.isUsingItem() || Coach.myGaps <= 0) return;
        if (now - FightTracker.lastHitAt < 1500) return;
        Coach.say("gap:disengage", 15000, Coach.T_DISENGAGE, String.format("%.1f ❤ with space. Eat now and get back to full saturation before you re-engage.",
                me.getHealth() / 2.0), Theme.INFO, false);
    }

    /** UHC: walls and corners set up head webs (brhh). */
    private static void wall(Player me, Player opp, double d) {
        if (d > 6 || !held(opp).endsWith("cobweb")) return;
        Level level = me.level();
        BlockPos head = me.blockPosition().above();
        int walls = 0;
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos p = head.relative(dir);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) walls++;
        }
        if (walls == 0) return;
        Coach.say("util:wall", 15000, Coach.T_MECH, (walls >= 2 ? "You're in a corner" : "You're against a wall") + " and they have webs out. Step off it: walls set up head webs.",
                Theme.WARN, false);
    }

    /** A low opponent and a ranged weapon: the crossbow finish (ShadowCloak) or the bow (brhh). */
    private static void finish(Player me, Player opp, double d) {
        float hp = opp.getHealth();
        if (hp <= 0 || hp > (mode() == CoachMode.AXE ? 3.5f : 6f) || d < 3.5 || d > 24) return;
        boolean loaded = false, bow = false;
        try {
            loaded = me.getOffhandItem().is(Items.CROSSBOW) && CrossbowItem.isCharged(me.getOffhandItem())
                    || me.getMainHandItem().is(Items.CROSSBOW) && CrossbowItem.isCharged(me.getMainHandItem());
        } catch (Throwable ignored) {
        }
        var inv = me.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.BOW) || s.is(Items.CROSSBOW)) bow = true;
            try {
                if (s.is(Items.CROSSBOW) && CrossbowItem.isCharged(s)) loaded = true;
            } catch (Throwable ignored) {
            }
        }
        if (!loaded && !bow) return;
        finishChances++;
        Coach.say("range:finish", 10000, Coach.T_READS, String.format("They're at %.1f ❤ and %d blocks away: ", hp / 2.0, Math.round(d))
                + (loaded ? "crossbow finish." : "bow them to finish."), Theme.GOOD, false);
    }

    /** Crystal: holes and low ground (kit notes: rays hit your lower body, high ground exposes your feet). */
    private static void crystal(Player me, Player opp, double d) {
        if (d > 10) return;
        Level level = me.level();
        boolean theirCrystals = held(opp).endsWith("end_crystal") || held(opp).endsWith("respawn_anchor");
        boolean meHole = hole(level, me.blockPosition()), themHole = hole(level, opp.blockPosition());
        if (theirCrystals && !meHole && me.onGround()) {
            if (me.getY() - opp.getY() >= 1.5) {
                Coach.say("crystal:high", 12000, Coach.T_READS, "You're above them with their crystals out. High ground exposes your feet: drop to low ground or a hole.",
                        Theme.WARN, false);
            } else {
                Coach.say("crystal:hole", 12000, Coach.T_READS, "Their crystals are out and you're on open ground. Get in a hole or down to low ground.", Theme.WARN, false);
            }
        }
        boolean myCrystals = held(me).endsWith("end_crystal") || held(me).endsWith("obsidian");
        if (myCrystals && !themHole && opp.onGround() && d <= 6) {
            Coach.say("crystal:open", 10000, Coach.T_READS, "They're out of a hole. Crystal at their feet now.", Theme.GOOD, false);
        }
    }

    private static boolean blastProof(BlockState s) {
        return s.is(Blocks.OBSIDIAN) || s.is(Blocks.BEDROCK) || s.is(Blocks.CRYING_OBSIDIAN) || s.is(Blocks.REINFORCED_DEEPSLATE)
                || s.is(Blocks.RESPAWN_ANCHOR) || s.is(Blocks.ENDER_CHEST) || s.is(Blocks.NETHERITE_BLOCK) || s.is(Blocks.ANVIL);
    }

    /** A 1x1 hole: blast-proof blocks on all four sides of your feet. */
    private static boolean hole(Level level, BlockPos feet) {
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            if (!blastProof(level.getBlockState(feet.relative(dir)))) return false;
        }
        return true;
    }

    /** Mace: missed drops, and a shield under you (stun slam first). */
    private static void mace(Player me, Player opp, double d, long now) {
        boolean mace = me.getMainHandItem().is(Items.MACE);
        double fall = me.fallDistance;
        if (!me.onGround()) {
            if (mace) peakFall = Math.max(peakFall, fall);
        } else {
            if (peakFall >= 3 && now - lastMaceHitAt > 800 && d <= 8) {
                missedDrops++;
                Coach.say("slam:miss", 8000, Coach.T_MECH, String.format("Missed the drop from %.0f blocks. You're on the ground with a slow weapon: swap to sword, or get height again.",
                        peakFall), Theme.WARN, false);
            }
            peakFall = 0;
        }
        if (mace && opp.isBlocking() && me.getY() - opp.getY() >= 3 && d <= 5) {
            Coach.say("slam:shield", 8000, Coach.T_MECH, "They're shielding under you. A shield blocks the smash: axe it first, then drop (stun slam).", Theme.WARN, false);
        }
    }

    // ------------------------------------------------------------------ your hits

    /** Your hit on the player you're fighting, from ShieldCoach.onAttack. */
    static void onAttack(Player me, Player target, boolean crit, boolean sprint) {
        long now = System.currentTimeMillis();
        CoachMode m = mode();
        String held = held(me);
        // a gap you cancelled to punish a runner (Xicz)
        if (cancelAt > 0 && now - cancelAt < 2000) {
            cancelAt = 0;
            gapCancelPunished++;
            Coach.say("gap:cancelgood", 15000, Coach.T_MECH, "Cancelled the gap and punished their run. That's the read.", Theme.GOOD, false);
        }
        // double crit (Intel Edits): a crit right after your last crit
        if (crit) {
            if (lastCritAt > 0 && now - lastCritAt < 900 && m.covers(Coach.T_MECH)) {
                doubleCrits++;
                Coach.say("crit:double", 20000, Coach.T_MECH, "Double crit. It beats players waiting to punish your first one.", Theme.GOOD, false);
            }
            lastCritAt = now;
        }
        // a backstab: they're facing away, so a shield can't cover it (Nevoy)
        if (m.has(CoachMode.Flag.SHIELD) && facingAway(target, me)) {
            backstabs++;
            boolean shield = target.getOffhandItem().is(Items.SHIELD);
            if (shield) Coach.say("axe:backstab", 20000, Coach.T_MECH, crit ? "Crit backstab: their shield only covers the front." : "Backstab: hit around their shield. Jump for the crit next time.",
                    Theme.GOOD, false);
        }
        // a mace smash
        if (me.getMainHandItem().is(Items.MACE)) {
            lastMaceHitAt = now;
            double fall = Math.max(me.fallDistance, peakFall);
            if (fall >= 1.5) {
                slams++;
                if (fall >= 6) Coach.say("slam:hit", 20000, Coach.T_MECH, String.format("Smash from %.0f blocks.", fall), Theme.GOOD, false);
            }
        }
        lastMyHitAt = now;
    }

    // ------------------------------------------------------------------ items you use

    /** You used an item (Fabric UseItemCallback). Only notes it; never changes the click. */
    public static void onUseItem(Player me, InteractionHand hand) {
        try {
            if (!FightTracker.active()) return;
            Player opp = FightTracker.target();
            if (opp == null || opp.isRemoved()) return;
            ItemStack s = me.getItemInHand(hand);
            double d = flat(me, opp);
            long now = System.currentTimeMillis();
            boolean recentHit = now - lastMyHitAt < 700;
            if (s.is(Items.SPLASH_POTION) && me.getXRot() >= 50 && mode().has(CoachMode.Flag.SPLASH)) {
                selfPots++;
                float hp = me.getHealth(), max = me.getMaxHealth();
                if (d <= 3.2 && !recentHit) {
                    potsInFace++;
                    Coach.say("pot:face", 10000, Coach.T_MECH, "Potted in their reach. Sprint-hit for space, turn and look down, then splash, so they can't steal it.",
                            Theme.WARN, false);
                } else if (hp > max - 4 && hp > 0) {
                    overPots++;
                    Coach.say("pot:over", 12000, Coach.T_MECH, String.format("Pot at %.1f ❤: it mostly healed nothing. Splash when you're missing 2+ hearts.", hp / 2.0),
                            Theme.WARN, false);
                } else if (mode() == CoachMode.DIA_POT && hp <= 8) {
                    Coach.say("pot:double", 12000, Coach.T_MECH, "Under 4 hearts in diamond: double pot. Four crits can kill you.", Theme.INFO, false);
                }
                return;
            }
            if (s.is(Items.EXPERIENCE_BOTTLE) && mendMode()) {
                mends++;
                if (d <= 4 && !recentHit) {
                    mendsInFace++;
                    Coach.say("mend:face", 10000, Coach.T_MECH, "Mending in their reach. Knock them back or make distance first, then mend at medium range.",
                            Theme.WARN, false);
                }
                if (count(me, Items.EXPERIENCE_BOTTLE) <= 1 && !bufferSaid && is(CoachMode.SMP, CoachMode.DIA_SMP)) {
                    bufferSaid = true;
                    Coach.say("mend:buffer", 0, Coach.T_MECH, "That's your last XP. Keep a small buffer next time for the end of the fight.", Theme.INFO, false);
                }
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("guide coach item read failed", t);
        }
    }

    // ------------------------------------------------------------------ after the fight

    static void breakdown(List<String> p) {
        if (gapsHigh > 0 || gapCancels > 0) p.add("gaps above 6.5 ❤ " + gapsHigh + (gapCancels > 0 ? ", cancelled " + gapCancels + " (" + gapCancelPunished + " punished)" : ""));
        if (selfPots > 0 && (overPots > 0 || potsInFace > 0)) p.add("pots " + selfPots + (overPots > 0 ? ", over-pots " + overPots : "") + (potsInFace > 0 ? ", in their reach " + potsInFace : ""));
        if (mends > 0) p.add("XP thrown " + mends + (mendsInFace > 0 ? " (" + mendsInFace + " in their reach)" : ""));
        if (backstabs > 0) p.add("backstabs " + backstabs);
        if (doubleCrits > 0) p.add("double crits " + doubleCrits);
        if (slams > 0 || missedDrops > 0) p.add("smashes " + slams + (missedDrops > 0 ? ", missed drops " + missedDrops : ""));
    }

    static void workOn(List<String> out) {
        if (gapsHigh >= 2) out.add("gap timing (" + gapsHigh + " gaps above 6.5 hearts): eat at around 5 to 6 hearts so they spend first");
        if (overPots >= 2) out.add("over-potting (" + overPots + " pots with less than 2 hearts to heal)");
        if (potsInFace >= 2) out.add("potting with space (" + potsInFace + " pots in their reach): sprint-hit, turn, then splash");
        if (mendsInFace >= 2) out.add("mending with space (" + mendsInFace + " bottles thrown in their reach)");
        if (missedDrops >= 2) out.add("landing your drops (" + missedDrops + " missed): line up over them, and swap to sword when you miss");
        if (mirrorChances >= 2 && mirrors == 0 && Coach.myGaps > 0) out.add("mirror-gapping when they gap out of reach");
    }

    static void review(List<String> reasons) {
        if (mendsInFace >= 2) reasons.add("you threw XP " + mendsInFace + " times inside their reach. Make distance before you mend.");
        if (potsInFace >= 3) reasons.add("you potted " + potsInFace + " times inside their reach, where they can hit you and steal the pot.");
        if (missedDrops >= 3) reasons.add("you missed " + missedDrops + " mace drops and landed next to them with a slow weapon.");
    }
}
