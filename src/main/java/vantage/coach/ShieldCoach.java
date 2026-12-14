package vantage.coach;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import vantage.combat.FightTracker;
import vantage.data.FightRecord;
import vantage.ui.Theme;

import java.util.List;

/**
 * Live coaching for UHC and the shield modes (Axe, SMP, Dia SMP), built from the UHC and shield guides (Swight,
 * Sub4jiro, Gpplesauce, OhAizen, Fallerfly, itzPika): shield disables and follow-ups, the axe-to-sword swap, the
 * 250 ms shield delay, webs, lava and water (the 4-block rule, stun webs, drains), and heal discipline (golden
 * apples and heads).
 *
 * Fair play: it only reads what you can see yourself (what players hold, whether their shield is up, blocks in the
 * world, your own items, health and cooldowns) and only gives advice. Nothing here presses a key or acts for you.
 */
public final class ShieldCoach {
    private ShieldCoach() {}

    // ------------------------------------------------------------------ this fight's counts (saved with the fight)

    static int disables, disableChances, swordIntoShield, disableFollow, swapMsSum, swapN, delayPunish, shieldLost;
    static int utilPlaced, utilLanded, utilPunished, stunWebs, drains, badWater;
    static int heals, healsHit, healsWasted, healsInFace, preGap, preGapChances;
    private static int doubleWebs, earlyDrops, jumpInDrops, headWebs, lavaLanded, oppDrains, oppLava, oppWaters, missedFollow;
    private static int oppBlockTicks, fightTicks;
    private static double distSum;
    private static int distN;

    // read by Adapt to check whether a tip was followed
    static int swordIntoShield() { return swordIntoShield; }
    static int disableFollow() { return disableFollow; }
    static int healsInFace() { return healsInFace; }
    static int healsHit() { return healsHit; }
    static int utilPunished() { return utilPunished; }
    static int badWater() { return badWater; }

    // ------------------------------------------------------------------ live state

    private static int tick;
    private static boolean oppWasBlocking, oppWasRaising;
    private static int pendingDisableTick = -1;
    private static long disableAt, swapFrom;
    private static boolean followPending, swapPending;
    private static boolean myShieldUp, myShieldWasCooling;
    private static int myShieldStart;
    private static String oppPrevItem;
    private static long lastQuickHitAt, prevMyHitAt, lastMyHitAt;
    private static long lavaLandedAt;
    private static boolean firstAttackSeen;
    // your eating
    private static boolean eating, eatCounted, eatHit, eatHead, eatInFace;
    private static int eatTicks, eatTakenAt;
    private static float eatHp;
    // a block or fluid you just placed, checked a couple of ticks later
    private static int pendKind = 0, pendTick;
    private static BlockPos pendPos, pendPos2;
    private static double pendDist;
    private static boolean pendStunned;
    private static long rangePlacedAt;
    private static int rangeTakenAt;
    private static final int P_WEB = 1, P_BLOCK = 2, P_WATER = 3, P_LAVA = 4, P_DRAIN = 5;
    private static boolean styleSaid, sessionSetupSaid;

    private static CoachMode mode() { return CoachMode.current(); }

    private static boolean shieldMode() { return mode().has(CoachMode.Flag.SHIELD); }

    private static boolean utilMode() { return mode().has(CoachMode.Flag.UTIL); }

    private static boolean gapMode() { return mode().has(CoachMode.Flag.GAP); }

    private static String id(ItemStack s) {
        if (s == null || s.isEmpty()) return "";
        try {
            return String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()));
        } catch (Throwable t) {
            return "";
        }
    }

    static boolean isAxe(String id) { return id.endsWith("_axe") && !id.contains("pickaxe"); }

    static boolean isSword(String id) { return id.contains("sword"); }

    private static boolean isShield(ItemStack s) { return s != null && s.is(Items.SHIELD); }

    private static boolean isGap(ItemStack s) { return s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE); }

    /** UHC golden heads are golden apples renamed "Golden Head" on most servers. */
    private static boolean isHead(ItemStack s) {
        try {
            return isGap(s) && s.getHoverName().getString().toLowerCase(java.util.Locale.ROOT).contains("head");
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean webAt(Player p) {
        var level = p.level();
        BlockPos feet = p.blockPosition();
        return level.getBlockState(feet).is(Blocks.COBWEB) || level.getBlockState(feet.above()).is(Blocks.COBWEB);
    }

    private static double flat(Player a, Player b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()); }

    /** Is a raised shield facing the attacker? Shields only cover the front. */
    private static boolean facing(Player blocker, Player attacker) {
        Vec3 look = blocker.getViewVector(1f);
        double dx = attacker.getX() - blocker.getX(), dz = attacker.getZ() - blocker.getZ();
        return look.x * dx + look.z * dz > 0;
    }

    private static boolean has(Player me, net.minecraft.world.item.Item item) {
        var inv = me.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) return true;
        return false;
    }

    /** Stunned: their shield was just disabled, or you just landed two quick hits. They can't hit back for a moment. */
    private static boolean stunned(long now) {
        return disableAt > 0 && now - disableAt < 1500 || lastQuickHitAt > 0 && now - lastQuickHitAt < 700;
    }

    // ------------------------------------------------------------------ fight start / end

    static void fightStart(Player me) {
        disables = disableChances = swordIntoShield = disableFollow = swapMsSum = swapN = delayPunish = shieldLost = 0;
        utilPlaced = utilLanded = utilPunished = stunWebs = drains = badWater = 0;
        heals = healsHit = healsWasted = healsInFace = preGap = preGapChances = 0;
        doubleWebs = earlyDrops = jumpInDrops = headWebs = lavaLanded = oppDrains = oppLava = oppWaters = missedFollow = 0;
        oppBlockTicks = fightTicks = 0;
        distSum = 0;
        distN = 0;
        oppWasBlocking = oppWasRaising = false;
        pendingDisableTick = -1;
        disableAt = swapFrom = 0;
        followPending = swapPending = false;
        oppPrevItem = null;
        lastQuickHitAt = prevMyHitAt = lastMyHitAt = 0;
        lavaLandedAt = 0;
        firstAttackSeen = false;
        rangePlacedAt = 0;
        styleSaid = false;
        if (me == null) return;
        CoachMode m = mode();
        // pre-gap: absorption going in means you ate before the fight (Swight, Sub4jiro)
        if (m.has(CoachMode.Flag.GAP)) {
            boolean absorbed = me.getAbsorptionAmount() > 0;
            if (absorbed || Coach.myGaps > 0) {
                preGapChances = 1;
                preGap = absorbed ? 1 : 0;
                if (!absorbed && m == CoachMode.UHC && Coach.myGaps >= 2) {
                    Coach.say("gap:pre", 60000, Coach.T_MECH, "No absorption going in. Pre-gap before you engage, so the fight starts with extra hearts.",
                            Theme.INFO, false);
                }
            }
        }
        if (!sessionSetupSaid && (m.has(CoachMode.Flag.UTIL) || m.has(CoachMode.Flag.SHIELD))) {
            sessionSetupSaid = true;
            setupCheck(me, m);
        }
    }

    /** Once a session: hotbar and keybind setup from the guides (Swight, OhAizen, Sub4jiro). Reads only your own settings and items. */
    private static void setupCheck(Player me, CoachMode m) {
        try {
            var inv = me.getInventory();
            boolean gapHot = false, gapAny = false, waterHot = false, waterAny = false;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty()) continue;
                if (isGap(s)) { gapAny = true; if (i < 9) gapHot = true; }
                if (s.is(Items.WATER_BUCKET)) { waterAny = true; if (i < 9) waterHot = true; }
            }
            if (m.has(CoachMode.Flag.GAP) && gapAny && !gapHot) {
                Coach.say("keys:gaps", 0, Coach.T_MECH, "Your golden apples aren't in your hotbar. Keep gaps and heads there (drop a ranged weapon if you must).", Theme.INFO, false);
                return;
            }
            if (m.has(CoachMode.Flag.UTIL) && waterAny && !waterHot) {
                Coach.say("keys:water", 0, Coach.T_MECH, "No water bucket in your hotbar. Keep one there, and spares at the top middle of your inventory.", Theme.INFO, false);
                return;
            }
            var opts = Minecraft.getInstance().options;
            int defaults = 0;
            for (int i = 5; i < 9; i++) if (opts.keyHotbarSlots[i].isDefault()) defaults++;
            if (defaults >= 3 && m == CoachMode.UHC) {
                Coach.say("keys:hotbar", 0, Coach.T_MECH, "Hotbar 6 to 9 are still on the number row. Bind them to keys you reach without leaving WASD, or mouse buttons.",
                        Theme.INFO, false);
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("setup check failed", t);
        }
    }

    static void fill(FightRecord r) {
        r.disables = disables;
        r.disableChances = disableChances;
        r.swordIntoShield = swordIntoShield;
        r.disableFollow = disableFollow;
        r.swapN = swapN;
        r.swapMs = swapN == 0 ? 0 : swapMsSum / swapN;
        r.delayPunish = delayPunish;
        r.shieldLost = shieldLost;
        r.utilPlaced = utilPlaced;
        r.utilLanded = utilLanded;
        r.utilPunished = utilPunished;
        r.stunWebs = stunWebs;
        r.drains = drains;
        r.badWater = badWater;
        r.heals = heals;
        r.healsHit = healsHit;
        r.healsWasted = healsWasted;
        r.healsInFace = healsInFace;
        r.preGap = preGap;
        r.preGapChances = preGapChances;
    }

    // ------------------------------------------------------------------ every tick

    /** Every client tick, in or out of a fight (your own eating and shield are read either way). */
    static void tick(Player me, long now) {
        tick++;
        Player opp = FightTracker.active() ? FightTracker.target() : null;
        boolean oppOk = opp != null && !opp.isRemoved();
        boolean fight = FightTracker.active();
        if (fight) fightTicks++;

        if (gapMode()) eatingTick(me, opp, oppOk, fight, now);
        if (shieldMode()) myShieldTick(me, opp, oppOk, fight, now);
        if (!fight || !oppOk) {
            oppPrevItem = null;
            pendKind = 0;
            return;
        }
        double d = flat(me, opp);
        distSum += d;
        distN++;
        if (shieldMode()) theirShieldTick(me, opp, d, now);
        if (utilMode()) {
            placementTick(me, opp, now);
            utilityTick(me, opp, d, now);
        }
        if (fightTicks == 300) matchup(me, opp);
    }

    /** Your golden apples and heads: when, where and at what health (Gpplesauce, OhAizen, Fallerfly, itzPika). */
    private static void eatingTick(Player me, Player opp, boolean oppOk, boolean fight, long now) {
        boolean using = me.isUsingItem() && isGap(me.getUseItem());
        if (using && !eating) {
            eating = true;
            eatCounted = eatHit = false;
            eatTicks = 0;
            eatHp = me.getHealth();
            eatHead = isHead(me.getUseItem());
            eatTakenAt = FightTracker.taken;
            // in their face: they're close and you didn't knock them back first
            eatInFace = fight && oppOk && flat(me, opp) <= 3.6 && now - lastMyHitAt > 700;
        }
        if (!using) { eating = false; return; }
        eatTicks++;
        if (fight && FightTracker.taken > eatTakenAt && !eatHit) {
            eatHit = true;
            if (eatCounted) healsHit++;
            Coach.say("gap:hit", 8000, Coach.T_MECH, "You got hit while eating. Never gap while being hit: knock them back, water, or land a bow shot first, then eat.",
                    Theme.BAD, true);
        }
        if (eatCounted || eatTicks < 24 || !fight) return;
        eatCounted = true;
        heals++;
        if (eatHit) healsHit++;
        float hearts = eatHp / 2f;
        if (eatInFace) {
            healsInFace++;
            Coach.say("gap:face", 10000, Coach.T_MECH, (eatHead ? "Golden head" : "Gap") + " in their face. Disengage first: back off, block up or water, then eat.",
                    Theme.WARN, false);
        } else if (!eatHead && eatHp > 13 && mode() == CoachMode.NETH_POT) {
            // Xicz: in Neth Pot, gap at around 5 to 6 hearts so they spend pots and totems first
            Coach.say("gap:high", 15000, Coach.T_MECH, String.format("Gap at %.1f ❤. In Neth Pot, eat at around 5 to 6 hearts so they spend pots and totems first.", hearts),
                    Theme.WARN, false);
        } else if (!eatHead && eatHp >= 18) {
            healsWasted++;
            Coach.say("gap:wasted", 15000, Coach.T_MECH, String.format("Gap at %.1f ❤: above 9 hearts it's mostly wasted. Eat gaps around 8 hearts, at a safe distance.", hearts),
                    Theme.WARN, false);
        } else if (eatHead && eatHp >= 15) {
            Coach.say("gap:head", 15000, Coach.T_MECH, String.format("Golden head at %.1f ❤. Heads heal more and faster: save them for pushes or emergencies (about 6 hearts).", hearts),
                    Theme.INFO, false);
        } else if (!eatHead && eatHp <= 8 && Coach.myGaps > 0 && mode() == CoachMode.UHC) {
            Coach.say("gap:lowgap", 15000, Coach.T_MECH, String.format("Gap at %.1f ❤. This low, a golden head (faster, heals more) is the better heal if you have one.", hearts),
                    Theme.INFO, false);
        } else {
            Coach.say("gap:good", 20000, Coach.T_MECH, String.format("Clean heal at %.1f ❤ with space. That's the timing", hearts)
                    + (mode() == CoachMode.NETH_POT ? ": they have to spend first." : "."), Theme.GOOD, false);
        }
    }

    /** Your own shield: the 250 ms delay, sprinting before you raise it, being disabled, and their jump-ins (Swight). */
    private static void myShieldTick(Player me, Player opp, boolean oppOk, boolean fight, long now) {
        // disabled: your shield went on cooldown
        ItemStack sh = isShield(me.getOffhandItem()) ? me.getOffhandItem() : isShield(me.getMainHandItem()) ? me.getMainHandItem() : null;
        boolean cooling = sh != null && me.getCooldowns().isOnCooldown(sh);
        if (cooling && !myShieldWasCooling && fight) {
            shieldLost++;
            Coach.say("shield:lost", 4000, Coach.T_MECH, "Your shield's disabled. Don't trade for those seconds: back off, or punish-crit their swap to the sword.",
                    Theme.BAD, true);
        }
        myShieldWasCooling = cooling;

        boolean up = me.isUsingItem() && isShield(me.getUseItem());
        if (up && !myShieldUp) {
            myShieldStart = tick;
            var keys = Minecraft.getInstance().options;
            if (fight && me.onGround() && keys.keyUp.isDown() && !me.isSprinting() && !me.isCrouching()) {
                Coach.say("shield:sprint", 20000, Coach.T_MECH, "Start sprinting, then raise your shield. Raising it first leaves you slow.", Theme.INFO, false);
            }
        }
        if (!up && myShieldUp && fight && oppOk) {
            int held = tick - myShieldStart;
            double d = flat(me, opp);
            if (held < 5 && d <= 4.5) {
                if (++earlyDrops >= 2) {
                    Coach.say("shield:early", 12000, Coach.T_MECH, "You dropped your shield after " + held * 50 + " ms. It takes 250 ms (plus ping) to block, so it never came up.",
                            Theme.WARN, false);
                }
            } else if (!opp.onGround() && opp.getDeltaMovement().y < 0 && d <= 3.5 && !cooling) {
                jumpInDrops++;
                Coach.say("shield:jumpin", 12000, Coach.T_MECH, "You unshielded as they jumped in. Let them hit the shield, then punish their unblocked moment.",
                        Theme.WARN, false);
            }
        }
        if (up && fight && oppOk && flat(me, opp) <= 4.5 && isAxe(vantage.replay.ReplayItems.mainHandId(opp) == null ? "" : vantage.replay.ReplayItems.mainHandId(opp))
                && tick - myShieldStart > 10) {
            Coach.say("shield:axeout", 10000, Coach.T_MECH, "They have an axe out and you're holding your shield up. Drop it and hit, or auto-hit (hold right, click left) before it's disabled.",
                    Theme.WARN, false);
        }
        myShieldUp = up;
    }

    /** Their shield: disables, the 250 ms delay, shield spam, and following up a disable. */
    private static void theirShieldTick(Player me, Player opp, double d, long now) {
        boolean blocking = opp.isBlocking();
        boolean raising = opp.isUsingItem() && isShield(opp.getUseItem());
        if (blocking) oppBlockTicks++;
        if (raising && !oppWasRaising && d <= 5) disableChances++;
        // a disable: they were blocking when your axe landed, and the shield dropped right after
        if (pendingDisableTick >= 0) {
            if (!raising) {
                pendingDisableTick = -1;
                disables++;
                disableAt = now;
                followPending = true;
                swapPending = true;
                swapFrom = now;
                String follow = utilMode() && has(me, Items.COBWEB) ? "swap to sword and crit, or stun web under them" : "swap to sword and crit now";
                Coach.say("shield:disabled", 3000, Coach.T_MECH, "Shield disabled: " + follow + ". Secondary every disable.", Theme.GOOD, false);
            } else if (tick > pendingDisableTick) pendingDisableTick = -1;
        }
        // the axe-to-sword swap after a disable
        if (swapPending) {
            String held = id(me.getMainHandItem());
            if (isSword(held)) {
                int ms = (int) (now - swapFrom);
                swapPending = false;
                swapMsSum += ms;
                swapN++;
                if (ms > 450) {
                    Coach.say("shield:swap", 15000, Coach.T_MECH, "Axe to sword took " + ms + " ms. Swap as the disable lands (cooldown trick) so you keep your momentum.",
                            Theme.WARN, false);
                }
            } else if (now - swapFrom > 1500) swapPending = false;
        }
        if (followPending && now - disableAt > 2000) {
            followPending = false;
            missedFollow++;
            Coach.say("shield:follow", 12000, Coach.T_MECH, "You disabled their shield and didn't follow up. Every disable: sword crit (momentum break)"
                    + (utilMode() ? ", stun web or lava." : " or a combo."), Theme.WARN, false);
        }
        if (fightTicks == 240 && oppBlockTicks * 100 / Math.max(1, fightTicks) >= 30) {
            Coach.say("shield:spam", 0, Coach.T_READS, "They shield a lot (" + oppBlockTicks * 100 / fightTicks + "% of the fight)."
                    + (utilMode() ? " Stun webs and disables beat shield spammers." : " Disable it, and circle to their open side."), Theme.INFO, false);
        }
        oppWasBlocking = blocking;
        oppWasRaising = raising;
    }

    /** Your hit on a player, from Combat (before the attack lands). */
    public static void onAttack(Player me, Player target, boolean crit, boolean sprint) {
        if (!FightTracker.active() || target != FightTracker.target()) return;
        try {
            GuideCoach.onAttack(me, target, crit, sprint);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("guide coach hit read failed", t);
        }
        long now = System.currentTimeMillis();
        if (now - prevMyHitAt < 1000) lastQuickHitAt = now;
        prevMyHitAt = now;
        lastMyHitAt = now;
        if (!shieldMode()) return;
        String held = id(me.getMainHandItem());
        boolean blocking = target.isBlocking() && facing(target, me);
        boolean raising = target.isUsingItem() && isShield(target.getUseItem()) && !target.isBlocking();
        boolean theyHaveShield = isShield(target.getOffhandItem()) || isShield(target.getMainHandItem());
        if (!firstAttackSeen) {
            firstAttackSeen = true;
            if (isSword(held) && theyHaveShield && FightTracker.elapsed() < 1500) {
                Coach.say("shield:opener", 30000, Coach.T_MECH, "Open with the axe, not the sword: it disables a shield on the first exchange.", Theme.INFO, false);
            }
        }
        if (blocking && isSword(held)) {
            swordIntoShield++;
            Coach.say("shield:sword", 8000, Coach.T_MECH, "Your sword hit their shield. Swap to the axe to disable it, or wait for them to drop it.", Theme.WARN, false);
        } else if (blocking && isAxe(held)) {
            pendingDisableTick = tick + 4;
        } else if (raising) {
            delayPunish++;
            Coach.say("shield:delay", 15000, Coach.T_MECH, "Hit inside their 250 ms shield delay. Punish the moment they raise it.", Theme.GOOD, false);
        }
        // a sword crit (or sprint hit) right after a disable: a momentum break
        if (followPending && isSword(held) && (crit || sprint) && now - disableAt < 1500) {
            followPending = false;
            disableFollow++;
            Coach.say("shield:break", 10000, Coach.T_MECH, crit ? "Momentum break: disable into a sword crit." : "Disable into a sprint hit. A jump-reset crit breaks their momentum harder.",
                    Theme.GOOD, false);
        }
    }

    // ------------------------------------------------------------------ webs, lava, water

    /** You right-clicked a block with something in hand (Fabric UseBlockCallback). Only notes it; never changes the click. */
    public static void onUseBlock(Player me, InteractionHand hand, BlockHitResult hit) {
        try {
            if (!FightTracker.active() || !utilMode() || hit == null) return;
            ItemStack s = me.getItemInHand(hand);
            int kind;
            if (s.is(Items.COBWEB)) kind = P_WEB;
            else if (s.getItem() instanceof BlockItem) kind = P_BLOCK;
            else return;
            BlockPos clicked = hit.getBlockPos();
            note(me, kind, clicked.relative(hit.getDirection()), clicked);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("use block read failed", t);
        }
    }

    /** You used a bucket (Fabric UseItemCallback). Only notes it; never changes the click. */
    public static void onUseItem(Player me, InteractionHand hand) {
        try {
            if (!FightTracker.active() || !utilMode()) return;
            ItemStack s = me.getItemInHand(hand);
            boolean water = s.is(Items.WATER_BUCKET), lava = s.is(Items.LAVA_BUCKET), empty = s.is(Items.BUCKET);
            if (!water && !lava && !empty) return;
            HitResult hr = me.pick(5.0, 1f, empty);
            if (!(hr instanceof BlockHitResult bh) || hr.getType() != HitResult.Type.BLOCK) return;
            BlockPos at = bh.getBlockPos();
            if (empty) note(me, P_DRAIN, at, at);
            else note(me, water ? P_WATER : P_LAVA, at.relative(bh.getDirection()), at);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("use item read failed", t);
        }
    }

    private static void note(Player me, int kind, BlockPos pos, BlockPos alt) {
        Player opp = FightTracker.target();
        if (opp == null || opp.isRemoved()) return;
        pendKind = kind;
        pendPos = pos.immutable();
        pendPos2 = alt.immutable();
        pendTick = tick + 2;
        pendDist = flat(me, opp);
        pendStunned = stunned(System.currentTimeMillis());
    }

    /** What you placed, once it's in the world. */
    private static void placementTick(Player me, Player opp, long now) {
        // placed inside their reach and got hit for it (Gpplesauce's 4-block rule)
        if (rangePlacedAt > 0) {
            if (FightTracker.taken > rangeTakenAt) {
                rangePlacedAt = 0;
                utilPunished++;
                Coach.say("util:range", 12000, Coach.T_MECH, "You got hit placing utility inside their reach. Place webs and lava from 4 blocks, outside their 3-block hit range.",
                        Theme.WARN, false);
            } else if (now - rangePlacedAt > 1200) rangePlacedAt = 0;
        }
        if (pendKind == 0 || tick < pendTick) return;
        int kind = pendKind;
        pendKind = 0;
        var level = me.level();
        BlockPos pos;
        switch (kind) {
            case P_WEB -> { if (!level.getBlockState(pendPos).is(Blocks.COBWEB)) return; pos = pendPos; }
            case P_BLOCK -> { if (level.getBlockState(pendPos).isAir()) return; pos = pendPos; }
            case P_WATER, P_LAVA -> {
                var tag = kind == P_WATER ? FluidTags.WATER : FluidTags.LAVA;
                if (level.getFluidState(pendPos).is(tag)) pos = pendPos;
                else if (level.getFluidState(pendPos2).is(tag)) pos = pendPos2;
                else return;
            }
            case P_DRAIN -> {
                // the water you aimed at is gone: you scooped it. Near them, that's a drain.
                if (level.getFluidState(pendPos).is(FluidTags.WATER)) return;
                double dd = Math.hypot(pendPos.getX() + 0.5 - opp.getX(), pendPos.getZ() + 0.5 - opp.getZ());
                if (dd <= 3.5) {
                    drains++;
                    Coach.say("util:drain", 8000, Coach.T_MECH, "Drained their water. Now web or lava them before they get another bucket out.", Theme.GOOD, false);
                }
                return;
            }
            default -> { return; }
        }
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
        double horiz = Math.hypot(cx - opp.getX(), cz - opp.getZ());
        double dy = pos.getY() - Math.floor(opp.getY());
        boolean onThem = horiz <= 1.3 && dy >= -1 && dy <= 2;

        if (kind == P_WATER) {
            boolean webbed = webAt(me);
            if (webbed) {
                double tx = opp.getX() - me.getX(), tz = opp.getZ() - me.getZ(), px = cx - me.getX(), pz = cz - me.getZ();
                if (tx * px + tz * pz > 0) {
                    Coach.say("util:waterfront", 12000, Coach.T_MECH, "You placed your water toward them. Water out behind you (away from them) so they can't drain it.",
                            Theme.WARN, false);
                }
            }
            boolean needed = me.isOnFire() || me.isInLava() || me.fallDistance > 4;
            if (pendDist <= 3.5 && now - lastMyHitAt > 1000 && !needed && !webbed) {
                badWater++;
                Coach.say("util:water", 12000, Coach.T_MECH, "You watered yourself with them right on you. Knock them back first, then water.", Theme.WARN, false);
            } else if (webbed && pendDist <= 3.5 && now - lastMyHitAt > 1000) {
                badWater++;
                Coach.say("util:water", 12000, Coach.T_MECH, "Webbed with them on you: shield and knock them back before you water out.", Theme.WARN, false);
            }
            return;
        }
        if (kind == P_BLOCK) {
            // a block in front of a lava'd opponent saves a web (Swight's lava block trap)
            if (lavaLandedAt > 0 && now - lavaLandedAt < 2500 && horiz <= 2.2) {
                utilPlaced++;
                utilLanded++;
                lavaLandedAt = 0;
                Coach.say("util:lavablock", 15000, Coach.T_MECH, "Lava block trap: they're stuck in your lava and you kept your web.", Theme.GOOD, false);
            }
            return;
        }
        utilPlaced++;
        if (pendDist <= 3.0 && !pendStunned) {
            rangePlacedAt = now;
            rangeTakenAt = FightTracker.taken;
        }
        if (kind == P_LAVA) {
            if (onThem || horiz <= 1.8) {
                utilLanded++;
                lavaLanded++;
                lavaLandedAt = now;
                if (followPending && now - disableAt < 2500) { followPending = false; disableFollow++; }
                Coach.say("util:lava", 10000, Coach.T_MECH, "Lava on them: web or block in front of them now so they can't walk out (lava-web).", Theme.GOOD, false);
            }
            return;
        }
        // a web
        if (!onThem) return;
        utilLanded++;
        if (lavaLandedAt > 0 && now - lavaLandedAt < 2500) {
            lavaLandedAt = 0;
            Coach.say("util:lavaweb", 15000, Coach.T_MECH, "Lava-web. Crit them while they burn, and web over their water when they place it.", Theme.GOOD, false);
        }
        if (followPending && now - disableAt < 2000) { followPending = false; disableFollow++; }
        // brhh's double web: a second web on top of one that's already on them
        if (level.getBlockState(pos.below()).is(Blocks.COBWEB) || level.getBlockState(pos.above()).is(Blocks.COBWEB)) {
            doubleWebs++;
            Coach.say("util:doubleweb", 15000, Coach.T_MECH, "Double web. They can't place water on the ground to get out, and it slows their water.", Theme.GOOD, false);
        } else if (pendStunned) {
            stunWebs++;
            Coach.say("util:stun", 8000, Coach.T_MECH, "Stun web. Crit them now while they're stuck.", Theme.GOOD, false);
        } else if (dy >= 1) {
            headWebs++;
            Coach.say("util:headweb", 15000, Coach.T_MECH, "Head web. Box them in with blocks so they can't turn around and water out.", Theme.GOOD, false);
        }
    }

    /** You or they webbed, lava, and what they do with their buckets. */
    private static void utilityTick(Player me, Player opp, double d, long now) {
        if (webAt(me) && d <= 6) {
            Coach.say("util:webbed", 8000, Coach.T_MECH, "You're webbed. Shield, knock them back, then water behind you so they can't drain it.", Theme.BAD, true);
        }
        if (me.isInLava() && d <= 3.5) {
            Coach.say("util:lavacrit", 30000, Coach.T_MECH, "You're in lava with them close: tap jump and hit right away to chain lava crits.", Theme.INFO, false);
        }
        if (webAt(opp)) {
            Coach.say("util:oppwebbed", 8000, Coach.T_MECH, "They're webbed. Crit them, and web over their water the moment they place it (web drain).", Theme.GOOD, false);
        }
        String held = vantage.replay.ReplayItems.mainHandId(opp);
        if (held == null) held = "";
        if (oppPrevItem != null && !oppPrevItem.equals(held)) {
            boolean wasWater = oppPrevItem.endsWith("water_bucket"), wasLava = oppPrevItem.endsWith("lava_bucket"), wasEmpty = oppPrevItem.equals("minecraft:bucket");
            boolean nowEmpty = held.equals("minecraft:bucket");
            if (wasWater && nowEmpty && d <= 8) {
                oppWaters++;
                boolean web = has(me, Items.COBWEB), lavaB = has(me, Items.LAVA_BUCKET), bucket = has(me, Items.BUCKET);
                String how = web ? "web over it now (web drain)" : lavaB ? "lava where they'll drop (re-lava)" : bucket ? "scoop it with your empty bucket" : "push them off it";
                Coach.say("util:theywater", 6000, Coach.T_MECH, "They placed water: " + how + ".", Theme.INFO, false);
            } else if (wasLava && nowEmpty) {
                oppLava++;
                Coach.say("util:theylava", 8000, Coach.T_MECH, "They placed lava. Step out sideways, and water only once you've knocked them back.", Theme.WARN, false);
            } else if (wasEmpty && (held.endsWith("water_bucket") || held.endsWith("lava_bucket"))) {
                oppDrains++;
            }
        }
        oppPrevItem = held;
        int hits = FightTracker.hits;
        if (utilPlaced >= 4 && hits >= 4 && utilPlaced * 2 > hits) {
            Coach.say("util:overuse", 0, Coach.T_MECH, "Lots of utility, little melee (" + utilPlaced + " placed, " + hits + " hits). Webs and lava set up damage: follow them with hits.",
                    Theme.WARN, false);
        }
    }

    /** Playstyle rock-paper-scissors (itzPika): passive beats aggressive, drain beats passive, aggressive beats drain. */
    private static void matchup(Player me, Player opp) {
        if (styleSaid || mode() != CoachMode.UHC) return;
        styleSaid = true;
        double avg = distN == 0 ? 0 : distSum / distN;
        int blockPct = oppBlockTicks * 100 / Math.max(1, fightTicks);
        String style, counter;
        if (oppDrains + oppLava >= 2) { style = "drain"; counter = "Go aggressive: stay on them so they never get time to drain."; }
        else if (avg < 3.0 && FightTracker.swings > 0) { style = "aggressive"; counter = "Play passive: shield, keep your spacing and punish their rush."; }
        else if (avg > 4.2 || blockPct >= 30) { style = "passive"; counter = "Drain them: take their water, lava their feet and web them."; }
        else return;
        Coach.say("style:matchup", 0, Coach.T_READS, "They play " + style + ". " + counter, Theme.accent(), false);
    }

    // ------------------------------------------------------------------ after the fight

    static void breakdown(List<String> p) {
        if (disables + swordIntoShield + disableChances > 0)
            p.add("disables " + disables + (disables > 0 ? " (" + disableFollow + " followed up)" : "") + ", sword into shield " + swordIntoShield
                    + (swapN > 0 ? ", swap " + swapMsSum / swapN + " ms" : ""));
        if (shieldLost > 0) p.add("your shield disabled " + shieldLost + "x");
        if (utilPlaced > 0) p.add("utility " + utilLanded + "/" + utilPlaced + " landed" + (stunWebs > 0 ? ", stun webs " + stunWebs : "")
                + (utilPunished > 0 ? ", hit placing " + utilPunished : ""));
        if (drains > 0) p.add("drains " + drains);
        if (doubleWebs > 0) p.add("double webs " + doubleWebs);
        if (heals > 0) p.add("heals " + heals + (healsHit > 0 ? ", hit while eating " + healsHit : "") + (healsInFace > 0 ? ", in their face " + healsInFace : ""));
    }

    static void workOn(List<String> out, FightRecord r) {
        if (swordIntoShield >= 3) out.add("disabling (" + swordIntoShield + " sword hits into their shield): swap to the axe when it's up");
        if (disables >= 2 && disableFollow * 2 < disables) out.add("following up disables (" + disableFollow + "/" + disables + "): sword crit, stun web or lava every time");
        if (swapN >= 2 && swapMsSum / swapN > 450) out.add("axe-to-sword swap (" + swapMsSum / swapN + " ms on average): swap as the disable lands");
        if (shieldLost >= 2) out.add("shield timing (disabled " + shieldLost + " times): drop it when they pull the axe");
        if (earlyDrops >= 3) out.add("holding your shield (" + earlyDrops + " dropped inside its 250 ms delay)");
        if (utilPunished >= 2) out.add("the 4-block rule (" + utilPunished + " times hit placing utility in their reach)");
        if (utilPlaced >= 4 && utilLanded * 3 < utilPlaced) out.add("landing utility (" + utilLanded + "/" + utilPlaced + " on them): web their feet or head, not the air");
        if (badWater >= 2) out.add("water timing (" + badWater + " times watered with them on you): knock them back first");
        if (healsHit >= 1) out.add("healing with space (hit " + healsHit + " times while eating): disengage first");
        else if (healsInFace >= 2) out.add("disengaging before you heal (" + healsInFace + " heals in their face)");
        if (healsWasted >= 2) out.add("heal timing (" + healsWasted + " gaps above 9 hearts)");
        if (preGapChances > 0 && preGap == 0 && mode() == CoachMode.UHC) out.add("pre-gapping before the fight");
    }

    static void review(List<String> reasons) {
        if (healsHit >= 2) reasons.add("you got hit " + healsHit + " times while eating. Make distance first: knock them back, water, or a bow shot, then heal.");
        if (shieldLost >= 2 && FightTracker.taken >= 4) reasons.add("your shield was disabled " + shieldLost + " times. Drop it when they pull the axe, and back off while it's down.");
        if (swordIntoShield >= 4) reasons.add(swordIntoShield + " of your sword hits went into their shield. Disable it with the axe first.");
        if (utilPunished >= 2) reasons.add("you got hit " + utilPunished + " times placing utility inside their reach. Place from 4 blocks.");
    }
}
