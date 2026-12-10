package vantage.coach;

import vantage.config.Prefs;

/**
 * The gamemode you're being coached for. Each mode turns on only the coaching that fits it (the live
 * reads of what you see, and which kinds of advice), and carries its own techniques, advice and
 * strategy for the Coach page.
 */
public enum CoachMode {
    SWORD("Sword", 0, cover(Coach.T_MECH, Coach.T_EDGE),
            "Duels with no heals: spacing, combos, crits and knockback decide it.",
            techniques(
                    "Spacing|3-block hit: hit at the very edge of reach as they step in; they can't hit back from there.",
                    "Spacing|W-tap: let go of W for a moment between hits so every hit is a sprint hit.",
                    "Spacing|S-tap: tap S after your hit when they rush in, so they walk into your next one.",
                    "Spacing|Hold S: when you're being comboed or they rush you, hold S to make them over-run you.",
                    "Spacing|Sprint cut: stop sprinting at the right moment to change your knockback and spacing.",
                    "Knockback|Jump reset: jump the moment you're hit to cut the knockback.",
                    "Knockback|Flyout: press S and jump as you're hit to fly far back for spacing.",
                    "Crits|Crit: jump and hit on the way down when you get a free hit.",
                    "Crits|Standing crit: crit from a standstill instead of running in.",
                    "Crits|Double crit: land two crits back to back.",
                    "Crits|No-KB crit: a crit without sprint knockback, so they stay close for your next hit.",
                    "Crits|P-crit: a crit timed perfectly as they step into your range.",
                    "Crits|S-crit: tap S to back off, then crit them as they come in.",
                    "Hit timing|Hit select: choose when to hit instead of spamming; time one hit as they step in.",
                    "Hit timing|Pick hits: only swing when they can't hit back.",
                    "Hit timing|Double hits: two quick hits in a row when they're stuck in range.",
                    "Hit timing|Delay hits: against a player who jump resets a lot, let them jump, then hit as they land.",
                    "Combos|Uppercut: hit them upward as they jump in, to start a combo from below.",
                    "Movement|Strafing: strafe to mess with their aim, and switch sides so it isn't predictable.",
                    "Movement|Hit deflect: move or turn as they swing so their hit lands badly.",
                    "Aim|Aiming: track their chest as they strafe so you don't miss hits.",
                    "Delay combos|Delay combo: in a combo, wait a beat after the cooldown fills so your hit catches them in the air, where they can't jump reset.",
                    "Delay combos|Full-charge hits: let the sword cooldown fill before every hit; an early hit is weak and gives no real knockback.",
                    "Delay combos|Combo rhythm: hit, w-tap, count, hit. A steady beat they can't time a reset to.",
                    "Exchanges|First hit: each exchange starts after a quiet moment; sit at 3.2 and let them step into your hit.",
                    "Exchanges|Opener mix: switch between a sprint hit, a crit and a delayed hit to open, so they can't plan around it.",
                    "Reading|Rhythm read: if they swing on a steady beat, step back right before it and hit while they recharge.",
                    "Reading|Opener read: notice how they start exchanges (jump crit, sprint in, wait) and counter it.",
                    "Positioning|High ground: fight from the higher block; get off the low ground before trading.",
                    "Ping|Ping play: check both pings in the tab list. Higher ping: fight at range and swing a touch early. Lower ping: trade up close."),
            advice(
                    "Fight plan|Opening: come in strafing, take the first hit at the edge of reach.",
                    "Fight plan|You broke their combo: w-tap and keep them in range.",
                    "Fight plan|Ahead on hits: play safe at the edge of reach.",
                    "Fight plan|Behind on hits: switch strafe, delay hits, fight for the first hit.",
                    "Fight plan|Long even fight: break their timing.",
                    "Distance|Out of range (6+): reset and come back in strafing, not in a straight line.",
                    "Distance|Closing in (3.6 to 6): strafe in and be first into 3 blocks, or jump in for a crit.",
                    "Distance|Edge of reach (3 to 3.6): hold, let them step in, and hit for the 3-block hit.",
                    "Distance|In range (2.2 to 3): hit first and w-tap; s-tap out if they win the trades.",
                    "Distance|Too close (under 2.2): back out with S, flyout, or a standing crit.",
                    "When they're on top|Comboed: jump reset each hit, hold S and strafe out, or flyout. Near an edge, reset instead of flyout.",
                    "When they're on top|Comboed while spamming back: stop, hit select, time one hit as they step in.",
                    "When they're on top|Comboed head-on: strafe across their swing (hit deflect).",
                    "When they're on top|Getting crit: back out with S as they jump, or uppercut them in the air.",
                    "When they're on top|They jump in at you: uppercut on the way up, or s-tap so the crit lands short.",
                    "When they're on top|Momentum flipped: reset spacing with S before trading again.",
                    "When they're on top|Low and behind: flyout or hold S, make them come to you, then hit select.",
                    "When they're on top|Out-reached: step in on their whiff, don't walk into their hit.",
                    "When they're on top|Hit in the air: only jump for crits when they can't hit back.",
                    "Reading them|They whiff: step in and take the free hit (pick hits).",
                    "Reading them|They're spamming: sit at the edge of range, let them whiff, then hit.",
                    "Reading them|They wait at range: step in and s-tap out to bait their swing.",
                    "Reading them|They back off: chase with a jump and land a crit as you reach them.",
                    "Reading them|They rush in after your hit: s-tap.",
                    "Reading them|They jump reset a lot: delay your hits and pick them as they land.",
                    "Reading them|They strafe one way: lead your aim to that side, strafe the other way.",
                    "Your hits|Hits land short: hit first at the edge of reach (3-block).",
                    "Your hits|Swinging out of range: wait for them to step in.",
                    "Your hits|Too close: back out to about 3 blocks.",
                    "Your hits|Spamming and missing: hit select, fewer timed swings.",
                    "Your hits|Missing in range: track their chest; aim at the centre, not the edge.",
                    "Your hits|Few sprint hits: w-tap between hits.",
                    "Your hits|Knockback sends them out of range: sprint cut on the follow-up.",
                    "Your hits|Slow follow-ups: double hits while they're still in range.",
                    "Crits and combos|No crits: jump and hit on the way down when you get a free hit.",
                    "Crits and combos|Crit mid-combo: go for a no-KB crit or a double crit next.",
                    "Crits and combos|They're right on you: standing crit instead of walking back.",
                    "Crits and combos|5+ hit combo: w-tap each hit and strafe with them.",
                    "Crits and combos|Combo broken or let go: w-tap after hits, sprint back in after the knockback.",
                    "Crits and combos|Trading hit for hit: hit first, then w-tap to start a combo.",
                    "Their jump resets|They reset every hit: delay your next hit until they land, or crit them on the way down.",
                    "Their jump resets|They're coming down from a reset: hit as they land.",
                    "Their jump resets|Well-timed resets: don't trade close; win with spacing and 3-block hits.",
                    "Their jump resets|Late resets: keep your normal timing, your hits still push them.",
                    "Their jump resets|They only reset once you combo: open with a crit or a delayed hit.",
                    "Their jump resets|They stopped resetting: sprint hits and w-tap combos now.",
                    "Their jump resets|They never reset: go for long combos.",
                    "Their jump resets|They started resetting: switch to delayed hits.",
                    "Jump reset strategy|Next to an edge: reset every hit so the knockback can't carry you off.",
                    "Jump reset strategy|They start a combo (2 hits): reset the next one to stop it building.",
                    "Jump reset strategy|Their crits: reset them, then back out with S before their next jump.",
                    "Jump reset strategy|Even trade in range: reset to stay close and hit back first.",
                    "Jump reset strategy|Low and behind: don't reset; let the knockback or a flyout carry you out.",
                    "Jump reset strategy|They time hits around your resets: reset only every other hit.",
                    "Resets and movement|Jump reset late or early: jump the moment the hit lands.",
                    "Resets and movement|Not resetting at all: jump as you're hit to cut knockback.",
                    "Resets and movement|Walking straight in: strafe, and switch sides.",
                    "Resets and movement|Strafing one way for too long: switch it up.",
                    "Hit timing and delay combos|Hitting before the sword recharges: let the cooldown fill, one full hit beats two early ones.",
                    "Hit timing and delay combos|They reset your combo hits on the ground: delay combo, let them jump and hit them coming down.",
                    "Hit timing and delay combos|Rushing combo hits into their resets: count a beat after the cooldown, then hit.",
                    "Hit timing and delay combos|Delay combo working: keep that rhythm.",
                    "Exchanges|They win most first hits: stop walking in, sit at 3.2 and let them step into you.",
                    "Exchanges|You win first hits but lose the trade: w-tap right after the opener.",
                    "Exchanges|They open with a jump crit: s-tap back as they jump, hit them as they land.",
                    "Exchanges|Combo ran them out of range: strafe and let them come back, don't sprint straight in.",
                    "Reading them|They swing on a steady beat: step back before it, hit while they recharge.",
                    "Position and ping|You have the high ground: stay on it.",
                    "Position and ping|They're above you: strafe to their level before trading.",
                    "Position and ping|Your ping is much higher: fight at the edge of reach and swing a touch early.",
                    "Position and ping|Your ping is much lower: trade up close and keep them in combos.",
                    "Position and ping|Both on very low ping: it comes down to spacing and first hits."),
            strategy("Take the first hit, then hold the combo with w-taps.",
                    "Watch their first few hits: do they jump reset, and how fast? Plan your timing around it.",
                    "Against a resetter, rhythm beats speed: hit on their landing, not on your cooldown.",
                    "Against a non-resetter, sprint hits and w-taps win: go for long combos.",
                    "Keep about 3 blocks; make them walk into your range.",
                    "Strafe both ways; one-way strafing is easy to read.",
                    "Stay off the edge of the arena; knockback ends rounds.",
                    "Opening: come in strafing; the first hit decides most rounds.",
                    "Ahead on hits: play safe at the edge of reach.",
                    "Behind on hits: change something, don't repeat what's losing.",
                    "Long even fight: break their timing with strafe switches and delayed hits.",
                    "Every exchange is its own fight: win the first hit, then the combo, then reset.",
                    "Fight on their landings, not on your clicks: a delayed full hit beats an early weak one.",
                    "Play like you're thinking: watch their opener and their beat for the first 10 seconds, then counter.",
                    "Check pings in the tab list before the fight and choose close trades or range to match.",
                    "Take the higher block whenever you can, and never trade from below.")),
    AXE("Axe", Flag.SHIELD, cover(Coach.T_READS, Coach.T_EDGE),
            "Axe and shield: punish their shield, protect yours.",
            techniques("Shield|Shield disable: hit their raised shield with your axe.",
                    "Shield|Shield timing: raise it as they charge, drop it to swing."),
            advice("They're shielding: switch to your axe and disable it, or wait it out.",
                    "Your shield got disabled: back off for 5 s until it's back.",
                    "After you disable their shield: commit to hits for those 5 seconds.",
                    "They hold the shield up a long time: strafe around it, it only covers the front."),
            strategy("Bait their swing with your shield, then punish the cooldown.",
                    "Don't swing into a raised shield with your sword.",
                    "Keep your shield ready more than your sword.",
                    "Trade only when their shield is down or disabled.")),
    NETH_POT("Neth Pot", Flag.SPLASH | Flag.PEARL | Flag.GAP, cover(Coach.T_READS, Coach.T_DISENGAGE, Coach.T_EDGE),
            "Netherite pot: count their pots; a player out of pots loses the long fight.",
            techniques("Healing|Pot with space: run, break line of sight, then splash at your feet.",
                    "Movement|Pearl to reset, not as a last second escape."),
            advice("Every splash you see is one fewer heal for them.",
                    "A pearl away means they can't escape that way again right away.",
                    "Back off early at half health while you still have pots.",
                    "They're healing: rush in, they're slowed and can't swing.",
                    "Low with pots left: make space, break line of sight, then pot.",
                    "They pearled out: they're probably low. Follow only if it's safe."),
            strategy("Win the pot count, then force the fight.",
                    "Make them pot under pressure; it wastes their heals.",
                    "Count pots both ways: the player with more pots can afford to trade.",
                    "Fight near cover you can pot behind.")),
    DIA_POT("Dia Pot", Flag.SPLASH | Flag.PEARL | Flag.GAP, cover(Coach.T_READS, Coach.T_DISENGAGE, Coach.T_EDGE),
            "Diamond pot: armour breaks sooner, so heals, pearls and timing decide it.",
            techniques("Healing|Pot with space: run, break line of sight, then splash at your feet.",
                    "Movement|Pearl to reset, not to chase."),
            advice("Count their pots and pearls; push when both are low.",
                    "Back off at half health with pots left; you can reset, they can't punish.",
                    "They're healing: rush in, they're slowed and can't swing.",
                    "Low with pots left: make space, break line of sight, then pot.",
                    "They pearled out: they're probably low. Follow only if it's safe."),
            strategy("Trade efficiently: don't pot after every hit.",
                    "Watch your armour; a broken piece loses the fight.",
                    "Count pots both ways and push when you're ahead.",
                    "Fight near cover you can pot behind.")),
    CRYSTAL("Crystal", Flag.TOTEM | Flag.GAP | Flag.PEARL, cover(Coach.T_READS, Coach.T_ENGAGE, Coach.T_DISENGAGE, Coach.T_EDGE),
            "Crystal: totem pops and positioning decide fights.",
            techniques("Totems|Re-totem straight after a pop.",
                    "Movement|Pearl out of a bad position, not to chase."),
            advice("Count their totem pops and pressure right after one.",
                    "Never stand in the open next to their obsidian.",
                    "Swap out before an armour piece breaks.",
                    "You popped: re-totem now and back off before trading again.",
                    "They're eating a gap: push now while they're slowed.",
                    "Low with gaps left: get behind cover, then eat."),
            strategy("Take fights from cover and height.",
                    "Leave when you're down a totem and they aren't.",
                    "Keep a totem in your offhand at all times.",
                    "Reset after every pop instead of trading on.")),
    SMP("SMP", Flag.GAP | Flag.PEARL | Flag.TOTEM | Flag.SHIELD | Flag.MACE | Flag.WIND,
            cover(Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
            "SMP: third parties, totems and terrain matter as much as the fight.",
            techniques("Shield|Shield up against charges; axe their shield.",
                    "Movement|Pearl to reset; keep one for escaping."),
            advice("Check who else is around before you engage.",
                    "Count their gaps and totem pops.",
                    "Back off when a third player shows up.",
                    "They're eating: rush in, they're slowed.",
                    "You popped: re-totem and back off before trading again.",
                    "Height and a mace: line up over them and drop.",
                    "Low with heals: make space and heal before re-engaging."),
            strategy("Fight near cover; never chase into unknown terrain.",
                    "Only take fights you're favoured in: health, gear, height, nobody else near.",
                    "Keep a pearl for escaping, always.",
                    "Disengage early: you keep your loot, they waste theirs.")),
    DIA_SMP("Dia SMP", Flag.GAP | Flag.PEARL | Flag.TOTEM | Flag.SHIELD | Flag.SPLASH,
            cover(Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
            "Diamond SMP: gear is even, so resources and timing win.",
            techniques("Shield|Shield up as they charge; axe their shield when they turtle.",
                    "Healing|Pot or gap after making distance, not mid-trade."),
            advice("Track their gaps, pots and pearls.",
                    "Back off when a third player shows up.",
                    "They're healing: rush in, they're slowed.",
                    "You popped: re-totem and back off.",
                    "Low with heals: make space and heal before re-engaging."),
            strategy("Leave a losing fight early: you keep your gear, they waste theirs.",
                    "Fight near cover and your teammates.",
                    "Keep a pearl for escaping, always.",
                    "Fight where your teammates can reach you.")),
    MACE("Mace", Flag.MACE | Flag.WIND | Flag.GAP | Flag.PEARL | Flag.TOTEM,
            cover(Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
            "Mace: the drop is the fight. Watch who's above whom.",
            techniques("Mace|Wind charge up, then drop with the mace.",
                    "Movement|Sidestep a smash instead of standing still."),
            advice("Never stand still under a player holding a mace.",
                    "A wind charge often means a smash is coming.",
                    "You have height and a mace: line up over them and drop.",
                    "You popped: re-totem and back off.",
                    "They're eating: push in before they finish."),
            strategy("Get height first: the higher player controls the fight.",
                    "Fight away from open sky where they can launch freely.",
                    "Keep wind charges for launching, not just escaping.",
                    "Don't fight in tunnels or under low roofs as the mace player.")),
    SPEAR_MACE("Spear Mace", Flag.MACE | Flag.WIND | Flag.SPEAR | Flag.GAP | Flag.PEARL | Flag.TOTEM,
            cover(Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
            "Spear and mace: watch range and height together.",
            techniques("Spear|Close in fast on a spear; stay out of its line.",
                    "Mace|Wind charge up, then drop with the mace."),
            advice("Their spear out-reaches your sword.",
                    "Never stand still under a player holding a mace.",
                    "A wind charge often means a smash is coming.",
                    "You have height and a mace: line up over them and drop.",
                    "You popped: re-totem and back off.",
                    "They're eating: push in before they finish."),
            strategy("Control height and distance: spear at range, mace from above.",
                    "Keep wind charges for launching.",
                    "Switch spear to mace only when you have the height.")),
    UHC("UHC", Flag.GAP | Flag.PEARL | Flag.SHIELD,
            cover(Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
            "UHC: no natural regen, so every heart and golden apple counts.",
            techniques("Openers|Rod or bow to open, then sword.",
                    "Escapes|Block up or bucket to break a bad fight."),
            advice("Count their golden apples and heads.",
                    "Don't trade when you're lower; reset instead.",
                    "Mind lava and third players near the border.",
                    "They're eating a gap or head: rush in now.",
                    "Low with gaps left: make space, block up, then eat.",
                    "They pearled out: they're probably low. Don't chase into others."),
            strategy("Take fights you're favoured in and let others fight first.",
                    "Keep your gap count higher than theirs.",
                    "Count your gaps against theirs before you commit.",
                    "Fight at the edge of other fights, not in the middle.")),
    BEDWARS("Bedwars / Skywars", Flag.GAP | Flag.PEARL,
            cover(Coach.T_EDGE, Coach.T_THIRD, Coach.T_ENGAGE, Coach.T_READS, Coach.T_DISENGAGE),
            "Bridging modes: the void is the biggest killer.",
            techniques("Void|Place a block under you when knocked toward the void.",
                    "Void|Pearl back if you're knocked off with one."),
            advice("Never fight on a one-block bridge if you can avoid it.",
                    "Watch for players crossing to you and from other islands.",
                    "They're eating: push them toward the edge while they're slowed.",
                    "Low: retreat to your island and heal before fighting again."),
            strategy("Take fights on your island, near blocks you can place.",
                    "Let other teams fight first, then clean up.",
                    "Protect your bed before you go out to fight.",
                    "Cross bridges when other teams are busy."));

    /** What a mode reads: the items and actions that matter in it. */
    public static final class Flag {
        public static final int GAP = 1, DRINK = 2, SPLASH = 4, PEARL = 8, TOTEM = 16, SHIELD = 32, MACE = 64, WIND = 128, SPEAR = 256;
        private Flag() {}
    }

    public final String label, summary;
    /** "Group|text" entries, shown under their group on the Coach page. */
    public final String[] techniques;
    public final String[] advice, strategy;
    public final int flags;
    private final int topics;

    CoachMode(String label, int flags, int topics, String summary, String[][] techniques, String[][] advice, String[][] strategy) {
        this.label = label;
        this.flags = flags | (flags & Flag.GAP) / Flag.GAP * Flag.DRINK;  // gapple modes also count drunk potions
        this.topics = topics;
        this.summary = summary;
        this.techniques = techniques[0];
        this.advice = advice[0];
        this.strategy = strategy[0];
    }

    private static int cover(int... topics) {
        int m = 0;
        for (int t : topics) m |= 1 << t;
        return m;
    }

    private static String[][] techniques(String... s) { return new String[][]{s}; }

    private static String[][] advice(String... s) { return new String[][]{s}; }

    private static String[][] strategy(String... s) { return new String[][]{s}; }

    public boolean has(int flag) { return (flags & flag) != 0; }

    /** Does this mode get this kind of live coaching? The loss review always applies. */
    public boolean covers(int topic) { return topic == Coach.T_REVIEW || (topics & 1 << topic) != 0; }

    public boolean heals() { return has(Flag.GAP) || has(Flag.SPLASH) || has(Flag.DRINK); }

    public static String[] labels() {
        CoachMode[] v = values();
        String[] out = new String[v.length];
        for (int i = 0; i < v.length; i++) out[i] = v[i].label;
        return out;
    }

    public static CoachMode current() {
        CoachMode[] v = values();
        int i = Prefs.Coach.MODE.i();
        return i >= 0 && i < v.length ? v[i] : SWORD;
    }
}
