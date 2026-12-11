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
            "Melee basics|W-tap: let go of W for a moment after each hit so the next one is a sprint hit.",
            "Melee basics|S-tap: tap S after your hit to make space when they rush you.",
            "Melee basics|Jump reset: jump the moment their hit lands to take less knockback.",
            "Melee basics|Crit: jump and hit on the way down for 50% more damage.",
            "Melee basics|3-block hit: hit at the very edge of reach as they step in.",
            "Melee basics|Deflect: sprint-hit right after they hit you; you recover first.",
            "Melee basics|Strafe: move sideways while you fight so their aim has to work.",
            "Melee basics|Hit select: swing on time, not as fast as you can click."};
    private static final String[] MELEE_ADVICE = {
            "Melee|Hit first, then w-tap: the first hit of an exchange decides most trades.",
            "Melee|They hit last: hit right after their next hit, not into it.",
            "Melee|Equal momentum coming in: swing a hair after they do.",
            "Melee|Getting comboed: jump reset, hold S, strafe out of their line.",
            "Melee|They crit you a lot: deflect, or s-tap as they jump so the crit lands short.",
            "Melee|Swinging out of range: wait for them to step in.",
            "Melee|Too close: back out to about 3 blocks.",
            "Melee|They whiff: punish it with a sprint hit.",
            "Melee|Let the cooldown fill: one full hit beats two early ones.",
            "Melee|Keep moving in when hit: standing still takes more knockback."};

    static String[] techniques(String mode) { return join(melee(mode) ? MELEE_TECH : new String[0], tech(mode)); }

    static String[] advice(String mode) { return join(melee(mode) ? MELEE_ADVICE : new String[0], adv(mode)); }

    static String[] strategy(String mode) { return strat(mode); }

    static boolean melee(String mode) { return !mode.equals("CRYSTAL") && !mode.equals("SWORD"); }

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
                    "Movement|Height: get above them; crystals below you hurt them more than you.",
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
                    "Openers|Rod opener: rod them to start a combo with your sword.",
                    "Openers|Bow opener: hit arrows as they come in, then close.",
                    "Openers|Lava bucket: place lava to deny space, pick it back up.",
                    "Openers|Water bucket: cancel knockback and fall damage with water.",
                    "Healing|Golden head: eat it when you have space; it heals more than an apple.",
                    "Healing|Regen timing: eat before the fight gets bad, not at half a heart.",
                    "Blocks|Block wall: place blocks to stop arrows and break combos.",
                    "Blocks|Cobweb: trap them, then hit or rod.",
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
                    "Positioning|Stay above them when you can.",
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
                    "Opening|Rod or bow first, then close with the sword.",
                    "Opening|Count their golden apples and heads.",
                    "Mid fight|Water bucket under you when you're launched.",
                    "Mid fight|Lava to cut them off, then pick it back up.",
                    "Mid fight|Block their arrows with a wall, don't trade bow shots at range.",
                    "Mid fight|Cobweb them and get free hits.",
                    "When you're low|Eat a golden head with space, not in their face.",
                    "When you're low|Pillar up or block off to escape.",
                    "Third players|Let others fight first; take fights you're favoured in.",
                    "Resources|More golden apples than them: drag it out.",
                    "Reading them|They always rod first: strafe as they throw.",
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
                    "Height and cover decide crystal fights.",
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
                    "Open with rod or bow, finish with the sword.",
                    "Heal before it's urgent; golden heads first.",
                    "Use blocks, water and lava to control the fight.",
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
