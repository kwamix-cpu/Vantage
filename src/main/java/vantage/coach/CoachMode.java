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
                    "Knockback|Jump reset: jump the moment you're hit while moving forward. Time it on impact (watch their swing, turn up hurt shake); don't spam it.",
                    "Knockback|Flyout: hold S and jump right before the hit to fly back out of the trade and rebuild momentum.",
                    "Crits|Crit: jump and hit on the way down when you get a free hit.",
                    "Crits|Standing crit: sprint hit, jump straight up, crit on the way down. Punishes players who try to punish-crit you, and counters jump resetters.",
                    "Crits|Double crit: jump right after landing a crit to crit again and beat their punish crit. Risky against sprint hits: fly out with S, bait the punish crit, or move behind them.",
                    "Crits|Hop crit: crit off a hop; punishes players who jump reset your deflections.",
                    "Crits|Sprint crit: skip the sprint reset after a sprint hit so your crit covers extra distance.",
                    "Crits|No-KB crit: a crit without sprint knockback, so they stay close for your next hit.",
                    "Crits|Punish crit: use the knockback from their hit to land a counter-crit (hold W until the last moment).",
                    "Crits|S-crit: tap S to back off, then crit them as they come in.",
                    "Hit timing|Hit select: choose when to hit instead of spamming; time one hit as they step in.",
                    "Hit timing|Pick hits: only swing when they can't hit back.",
                    "Hit timing|Double hits: two quick hits in a row when they're stuck in range.",
                    "Hit timing|Delay hits: against a player who jump resets a lot, let them jump, then hit as they land.",
                    "Combos|Uppercut: sprint-hit near the peak of a jump for extra reach, then tap S to stay out of range. Great right after a deflection.",
                    "Combos|Stun: a sprint hit that knocks them out of reach so they can't hit back. Start one with a deflection, a punished whiff, a 3-block hit at full sprint speed, or a hit on a rising jumper.",
                    "Combos|Counter a stun: hold S and jump right before the stun hit (not a hit late) to fly out clean.",
                    "Knockback|Golden rule (Theobald): a hit on a falling player sticks them to the floor. Wait for them to land or rise before your sprint hit, and be falling yourself when they hit you.",
                    "Knockback|Safe jump reset spots: predictable combo rhythms, their deflections, and 3-block trade starters (which can set up a falling crit).",
                    "Combos|Sprint sweep: skip the sprint reset so the hit deals less knockback and a retreating player can't fly out.",
                    "Combos|Delayed sprint hit: after 2 to 4 hits, pause slightly so their jump reset is mistimed and they get launched.",
                    "Combos|Weak-hit mix-up: a quick low-cooldown hit to catch someone running away or set up a crit.",
                    "Movement|Lunge: hit full sprint speed for a moment, then sprint-jump to close a gap or chase.",
                    "Movement|Hops: let go of W, jump, press W mid-air and sprint-hit on the way down. Disguises sprint hits as crits and builds into lunges.",
                    "Movement|Baits: pause or tap S so they mistime a jump or step in.",
                    "Knockback|Momentum: moving in at full speed when you're hit cuts the knockback; standing still or strafing aimlessly makes it worse.",
                    "Knockback|Rising vs falling: hits while rising launch you up; hits while falling push you down so you recover sprint faster.",
                    "Movement|Strafing: strafe to mess with their aim, and switch sides so it isn't predictable.",
                    "Deflections|Deflection: sprint-hit them right after they hit you. You recover first, so it stuns them and beats crit spam.",
                    "Deflections|S-tap deflection: the same, with an S-tap first to make space when you're too close.",
                    "Deflections|Reverse deflection: deflect their mistimed deflection.",
                    "Aim|Aiming: track their chest as they strafe so you don't miss hits.",
                    "Momentum timing|Ahead (you hit last): you have the momentum, so hit first again.",
                    "Momentum timing|Equal momentum: slight hit select, swing a hair after they do.",
                    "Momentum timing|Behind (they hit last): hit right after they hit you, never before.",
                    "Momentum timing|Distance: the farther they come from, the faster you must react; get ready early.",
                    "Momentum timing|No autopilot: read who has the momentum before every swing, and use your reaction time.",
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
                    "When they're on top|Comboed head-on: deflect, sprint-hit them the moment their hit lands.",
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
                    "Position and ping|Both on very low ping: it comes down to 3-block hits; back out early and stun their rush.",
                    "From the videos|They take little knockback: lean on crits backed by sprint hits.",
                    "From the videos|They take big knockback: sprint hits and combos.",
                    "From the videos|They fly out of your combo: sprint sweep or lunge.",
                    "From the videos|Hit while standing still: keep moving in at full speed to cut knockback.",
                    "From the videos|Hit mid-strafe with no forward speed: strafe less, keep W and press them.",
                    "From the videos|Hit while rising: be falling when they swing.",
                    "From the videos|Resets too early: don't spam jump, jump on impact.",
                    "From the videos|They out-space you: hit select after a jump reset, or make them aim with unpredictable strafes and shift timing.",
                    "From the videos|They crit spam you: deflect.",
                    "From the videos|Deflections working: if they reset them, hop crit.",
                    "From the videos|Your sprint hits land on falling players: wait until they land or rise.",
                    "From the videos|They whiff: punish it with a sprint hit to stun them.",
                    "From the videos|They reset every hit: delayed sprint hit to force an early jump, or a standing crit.",
                    "Momentum (Redisgreen)|They hit last: don't swing first, hit right after their next hit lands.",
                    "Momentum (Redisgreen)|You hit first: you have the momentum, hit again first.",
                    "Momentum (Redisgreen)|Equal momentum coming in: slight hit select.",
                    "Momentum (Redisgreen)|Closing fast from range: react early, the window is short.",
                    "Momentum (Redisgreen)|Swinging while knocked out of range: you're on autopilot, read the momentum first.",
                    "After the fight|Work on: up to three things to practise, with the numbers, and what you did best.",
                    "After the fight|Breakdown: hits, accuracy, first hits, time in range, crits, combos, resets, deflects, knockback, HP lost and lowest HP.",
                    "After the fight|Tier line: your Sword tier over all your Sword fights and how this fight moved it, your last 10 against the 10 before, and your best and weakest skill. The same numbers as the Tier Ranking page."),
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
                    "Take the higher block whenever you can, and never trade from below.",
                    "Read first (Verniq): how much knockback do they take? Lots: combos. Little: crits backed by sprint hits.",
                    "Play to your strengths: pull the fight toward what you do best, spacing or aim.",
                    "Momentum is your knockback armour (edgin): keep moving in at speed, and lean on jump resets last.",
                    "On high ping (Intel): leave extra space and swing faster, since hits stack before knockback lands.",
                    "On low ping (Verniq): you take knockback instantly, so back out early and stun their rush with a timed hit.",
                    "Practice one technique at a time against a bot until it's muscle memory.",
                    "Hit falling players only when you want them to stay close; for knockback, wait until they land or rise.",
                    "Jump reset in the safe spots (their combo rhythm, their deflections, 3-block starters), not on every hit.",
                    "Momentum decides each exchange (Redisgreen): ahead, hit first; equal, hit select slightly; behind, hit after them.",
                    "Never attack on autopilot: know whether you have the momentum before you swing.",
                    "Use your reaction time: the farther the approach, the earlier you need to be ready.",
                    "Watch your HP per hit: if theirs hurt more, stop trading and win on spacing and deflections.",
                    "Once you're ahead on HP, play safe and close it out; don't give back a combo.")),
    AXE("Axe", Flag.SHIELD, cover(Coach.T_MECH, Coach.T_READS, Coach.T_EDGE),
            "Axe and shield: disable theirs, respect the 250 ms delay on yours, and follow every disable up.",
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
    NETH_POT("Neth Pot", Flag.SPLASH | Flag.PEARL | Flag.GAP, cover(Coach.T_MECH, Coach.T_READS, Coach.T_DISENGAGE, Coach.T_EDGE),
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
    DIA_POT("Dia Pot", Flag.SPLASH | Flag.PEARL | Flag.GAP, cover(Coach.T_MECH, Coach.T_READS, Coach.T_DISENGAGE, Coach.T_EDGE),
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
            strategy("Take fights from cover and low ground.",
                    "Leave when you're down a totem and they aren't.",
                    "Keep a totem in your offhand at all times.",
                    "Reset after every pop instead of trading on.")),
    SMP("SMP", Flag.GAP | Flag.PEARL | Flag.TOTEM | Flag.SHIELD | Flag.MACE | Flag.WIND | Flag.UTIL,
            cover(Coach.T_MECH, Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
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
    DIA_SMP("Dia SMP", Flag.GAP | Flag.PEARL | Flag.TOTEM | Flag.SHIELD | Flag.SPLASH | Flag.UTIL,
            cover(Coach.T_MECH, Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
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
            cover(Coach.T_MECH, Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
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
            cover(Coach.T_MECH, Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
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
    UHC("UHC", Flag.GAP | Flag.PEARL | Flag.SHIELD | Flag.UTIL,
            cover(Coach.T_MECH, Coach.T_READS, Coach.T_ENGAGE, Coach.T_THIRD, Coach.T_DISENGAGE, Coach.T_EDGE),
            "UHC: no natural regen. Disables, webs and lava set up your melee; heal with space.",
            techniques("Openers|Axe first: disable their shield, then swap to the sword for crits.",
                    "Escapes|Water, blocks or webs to break a bad fight, then heal."),
            advice("Count their golden apples and heads.",
                    "Don't trade when you're lower; reset instead.",
                    "Mind lava and third players near the border.",
                    "They're eating a gap or head: rush in now.",
                    "Low with gaps left: make space, block up, then eat.",
                    "They pearled out: they're probably low. Don't chase into others.",
                    "After the fight|Work on: disables and follow-ups, the 4-block rule, water timing and heal discipline, with the numbers.",
                    "After the fight|Breakdown: disables (followed up), sword hits into their shield, swap speed, utility landed, stun webs, drains, and heals (hit while eating, in their face)."),
            strategy("Take fights you're favoured in and let others fight first.",
                    "Keep your gap count higher than theirs.",
                    "Count your gaps against theirs before you commit.",
                    "Fight at the edge of other fights, not in the middle."));
    // Bedwars / Skywars was removed in 1.3.5: fights tagged with it count as untagged

    /** What a mode reads: the items and actions that matter in it. */
    public static final class Flag {
        public static final int GAP = 1, DRINK = 2, SPLASH = 4, PEARL = 8, TOTEM = 16, SHIELD = 32, MACE = 64, WIND = 128, SPEAR = 256,
                /** Webs, lava and water buckets: UHC-style utility. */
                UTIL = 512;
        private Flag() {}
    }

    public final String label, summary;
    /** "Group|text" entries, shown under their group on the Coach page. Shared lines may carry a skill tag (see Kit.filter). */
    private final String[] rawTechniques, rawAdvice, rawStrategy;
    private String[] techniques, advice, strategy;
    public final int flags;
    private final int topics;

    CoachMode(String label, int flags, int topics, String summary, String[][] techniques, String[][] advice, String[][] strategy) {
        this.label = label;
        this.flags = flags | (flags & Flag.GAP) / Flag.GAP * Flag.DRINK;  // gapple modes also count drunk potions
        this.topics = topics;
        this.summary = summary;
        this.rawTechniques = ModeTips.join(techniques[0], ModeTips.techniques(name()));
        this.rawAdvice = ModeTips.join(advice[0], ModeTips.advice(name()));
        this.rawStrategy = ModeTips.join(strategy[0], ModeTips.strategy(name()));
    }

    /** This kit's techniques, with shared lines that don't fit the kit left out (Kit matrix). */
    public String[] techniques() { return techniques != null ? techniques : (techniques = Kit.filter(rawTechniques, this)); }

    public String[] advice() { return advice != null ? advice : (advice = Kit.filter(rawAdvice, this)); }

    public String[] strategy() { return strategy != null ? strategy : (strategy = Kit.filter(rawStrategy, this)); }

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
