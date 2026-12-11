package vantage.coach;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The bulk of each gamemode's techniques, advice and strategy, added to what CoachMode lists itself.
 * Entries are "Group|text"; the Coach page shows them under their group, and the live coach picks from the
 * advice when a fight goes quiet, choosing the group that fits the moment.
 */
final class ModeTips {
    private ModeTips() {}

    /** Melee basics that apply in every mode with sword or axe fights. */
    private static final String[] MELEE_TECH = {
            "@SPRINT Melee basics|W-tap: let go of W for a moment after each hit so the next one is a sprint hit.",
            "@SPRINT Melee basics|S-tap: tap S after your hit to make space when they rush you.",
            "@RESETS Melee basics|Jump reset: jump the moment their hit lands to take less knockback.",
            "Melee basics|Crit: jump and hit on the way down for 50% more damage.",
            "Melee basics|3-block hit: hit at the very edge of reach as they step in.",
            "@KNOCKBACK Melee basics|Deflect: sprint-hit right after they hit you; you recover first.",
            "Melee basics|Strafe: move sideways while you fight so their aim has to work.",
            "Melee basics|Hit select: swing on time, not as fast as you can click."};
    private static final String[] MELEE_ADVICE = {
            "@SPRINT Melee|Hit first, then w-tap: the first hit of an exchange decides most trades.",
            "Melee|They hit last: hit right after their next hit, not into it.",
            "Melee|Equal momentum coming in: swing a hair after they do.",
            "@RESETS Melee|Getting comboed: jump reset, hold S, strafe out of their line.",
            "@KNOCKBACK Melee|They crit you a lot: deflect, or s-tap as they jump so the crit lands short.",
            "Melee|Swinging out of range: wait for them to step in.",
            "Melee|Too close: back out to about 3 blocks.",
            "Melee|They whiff: punish it with a sprint hit.",
            "Melee|Let the cooldown fill: one full hit beats two early ones.",
            "@KNOCKBACK Melee|Keep moving in when hit: standing still takes more knockback."};


    // ------------------------------------------------------------------ shields (Axe, UHC, SMP, Dia SMP)
    // From the UHC and shield guides: Swight (UHC and Shield PvP), Sub4jiro, Gpplesauce, OhAizen, Fallerfly with Swight, itzPika.

    private static final String[] SHIELD_TECH = {
            "Shield basics|250 ms delay: a shield takes 250 ms (plus your ping) to come up after you right-click. Dropping it sooner means it never blocked.",
            "Shield basics|Sprint first: start sprinting, then raise your shield, so you keep your speed behind it.",
            "Shield basics|Front only: a shield covers the front. Circle to their side or back to hit around it.",
            "Shield basics|Block around your swing: shield before and after each swing so they can't punish a predictable rhythm.",
            "Shield basics|Insta-shield: press left and right click together so the shield comes up as your hit lands.",
            "Disables|Axe disable: hit a raised shield with the axe to put it on cooldown for about 5 seconds.",
            "Disables|Cooldown trick: swap to the axe as you swing your sword, so the disable comes out without losing momentum.",
            "Disables|Double-click stun: a double-click disable launches them upward and cancels their momentum.",
            "Disables|Axe to sword: after the disable, swap straight to the sword for crit chains. The axe is for opening, disables and re-engages.",
            "Disables|Open with the axe: it beats a shield on the first exchange; a sword opener just hits wood.",
            "Momentum breaks|Standard break: sprint-jump into the disable, then jump-reset into a sword crit.",
            "Momentum breaks|Punish-crit break: a grounded sprint disable, straight into a sword crit.",
            "Momentum breaks|Three-block disable: sneak at max reach against a low-momentum player and disable from 3 blocks.",
            "Shield fights|Auto-hit: when your shield is about to be disabled, hold right click and spam left click.",
            "Shield fights|Auto-crit and punish-crit: answer a disable attempt with a crit instead of eating it.",
            "Shield fights|Let them hit first: in sword-and-shield trades, let their hit land on your shield, then punish their unblocked moment.",
            "Shield fights|Don't unshield early: when they jump in your face, keep it up until their hit lands.",
            "Shield fights|Negative-KB backstab: on fire, let a bad player hit your shield to launch you behind them, then hit their back."};

    private static final String[] SHIELD_ADVICE = {
            "Disables|They're shielding: axe it. Your sword into a raised shield does nothing.",
            "Disables|You disabled them: swap to sword and crit right away. Secondary every disable.",
            "Disables|Slow swap after a disable: hotkey the sword the moment the axe lands.",
            "Disables|They shield a lot: disables and stun webs beat shield spammers.",
            "Disables|They're raising the shield: hit now, inside its 250 ms delay.",
            "Shield fights|They pulled the axe: drop your shield and hit, or auto-hit before it's disabled.",
            "Shield fights|Your shield got disabled: back off for those seconds, don't trade.",
            "Shield fights|They jump in your face: keep the shield up until they hit it, then punish.",
            "Shield fights|You dropped your shield too soon: it needs 250 ms to block.",
            "Shield fights|Raised it standing still: sprint first, then shield.",
            "Shield fights|Even sword-and-shield trade: let them hit the shield first and punish their swing."};

    private static final String[] SHIELD_STRAT = {
            "Open with the axe, re-engage with the axe, and crit chain with the sword.",
            "Every disable gets a follow-up: sword crit, stun web or lava.",
            "Respect the 250 ms shield delay: raise it early, and hit theirs while it's still coming up.",
            "Keep a shield up between exchanges, not during your own swing."};

    // ------------------------------------------------------------------ webs, lava and water (UHC, SMP, Dia SMP)

    private static final String[] UTIL_TECH = {
            "Webs and lava|4-block rule: place webs and lava from 4 blocks away. Inside their 3-block hit range you get crit out.",
            "Webs and lava|Stun web: land two quick hits (or a disable), then web right under them. Works against shield spammers, at any ping.",
            "Webs and lava|S-web: hold S and web them as they jump at you.",
            "Webs and lava|Head web: knock them into a wall, web their head, and box them in so they can't turn and water out.",
            "Webs and lava|Crit web: web them, then jump-crit them while they're stuck.",
            "Webs and lava|Lava-web: lava them, then web in front of them so they can't walk out.",
            "Webs and lava|Lava block trap: a solid block in front of a lava'd player saves a web and still blocks them.",
            "Webs and lava|Re-lava: when they water out of your web, lava where they drop and web them again.",
            "Webs and lava|Lava crits: standing in lava, tap jump and hit straight away to chain crits in tight spaces.",
            "Webs and lava|Web stun dunk: jump to tank their hit while you place the web.",
            "Webs and lava|Hit web and lava stun web: web them right as your hit lands, or with lava for the stun.",
            "Webs and lava|Airplane web: string under a cobweb to confuse them about where it is.",
            "Webs and lava|Crossbow-peek web: peek with a crossbow shot, then web them while they recover.",
            "Draining|Web drain: put a fresh web right on top of their water the moment they place it. They're still stuck and the water's gone.",
            "Draining|Predict the second water: web the spot where their next bucket will go.",
            "Draining|Steal water: scoop their water source with your empty bucket.",
            "Draining|Lava their water: pour lava, water or another fluid block onto their water source.",
            "Draining|Lava swap: lava their feet, scoop their water with your empty bucket, then web them.",
            "Water|Don't water yourself mid-fight unless you've knocked them back first.",
            "Water|Webbed: shield, knock them back, then water 180 degrees behind you so they can't drain it.",
            "Water|Water block-up: water and blocks to make space when you need to heal.",
            "Water|Four-webs: block off and web whichever side they choose to buy healing time."};

    private static final String[] UTIL_ADVICE = {
            "Webs and lava|You placed utility inside their reach: step out to 4 blocks first.",
            "Webs and lava|You landed a web: crit them now.",
            "Webs and lava|You lava'd them: web or block in front of them.",
            "Webs and lava|They're webbed: crit, then web over their water.",
            "Webs and lava|Too much utility, too few hits: utilities set up damage, they don't replace it.",
            "Draining|They placed water: web drain, re-lava, or scoop it.",
            "Draining|They drain you a lot: water behind you, away from them.",
            "Water|You're webbed: shield, knock them back, water behind you.",
            "Water|You watered with them on you: hit them away first.",
            "Water|They lava'd you: step out sideways, don't walk forward into them."};

    // ------------------------------------------------------------------ heals (golden apples and heads)

    private static final String[] HEAL_TECH = {
            "Heals|Pre-gap: eat a golden apple before the fight so you start with absorption.",
            "Heals|Disengage first: knock them back, water, block up or land a bow shot, then eat.",
            "Heals|Never gap while being hit: an interrupted gap wastes the heal and the hits.",
            "Heals|Golden heads heal more and faster: save them for pushes and emergencies (about 6 hearts).",
            "Heals|Golden apples at a safe distance, around 8 hearts. Above 9 hearts they're mostly wasted.",
            "Heals|Pressure a low player so they panic-gap in your face, then punish the eat.",
            "Heals|Gap bait: after disengaging, start eating, turn back and hotkey your sword while still holding right click. Fair play: it's a timing read, nothing automated."};

    private static final String[] HEAL_ADVICE = {
            "Heals|Low with gaps: make space first, then eat. Never in their face.",
            "Heals|You got hit eating: knock them back or water before the next gap.",
            "Heals|Gap above 9 hearts: wasted. Wait until about 8.",
            "Heals|Head at high health: save heads for pushes or emergencies.",
            "Heals|They're eating in your face: punish it, they're slowed.",
            "Heals|No absorption at the start: pre-gap next fight."};

    static String[] techniques(String mode) {
        String[] t = join(melee(mode) ? MELEE_TECH : new String[0], tech(mode));
        if (shield(mode)) t = join(t, SHIELD_TECH);
        if (util(mode)) t = join(t, UTIL_TECH);
        if (util(mode)) t = join(t, HEAL_TECH);
        return join(t, GuideTips.techniques(mode));
    }

    static String[] advice(String mode) {
        String[] a = join(melee(mode) ? MELEE_ADVICE : new String[0], adv(mode));
        if (shield(mode)) a = join(a, SHIELD_ADVICE);
        if (util(mode)) a = join(a, UTIL_ADVICE);
        if (util(mode)) a = join(a, HEAL_ADVICE);
        return join(a, GuideTips.advice(mode));
    }

    static String[] strategy(String mode) { return join(shield(mode) ? join(strat(mode), SHIELD_STRAT) : strat(mode), GuideTips.strategy(mode)); }

    /** Modes with shield fights: Axe, UHC, SMP and Dia SMP. */
    static boolean shield(String mode) { return mode.equals("AXE") || mode.equals("UHC") || mode.equals("SMP") || mode.equals("DIA_SMP"); }

    /** Modes with webs, lava, water and golden apples: UHC, SMP and Dia SMP. */
    static boolean util(String mode) { return mode.equals("UHC") || mode.equals("SMP") || mode.equals("DIA_SMP"); }

    /** Shared melee basics: every kit with melee trades except Sword (which has its own). Mace kits fight from the air. */
    static boolean melee(String mode) { return !mode.equals("CRYSTAL") && !mode.equals("SWORD") && !mode.equals("MACE") && !mode.equals("SPEAR_MACE"); }

    static String[] join(String[] a, String[] b) {
        List<String> l = new ArrayList<>(Arrays.asList(a));
        l.addAll(Arrays.asList(b));
        return l.toArray(new String[0]);
    }

    private static String[] tech(String mode) {
        return switch (mode) {
            case "SWORD" -> new String[]{
                    "Advanced|Bait: step in and s-tap out to make them swing at air, then punish.",
                    "Advanced|Rhythm break: after three even hits, delay the fourth by a beat.",
                    "Advanced|Corner angle: strafe to a diagonal; their box looks up to 41% wider.",
                    "Advanced|Edge play: fight with your back to open ground, never to the drop."};
            case "AXE" -> new String[]{
                    "Shield|Shield bait: hold your shield up, drop it the moment their swing misses, and hit.",
                    "Shield|Shield tap: raise it just as their charged hit lands, then lower it right away.",
                    "Shield|Side angle: circle to their unshielded side; a shield only covers the front.",
                    "Axe|Disable then switch: disable with the axe, then swap to sword for faster hits.",
                    "Axe|Axe crit: a crit with the axe on a lowered shield hits very hard.",
                    "Axe|Charge timing: only swing the axe at full charge; a weak axe hit is wasted.",
                    "Movement|Back-pedal block: walk back with the shield up to reset a fight you're losing.",
                    "Movement|Jump-in disable: jump in and axe their shield as you land."};
            case "NETH_POT", "DIA_POT" -> new String[]{
                    "Healing|Pot on the run: sprint away, look straight down, splash at your feet.",
                    "Healing|Pot with a wall: break line of sight behind a block before you splash.",
                    "Healing|Double pot: splash two in a row only when you're very low and safe.",
                    "Healing|Pot in a combo break: when they knock you out of range, splash right away.",
                    "Pearls|Escape pearl: throw behind you to break their combo and get pot time.",
                    "Pearls|Chase pearl: pearl onto them when they run to pot.",
                    "Pearls|Fake pearl: look like you'll pearl to make them stop, then pot.",
                    "Pressure|Pot denial: stay on them when they turn to run so they can't splash.",
                    "Pressure|Rod or snowball: interrupt their run so they can't heal.",
                    "Gear|Armour check: swap or repair a breaking piece before the next fight."};
            case "CRYSTAL" -> new String[]{
                    "Crystals|Place and hit: place the crystal and break it the same moment.",
                    "Crystals|Obsidian first: place obsidian where they'll walk, then crystal it.",
                    "Crystals|Surround: block your feet with obsidian so crystals can't reach you.",
                    "Crystals|Head crystal: place on the block above their head when they're surrounded.",
                    "Crystals|Anchor: use respawn anchors when crystals are blocked.",
                    "Totems|Totem swap: keep a totem in your off hand and a spare in your hotbar.",
                    "Totems|Re-totem: after a pop, put the next totem in before anything else.",
                    "Movement|Pearl out: pearl away when they surround you with crystals.",
                    "Movement|Low ground: stay in holes and craters; high ground exposes your feet to their crystals.",
                    "Defence|Blast protection: wear it on legs or feet when the fight is all crystals."};
            case "SMP", "DIA_SMP" -> new String[]{
                    "Engaging|Third-party check: look around before engaging; who else can see you?",
                    "Engaging|Gear check: look at their armour and weapon before you commit.",
                    "Escape|Pearl out: always keep one pearl to leave a bad fight.",
                    "Escape|Block up: pillar or place blocks to break a chase.",
                    "Escape|Water and boats: water slows a chase down; a boat can save you.",
                    "Healing|Gap timing: eat between exchanges, behind a block or shield.",
                    "Healing|Totem: keep it in your off hand when the fight could go bad.",
                    "Terrain|Fight near cover: trees, walls and holes break line of sight.",
                    "Terrain|High ground: get above them before trading.",
                    "Utility|Wind charge: launch out of a combo, or up for a mace drop."};
            case "MACE" -> new String[]{
                    "Mace|Wind charge launch: wind charge at your feet, then drop with the mace.",
                    "Mace|Height first: the higher player decides when the hit lands.",
                    "Mace|Breach and density: density adds damage per block fallen; breach goes through armour.",
                    "Mace|Ground hit: on the ground the mace is a slow weapon; switch to sword.",
                    "Defence|Dodge the drop: sprint sideways the moment they start to fall.",
                    "Defence|Wind charge them: knock them out of their fall before it lands.",
                    "Defence|Shield up: raise it under a falling mace if you can't move.",
                    "Movement|Elytra and pearls: use them to get height fast.",
                    "Totems|Re-totem right after a pop; mace hits come in pairs."};
            case "SPEAR_MACE" -> new String[]{
                    "Spear|Spear poke: hit at the end of its reach and step back.",
                    "Spear|Charge hit: sprint with the spear for its lunge damage.",
                    "Spear|Close the gap: get inside spear range fast; up close it's slow.",
                    "Mace|Wind charge launch: launch up, then drop with the mace.",
                    "Mace|Switch weapons: spear at range, mace from above, sword up close.",
                    "Defence|Stay out of the spear's line: strafe, don't walk straight in.",
                    "Defence|Dodge the drop: sprint sideways when they start to fall.",
                    "Totems|Re-totem right after a pop."};
            case "UHC" -> new String[]{
                    "Setup|PvP client settings: low fire, a low-shield or shield-correction pack, and less hurt-cam shake.",
                    "Setup|Hotbar keys: bind slots 5 to 9 to keys or mouse buttons you reach without leaving WASD; practise cycling them.",
                    "Setup|Don't bind web and lava to the same finger: you'll need them one after the other.",
                    "Setup|Spare water and lava at the top middle of your inventory for fast cursor swaps.",
                    "Setup|Hotbar: gaps and heads both in your hotbar; drop one ranged weapon to make room. Swap heads and gaps to free a slot for the bow.",
                    "Setup|Reach mods: a crosshair indicator or combat hitboxes help you see exact reach.",
                    "Openers|Pre-fight: pre-gap and reload your crossbow before the fight starts.",
                    "Openers|Axe opener: open with the axe, not the sword, against a shield.",
                    "Openers|Rod or bow: open with a rod or an arrow, then close in.",
                    "Melee|Trade knockback like sumo: never turn your back or hold S without stopping their momentum first.",
                    "Melee|Timed KB trades: a well-timed hit back cuts their knockback on you by about 60%.",
                    "Melee|Crit bait: step into reach, back out, shield, then crit them as they follow.",
                    "Melee|Hit select in punish-crit trades: wait for their swing, then crit.",
                    "Movement|Pearl late: save pearls for escapes, not for opening.",
                    "Gear|Enchants: check their sword and armour glint before engaging."};
            case "BEDWARS" -> new String[]{
                    "Void|Block clutch: place a block under you when knocked toward the void.",
                    "Void|Bridge fight: knock them sideways off the bridge, not forward.",
                    "Void|Backwards bridge: keep blocks under you when you back off.",
                    "Fights|KB hit: a sprint hit near the edge can end the fight.",
                    "Fights|Fireball: knock them off a bridge or out of their base.",
                    "Fights|Bow on bridges: shoot players crossing to you.",
                    "Defence|Bed defence: obsidian, end stone and wood over wool.",
                    "Defence|Build up: block up when you're losing a void fight.",
                    "Utility|Pearl back: pearl home when you're knocked off.",
                    "Utility|Golden apple: eat before you rush, not mid-bridge."};
            default -> new String[0];
        };
    }

    private static String[] adv(String mode) {
        return switch (mode) {
            case "SWORD" -> new String[]{
                    "Quick reminders|Breathe between exchanges: plan the next opener before you go in.",
                    "Quick reminders|If you lost the last exchange, open differently this time.",
                    "Quick reminders|Watch their feet: a jump means a crit is coming.",
                    "Quick reminders|Watch their crosshair: if they track you well, strafe harder.",
                    "Quick reminders|Use the arena: fight in the middle, not the corners.",
                    "Quick reminders|A long combo is built from short ones: two hits, w-tap, two more."};
            case "AXE" -> new String[]{
                    "Opening|Come in with the shield up; let them swing first.",
                    "Opening|Look for their shield: up means axe, down means sword.",
                    "Mid fight|Their shield is down for 5 s after a disable: commit now.",
                    "Mid fight|Don't swing the sword into a raised shield; it does nothing.",
                    "Mid fight|They strafe around your shield: turn with them, keep it facing them.",
                    "Mid fight|Mix shield timing: don't raise it on the same beat every time.",
                    "When you're low|Shield up and back off; let your shield take the hits.",
                    "When you're low|Your shield is disabled: run for 5 s, don't trade.",
                    "Reading them|They always shield on your approach: jump in and axe as you land.",
                    "Reading them|They never shield: just trade sword hits and combo them.",
                    "Finishing|They're low and shielding: disable, then crit."};
            case "NETH_POT", "DIA_POT" -> new String[]{
                    "Opening|Start healthy: pot or eat to full before you engage.",
                    "Opening|Count their pots from the first splash you see.",
                    "Mid fight|Trade even: don't pot after every hit, pot when it matters.",
                    "Mid fight|They turned away: chase now, they're about to pot.",
                    "Mid fight|You knocked them far: rush in before they splash.",
                    "Mid fight|They pearled: they'll pot next. Follow or heal too.",
                    "When you're low|Make space first, then splash: never pot in their face.",
                    "When you're low|Break line of sight behind a block before healing.",
                    "When you're low|Pearl out if they're on you and you're under 3 hearts.",
                    "Resources|You have more pots: drag the fight out.",
                    "Resources|They have more pots: force short, hard trades.",
                    "Resources|Every pot they waste on a small hit is a win for you.",
                    "Reading them|They pot early every time: pressure to waste more.",
                    "Reading them|They always pearl away to pot: pearl after them.",
                    "Finishing|They're out of pots: stay on them, no breaks.",
                    "Positioning|Fight in the open when you're ahead, near walls when behind."};
            case "CRYSTAL" -> new String[]{
                    "Opening|Surround yourself with obsidian before they get close.",
                    "Opening|Check their totem count by watching their off hand.",
                    "Mid fight|They popped: crystal again right now, before they re-totem.",
                    "Mid fight|You popped: re-totem first, then fight.",
                    "Mid fight|They're surrounded: head crystal or anchor.",
                    "Mid fight|Keep placing obsidian where they'll walk.",
                    "When you're low|Pearl out to heal; crystals end fights fast.",
                    "When you're low|Eat a gap behind obsidian.",
                    "Positioning|Fight from low ground: holes and craters, not on top of blocks.",
                    "Positioning|Don't stand on open ground: crystals can be placed all around you.",
                    "Resources|Watch your totem count; fight carefully on your last one.",
                    "Reading them|They always pearl out at low health: block their path or follow fast.",
                    "Finishing|They're on their last totem: commit everything."};
            case "SMP", "DIA_SMP" -> new String[]{
                    "Opening|Look around first: are there other players near?",
                    "Opening|Check their armour before you engage.",
                    "Opening|Don't fight at low health or with broken armour.",
                    "Mid fight|Eat or pot between exchanges, not in the middle of one.",
                    "Mid fight|Shield up when they charge, axe their shield when they turtle.",
                    "Mid fight|Use the terrain: hills, trees and water all matter.",
                    "Mid fight|They mace-dropped: move sideways, don't stand under them.",
                    "When you're low|Leave early: you keep your gear, they waste theirs.",
                    "When you're low|Pearl, block up or use water to break the chase.",
                    "When you're low|Totem in your off hand before it gets close.",
                    "Third players|Someone's coming: end it or leave now.",
                    "Third players|Let two others fight first, then clean up.",
                    "Resources|Count their gaps and totems as they use them.",
                    "Reading them|They run every time they're low: cut them off or let them go.",
                    "Finishing|They're out of gaps: push now."};
            case "MACE" -> new String[]{
                    "Opening|Get height before you engage.",
                    "Opening|Count their wind charges as they use them.",
                    "Mid fight|They're launching: sprint sideways, don't stand still.",
                    "Mid fight|You're above them: line up and drop.",
                    "Mid fight|On the ground with a mace: switch to sword.",
                    "Mid fight|Knock them out of their fall with a wind charge.",
                    "When you're low|Re-totem, then get height again before trading.",
                    "When you're low|Don't fight from below; get out and reset.",
                    "Reading them|They always drop from the same side: be ready to sidestep.",
                    "Reading them|They're out of wind charges: they can't get height fast now.",
                    "Finishing|They popped: drop again before they re-totem."};
            case "SPEAR_MACE" -> new String[]{
                    "Opening|Spear at range; don't rush into their spear.",
                    "Mid fight|They're inside spear range: switch to sword or mace.",
                    "Mid fight|They're launching: sidestep, then punish the landing.",
                    "Mid fight|Strafe around a spear, never straight at it.",
                    "When you're low|Back off at spear range and re-totem.",
                    "Reading them|They always charge with the spear: sidestep and hit back.",
                    "Finishing|They popped: drop or charge again right away."};
            case "UHC" -> new String[]{
                    "Opening|Pre-gap and load your crossbow before you engage.",
                    "Opening|Open with the axe; rod or bow if they're still at range.",
                    "Opening|Count their golden apples and heads.",
                    "Mid fight|Water bucket under you when you're launched.",
                    "Mid fight|Block their arrows with a wall, don't trade bow shots at range.",
                    "Mid fight|Never turn your back or hold S without stopping their momentum.",
                    "Mid fight|Melee first: utility sets up damage, it doesn't deal it.",
                    "When you're low|Make space with water, a crossbow shot or webs, then eat.",
                    "When you're low|Pillar up or block off to escape.",
                    "When you're low|Four-webs: block off and web whichever side they pick, then heal.",
                    "Matchups|They're aggressive: play passive. Shield, space and punish their rush.",
                    "Matchups|They're passive: drain them. Take their water, lava their feet, web them.",
                    "Matchups|They're draining you: go aggressive and give them no time.",
                    "Matchups|Adaptive: switch style mid-fight when theirs changes.",
                    "Third players|Let others fight first; take fights you're favoured in.",
                    "Resources|More golden apples than them: drag it out.",
                    "Reading them|They always rod first: strafe as they throw.",
                    "Finishing|They're low: keep pressure on so they panic-gap in your face.",
                    "Finishing|They're out of heals: stay on them."};
            case "BEDWARS" -> new String[]{
                    "Opening|Don't rush across a long bridge alone.",
                    "Opening|Get armour and a better sword before your first fight.",
                    "Mid fight|You're near the void: back away from the edge before trading.",
                    "Mid fight|Knock them sideways off the bridge.",
                    "Mid fight|They're on a one-block bridge: one good sprint hit ends it.",
                    "When you're low|Block clutch under you when knocked toward the void.",
                    "When you're low|Back off to your island and heal.",
                    "Third players|Another team is coming: finish fast or leave.",
                    "Positioning|Fight on your island, near blocks you can place.",
                    "Finishing|They're knocked toward the void: chase with one more hit."};
            default -> new String[0];
        };
    }

    private static String[] strat(String mode) {
        return switch (mode) {
            case "SWORD" -> new String[]{
                    "Treat the first 10 seconds as scouting: how do they open, reset and strafe?",
                    "Change one thing when you're losing; repeat what works when you're winning."};
            case "AXE" -> new String[]{
                    "Let them swing first; punish the miss or the lowered shield.",
                    "Disable, then commit everything in the 5 seconds their shield is down.",
                    "Circle to their open side instead of hitting the front of the shield.",
                    "When your shield is down, run until it's back."};
            case "NETH_POT", "DIA_POT" -> new String[]{
                    "Every fight is a pot count: win it, then force the fight.",
                    "Heal with space and cover, never in their face.",
                    "Deny their healing: stay on them when they turn to run.",
                    "Keep one pearl for an escape.",
                    "Short trades when they have more pots, long fights when you do.",
                    "Read their healing habit and punish it."};
            case "CRYSTAL" -> new String[]{
                    "Defence first: surround, totem, then attack.",
                    "Punish every pop before they re-totem.",
                    "Low ground and cover decide crystal fights.",
                    "Fight hardest when they're on their last totem.",
                    "Pearl out early instead of dying in a surround."};
            case "SMP", "DIA_SMP" -> new String[]{
                    "Only take fights you're favoured in: health, gear, height, no one else around.",
                    "Leaving early is a win: you keep your gear.",
                    "Always know your escape: pearl, blocks, water.",
                    "Let other players fight first.",
                    "Count their resources as they use them, and push when they run out.",
                    "Use terrain: never fight on open ground when they have a bow."};
            case "MACE" -> new String[]{
                    "Height decides mace fights: get it first, keep it.",
                    "Never stand still under a mace.",
                    "Count wind charges: no charges, no height.",
                    "Switch to sword on the ground.",
                    "Punish every pop with another drop."};
            case "SPEAR_MACE" -> new String[]{
                    "Range with the spear, height with the mace, close with the sword.",
                    "Never walk straight into a spear.",
                    "Punish their landing after every mace drop."};
            case "UHC" -> new String[]{
                    "Pre-gap, load the crossbow, then open with the axe.",
                    "Melee damage first; webs, lava and water set it up.",
                    "Place utility from 4 blocks, never inside their reach.",
                    "Heal with space: golden heads for pushes and emergencies, gaps at a safe distance.",
                    "Read their style: passive beats aggressive, drain beats passive, aggressive beats drain.",
                    "Let others fight first, then take the favoured fight.",
                    "Count their heals and push when they're out."};
            case "BEDWARS" -> new String[]{
                    "Fight away from the void; knockback is the real damage.",
                    "Gear up before rushing; a sword upgrade wins fights.",
                    "Never rush a long bridge alone.",
                    "Knock players off sideways, not forward.",
                    "Defend the bed first, then rush."};
            default -> new String[0];
        };
    }
}
