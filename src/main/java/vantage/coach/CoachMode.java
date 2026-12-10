package vantage.coach;

import vantage.config.Prefs;

/**
 * The gamemode you're being coached for. Each one switches on the reads that matter there (heals,
 * totems, pearls, mace drops...) and carries a few tips for the Coach page and the panel.
 */
public enum CoachMode {
    SWORD("Sword", 0, "Sword: reads combos, crits, resets, spacing, strafing and aim on both sides, and tells you what to do.",
            "Getting comboed: jump reset, hold S and strafe out, or flyout; don't swing back into it.",
            "Getting crit: back out with S as they jump, or hit them first in the air.",
            "They jump reset a lot: delay your hits and pick them as they land.",
            "W-tap between hits, s-tap when they rush in, strafe both ways so you're hard to track."),
    AXE("Axe", Flag.SHIELD, "Axe and shield: watch their shield and punish it.",
            "When they raise a shield, hit it with your axe to disable it.",
            "Keep your own shield up while they charge; drop it to swing.",
            "Back off after a disable is used on you: your shield is out for 5 s."),
    NETH_POT("Neth Pot", Flag.SPLASH | Flag.PEARL | Flag.GAP, "Count their pots: a player out of pots loses the long fight.",
            "Every splash you see is one fewer heal for them.",
            "Pot when you have space, not mid-combo: run, break line of sight, then splash.",
            "A pearl away means they can't escape that way again right away."),
    DIA_POT("Dia Pot", Flag.SPLASH | Flag.PEARL | Flag.GAP, "Diamond pot: armour breaks slower, so heals and pearls decide it.",
            "Count their pots and pearls; push when both are low.",
            "Pot after you've made distance, never while they're hitting you.",
            "Disengage at half health with pots left: you can reset, they can't punish."),
    CRYSTAL("Crystal", Flag.TOTEM | Flag.GAP | Flag.PEARL, "Crystal: totem pops and positioning decide fights.",
            "Count their totem pops. Pressure right after a pop, while they re-totem.",
            "Never stand in the open next to their obsidian.",
            "Watch your own armour: swap out before a piece breaks."),
    SMP("SMP", Flag.GAP | Flag.PEARL | Flag.TOTEM | Flag.SHIELD | Flag.MACE | Flag.WIND, "SMP: third parties, totems and terrain matter as much as the fight.",
            "Check who else is around before you engage.",
            "Count their gaps and totem pops.",
            "Fight near cover; never chase into unloaded or unknown terrain."),
    DIA_SMP("Dia SMP", Flag.GAP | Flag.PEARL | Flag.TOTEM | Flag.SHIELD | Flag.SPLASH, "Diamond SMP: gear is even, so resources and timing win.",
            "Track their gaps, pots and pearls.",
            "Shield up when they charge; axe their shield when they turtle.",
            "Leave a losing fight early: you keep your gear, they waste theirs."),
    MACE("Mace", Flag.MACE | Flag.WIND | Flag.GAP | Flag.PEARL | Flag.TOTEM, "Mace: the drop is the fight. Watch who's above whom.",
            "Never stand still under a player holding a mace.",
            "A wind charge often means a smash is coming.",
            "Get height first: the higher player controls the fight."),
    SPEAR_MACE("Spear Mace", Flag.MACE | Flag.WIND | Flag.SPEAR | Flag.GAP | Flag.PEARL | Flag.TOTEM, "Spear and mace: watch range and height together.",
            "Their spear out-reaches your sword: close in fast or stay out of its line.",
            "Never stand still under a player holding a mace.",
            "A wind charge often means a smash is coming."),
    UHC("UHC", Flag.GAP | Flag.PEARL | Flag.SHIELD, "UHC: no natural regen, so every heart and golden apple counts.",
            "Count their golden apples and heads.",
            "Don't trade when you're lower; rod or bow them and reset.",
            "Mind lava and water buckets, and third players at the edges of the border."),
    BEDWARS("Bedwars / Skywars", Flag.GAP | Flag.PEARL, "Bridging modes: the void is the biggest killer.",
            "Never fight on a one-block bridge if you can avoid it.",
            "Watch for players crossing to you and third parties from other islands.",
            "Take fights on your island, near blocks you can place.");

    /** What a mode cares about. */
    public static final class Flag {
        public static final int GAP = 1, DRINK = 2, SPLASH = 4, PEARL = 8, TOTEM = 16, SHIELD = 32, MACE = 64, WIND = 128, SPEAR = 256;
        private Flag() {}
    }

    public final String label, summary;
    public final String[] tips;
    public final int flags;

    CoachMode(String label, int flags, String summary, String... tips) {
        this.label = label;
        this.flags = flags | (flags & Flag.GAP) / Flag.GAP * Flag.DRINK;  // gapple modes also count drunk potions
        this.summary = summary;
        this.tips = tips;
    }

    public boolean has(int flag) { return (flags & flag) != 0; }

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
