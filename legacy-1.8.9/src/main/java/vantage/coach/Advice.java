package vantage.coach;

/** What to work on for each skill, worded for the mode you play. */
public final class Advice {
    private Advice() {}

    public static String forSkill(Skill s, GameMode mode) {
        switch (s) {
            case AIM: return "keep your crosshair on their chest as they strafe, and click steadily rather than spamming.";
            case SPACING: return mode == GameMode.SUMO ? "wait at the edge of reach and hit as they step in." : "land your hits from about 3 blocks so they can't hit back first.";
            case COMBOS: return "W-tap after every hit and follow them with your aim to keep the combo going.";
            case CRITS: return "jump and hit on the way down when they can't hit back (after a rod or when they're comboed).";
            case W_TAPS: return "let go of W for a split second after each hit so every hit is a sprint hit.";
            case BLOCK_HITS: return "right-click with your sword between hits; blocking halves the damage you take.";
            case RESETS: return "jump the moment you're hit to take less knockback.";
            case DEFENCE: return mode.usesRod() ? "break combos early: rod them, or block-hit and strafe out." : "break combos early: jump reset and strafe out to one side.";
            case TRADING: return "stop trading hit for hit; take the first hit, then W-tap into a combo.";
            case FIRST_HITS: return "hit select: let them step in and time one hit instead of swinging early.";
            case CLICKING: return "aim for a steady 10 to 14 CPS in fights; faster than that usually costs aim.";
            case RODDING: return "rod when they're 3 to 6 blocks out, then swap to the sword and sprint-hit.";
            case BOW: return "fully charge, lead your shot, and shoot when they're running or bridging.";
            case POTTING: return "pot at 6 hearts or less, thrown down at your feet while you run with space.";
            case HEALS: return "eat with space (after a rod or a bow shot), never while they're hitting you.";
            case BUILDING: return "use blocks: wall off a rush, block in, or bridge away to heal.";
            default: return "";
        }
    }
}
