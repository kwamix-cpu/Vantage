package vantage.coach;

import java.util.EnumSet;
import java.util.Set;

import static vantage.coach.Skill.*;

/**
 * The Hypixel PvP gamemodes Vantage tracks on 1.8.9. Each one grades its own skills, keeps its own profile and
 * skill tier, and carries 1.8.9 coaching written for that mode: techniques to learn, and advice for moments
 * in a fight. {@link ModeDetect} picks the mode from Hypixel's /locraw answer, the sidebar, or your kit.
 */
public enum GameMode {
    CLASSIC("Classic Duels", "Iron sword, rod and bow. Rod to start combos, bow to chip, sword to finish.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, RESETS, DEFENCE, TRADING, FIRST_HITS, RODDING, Skill.BOW),
            tips("Rod first: hit them with the rod as they walk in, then sprint-hit while their sprint is reset.",
                    "Rod-sword combo: rod, swap to sword, W-tap hit. Rod again when the combo breaks and they're 4+ blocks out.",
                    "Bow at range: shoot when they're 15+ blocks out or running. A full-charge arrow does more than a rod.",
                    "Block-hit: right-click with the sword between hits. Blocking halves damage and keeps your aim on them.",
                    "W-tap every hit: let go of W for a split second after each hit so the next one is a sprint hit.",
                    "Strafe: never walk at them in a straight line. Strafe and switch sides so their aim has to work.",
                    "Crit when it's free: jump and hit on the way down only when they can't hit back."),
            tips("Comboed: rod them in the face to reset the trade, or block-hit and strafe out to the side.",
                    "They run: bow them, don't chase on foot into their rod.",
                    "Low health: back off, use the bow, and make them come to you.",
                    "They rod you: hold W through it and sprint-hit as they swap to sword.")),
    SUMO("Sumo", "Knock them off the platform. No damage, all knockback.",
            set(AIM, SPACING, COMBOS, W_TAPS, RESETS, DEFENCE, TRADING, FIRST_HITS, CLICKING),
            tips("Stay in the middle: the player nearer the centre wins most trades.",
                    "W-tap every hit: sprint hits are the only thing that pushes them off.",
                    "Don't jump in: crits do nothing here and a jump makes you easy to knock off.",
                    "Jump reset: jump the moment you're hit so you take less knockback.",
                    "Strafe in circles: turn them so their back faces the edge, not yours.",
                    "First hit wins: hit select as they step in instead of spamming from range."),
            tips("Edge behind you: strafe sideways along the edge, never back up.",
                    "Comboed: jump reset each hit and strafe hard to one side to break their aim.",
                    "They're near the edge: W-tap two quick hits, don't let them circle back.",
                    "Even fight: hold the middle and let them come to you.")),
    BOXING("Boxing", "First to 100 hits. Combos decide everything.",
            set(AIM, SPACING, COMBOS, W_TAPS, DEFENCE, TRADING, FIRST_HITS, CLICKING),
            tips("Combo lock: W-tap every hit and keep your crosshair on their head as they fly up.",
                    "Steady clicks: 10 to 14 CPS with aim beats 20 CPS spraying.",
                    "First hit: wait at the edge of reach and hit as they step in; the first hit starts the combo.",
                    "Strafe with them: match their strafe so your aim stays on.",
                    "Speed: everyone has Speed, so spacing changes fast. Fight closer than in Classic."),
            tips("Comboed: strafe hard and jump reset to get out, then hit select.",
                    "You're comboing: don't stop W-tapping. One missed tap ends it.",
                    "Hit count behind: slow down and win single trades first.")),
    COMBO("Combo Duels", "Low hit delay, god apples and diamond armour. Keep them locked.",
            set(AIM, COMBOS, W_TAPS, DEFENCE, TRADING, CLICKING, HEALS),
            tips("Corner them: combos last longest when they're pinned against a wall.",
                    "Aim up: knockback is high, follow them into the air with your crosshair.",
                    "Eat early: god apple before the fight starts and between combos, never mid-combo.",
                    "Fast clicks matter more here: hit delay is short, so every click can hit."),
            tips("Comboed: eat a god apple when they're far, not while being hit.",
                    "You're comboing: stay under them and keep clicking.")),
    NODEBUFF("NoDebuff", "Diamond armour, healing pots and pearls.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, FIRST_HITS, POTTING),
            tips("Pot with space: sprint away, then throw the pot down at your feet while still running.",
                    "Don't waste pots: pot at 6 hearts or lower, not at 8.",
                    "Pearl to reset: pearl away when you're comboed and low.",
                    "Block-hit and W-tap: halve their damage and keep yours.",
                    "Count their pots: a player out of pots can't heal; pressure them."),
            tips("Low and comboed: pearl out, then pot.",
                    "They pot: rush in and hit while they're throwing.",
                    "You're ahead: chase and don't give them space to pot.")),
    OP("OP Duels", "Diamond gear, rod, bow and golden apples.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, RODDING, Skill.BOW, HEALS),
            tips("Rod and crit: rod them, then jump crit as they come in.",
                    "Gap with space: back off with the bow before eating.",
                    "Block-hit: diamond swords hurt; blocking halves it.",
                    "Speed and strength pots: drink before engaging, not mid-fight."),
            tips("They're eating: rush in and punish.",
                    "Comboed: rod them to break it, then strafe out.")),
    UHC("UHC Duels", "Rod, bow, buckets, blocks and golden heads.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, RODDING, Skill.BOW, HEALS, BUILDING),
            tips("Rod spam is real: rod every time they're 3 to 6 blocks out.",
                    "Bow opener: shoot as they come in across open ground.",
                    "Blocks: block their path or tower up to stop a rush.",
                    "Lava and water: lava under them, water to cancel your fall or their lava.",
                    "Heads over apples: eat a golden head for the bigger heal when you have space."),
            tips("Low health: build a wall or pillar up, then heal.",
                    "They're healing: rod them and rush.",
                    "Comboed: block-hit, strafe out, or drop water.")),
    BRIDGE("The Bridge", "Score in their goal; gapples heal and bows chip.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, DEFENCE, TRADING, Skill.BOW, HEALS, BUILDING),
            tips("Bow first: arrows down the bridge make them stop or fall.",
                    "Hit them off: on a 1-block bridge, two W-tap hits win the trade.",
                    "Build wide: add side blocks when you fight on your bridge so you don't fall.",
                    "Gap after a trade: golden apples heal instantly, eat before the next fight.",
                    "Watch the goal: score when they're busy, not after a long fight at low health."),
            tips("They're bridging to you: bow them off.",
                    "Low health: go back, eat, and defend.",
                    "You're winning the trade: push them off, then run for the goal.")),
    BOW("Bow Duels", "Bows only. Charge, lead and strafe.",
            set(Skill.BOW, TRADING, DEFENCE),
            tips("Full charge: a fully drawn arrow flies straight and hits hard.",
                    "Lead your shot: aim where they'll be, more as the distance grows.",
                    "Strafe while drawing: A and D so their arrows miss.",
                    "Aim a little high at range: arrows drop."),
            tips("They stand still: punish with a full charge.",
                    "You keep missing: stop and line up one clean shot.")),
    SKYWARS_DUEL("SkyWars Duels", "Island loot, rod and knockback off the edge.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, RODDING, Skill.BOW, BUILDING),
            tips("Gear first: armour up before the bridge fight.",
                    "Knock them off: fight with the void behind them, not you.",
                    "Rod across gaps: rod them while they bridge.",
                    "Snowballs and eggs: knock bridgers into the void."),
            tips("Void behind you: strafe sideways or block up behind.",
                    "They bridge to you: rod or bow them off.")),
    BLITZ("Blitz Duels", "Kits and a Blitz star.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, Skill.BOW, HEALS),
            tips("Learn your kit: play to its strengths.", "W-tap and block-hit like Classic."),
            tips("Comboed: strafe out and reset.")),
    MEGAWALLS("Mega Walls Duels", "Class abilities and energy.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, Skill.BOW),
            tips("Energy: hits build energy; save your ability for when it wins the trade.", "W-tap and block-hit like Classic."),
            tips("Ability ready: use it at the start of an exchange.")),
    BEDWARS("Bed Wars", "Bridging, rushing and fighting on islands.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, FIRST_HITS, BUILDING),
            tips("Knockback off: in bridge fights, W-tap them off rather than trading damage.",
                    "Block in your bed early: wool then end stone or wood.",
                    "Fight on solid ground: pull them onto an island instead of fighting on a 1-wide bridge.",
                    "Fireballs: knock bridgers off from range.",
                    "Gear order: iron armour and a stone sword first, then knockback stick or pearls."),
            tips("On a bridge: crouch-back or block around you before trading.",
                    "Low: run to your base and use a golden apple.",
                    "They're bridging: bow or fireball them off.")),
    SKYWARS("SkyWars", "Island loot, rod and void.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, DEFENCE, TRADING, RODDING, Skill.BOW, BUILDING),
            tips("Loot fast: armour and sword first, then blocks.",
                    "Middle for gear, but don't get third-partied.",
                    "Rod and knockback: knock players into the void."),
            tips("Void behind you: strafe sideways.", "Third party coming: finish fast or leave.")),
    GENERAL("Other / any", "Any 1.8 PvP: sword fights with W-taps and block-hits.",
            set(AIM, SPACING, COMBOS, CRITS, W_TAPS, BLOCK_HITS, RESETS, DEFENCE, TRADING, FIRST_HITS, CLICKING),
            tips("W-tap every hit.", "Strafe and switch sides.", "Block-hit between hits.", "Crit only when it's free."),
            tips("Comboed: strafe out and block-hit."));

    public final String label;
    public final String about;
    public final Set<Skill> skills;
    public final String[] techniques;
    public final String[] advice;

    GameMode(String label, String about, Set<Skill> skills, String[] techniques, String[] advice) {
        this.label = label;
        this.about = about;
        this.skills = skills;
        this.techniques = techniques;
        this.advice = advice;
    }

    public boolean grades(Skill s) { return skills.contains(s); }

    public boolean usesRod() { return skills.contains(RODDING); }

    public boolean usesBow() { return skills.contains(Skill.BOW); }

    /** Bridge, Sumo and island modes, where knocking them off matters more than damage. */
    public boolean voidMode() {
        return this == SUMO || this == BRIDGE || this == SKYWARS_DUEL || this == SKYWARS || this == BEDWARS;
    }

    public static GameMode byName(String name) {
        for (GameMode m : values()) if (m.name().equalsIgnoreCase(name)) return m;
        return GENERAL;
    }

    private static Set<Skill> set(Skill first, Skill... rest) { return EnumSet.of(first, rest); }

    private static String[] tips(String... t) { return t; }
}
