package vantage.combat;

import vantage.config.Prefs;

/**
 * Seven hit tiers, best first. Tier order, default colours, labels and default sounds follow
 * KWAMSTER 1.1.0 (MIT, builtdoor). The order is stored in saved fights and settings: never reorder.
 */
public enum HitQuality {
    THREE_BLOCK_CRIT(0xFFFFD43B, "3-BLOCK CRIT", "\u00a7e", 1, 1.2f),
    THREE_BLOCK_SPRINT(0xFF3DDC97, "3-BLOCK SPRINT", "\u00a7a", 2, 1.5f),
    THREE_BLOCK(0xFFB794F6, "3-BLOCK", "\u00a7d", 3, 1.4f),
    CRIT(0xFFFF922B, "CRIT", "\u00a76", 4, 1.2f),
    SPRINT(0xFF4DABF7, "SPRINT", "\u00a7b", 5, 1.0f),
    NORMAL(0xFFE9ECEF, "HIT", "\u00a7f", 0, 1.0f),
    WEAK(0xFF868E96, "WEAK", "\u00a77", 0, 0.6f);

    public final int defaultColor;
    public final String label;
    public final String chatColor;
    public final int defaultSound;
    public final float pitch;

    HitQuality(int defaultColor, String label, String chatColor, int defaultSound, float pitch) {
        this.defaultColor = defaultColor;
        this.label = label;
        this.chatColor = chatColor;
        this.defaultSound = defaultSound;
        this.pitch = pitch;
    }

    /** The colour the user picked for this tier. */
    public int color() { return Prefs.Tiers.COLOR[ordinal()].argb(); }

    public int sound() { return Prefs.Tiers.SOUND[ordinal()].i(); }

    public boolean threeBlock() { return ordinal() <= 2; }
    public boolean crit() { return this == CRIT || this == THREE_BLOCK_CRIT; }
    public boolean sprint() { return this == SPRINT || this == THREE_BLOCK_SPRINT; }

    public static int[] defaultSounds() {
        HitQuality[] v = values();
        int[] r = new int[v.length];
        for (int i = 0; i < v.length; i++) r[i] = v[i].defaultSound;
        return r;
    }

    public static int[] defaultColors() {
        HitQuality[] v = values();
        int[] r = new int[v.length];
        for (int i = 0; i < v.length; i++) r[i] = v[i].defaultColor;
        return r;
    }

    public static HitQuality byCode(int c) {
        HitQuality[] v = values();
        return c >= 0 && c < v.length ? v[c] : NORMAL;
    }

    public static HitQuality grade(boolean charged, boolean crit, boolean sprint, double reach, double threeBlockReach) {
        if (!charged) return WEAK;
        boolean three = reach >= threeBlockReach - 1e-6;
        if (crit) return three ? THREE_BLOCK_CRIT : CRIT;
        if (sprint) return three ? THREE_BLOCK_SPRINT : SPRINT;
        return three ? THREE_BLOCK : NORMAL;
    }
}
