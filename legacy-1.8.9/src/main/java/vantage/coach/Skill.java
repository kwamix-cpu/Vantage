package vantage.coach;

/**
 * The parts of your game Vantage grades on 1.8.9. Each Hypixel mode grades the ones that matter in it
 * (see {@link GameMode#skills}). Every skill scores 0-100 per fight from what the fight tracker saw.
 */
public enum Skill {
    AIM("Aim", "Hits that land compared with swings at them while they're in reach (swings into their hit delay don't count)."),
    SPACING("Spacing", "How far your hits land (around 3 blocks is best) and how rarely they get the first hit in."),
    COMBOS("Combos", "Your longest run of hits before they hit back, and how many of your hits are part of a 3+ hit combo."),
    CRITS("Crits", "How many of your hits are falling crits."),
    W_TAPS("W-taps", "How many of your hits are sprint hits, with a sprint reset (W-tap or S-tap) since your last hit."),
    BLOCK_HITS("Block-hits", "How often you block with your sword between hits to halve the damage you take."),
    RESETS("Jump resets", "How often you jump right as you're hit to take less knockback."),
    DEFENCE("Defence", "Not getting comboed: the longest run of hits they land on you, and health lost per fight."),
    TRADING("Trading", "Hits you land compared with hits you take."),
    FIRST_HITS("First hits", "How often you land the first hit of an exchange."),
    CLICKING("Clicking", "A steady click speed in fights: fast enough to keep hits coming, not so wild you lose aim."),
    RODDING("Rodding", "Fishing rod hits that land and lead into a sword hit."),
    BOW("Bow", "Arrows that hit compared with arrows shot."),
    POTTING("Potting", "Healing pots that land on you, without wasting them at high health."),
    HEALS("Healing", "Eating golden apples and heads with space, not while being hit, and not at full health."),
    BUILDING("Building", "Blocks you place in fights to cut off, block in or bridge away.");

    public final String label;
    public final String help;

    Skill(String label, String help) {
        this.label = label;
        this.help = help;
    }
}
