package vantage.data;

/** A player you have fought, with your tag and note for them. */
public final class Opponent {
    public static final String[] TAGS = {"None", "Friend", "Rival", "Sus"};
    public static final int[] TAG_COLORS = {0xFF6B7280, 0xFF3DDC84, 0xFFFFC53D, 0xFFFF5A5F};

    public String uuid = "";
    public String name = "";
    public int tag;
    public String note = "";
    public int fights;
    public int hitsDealt;
    public double damageTaken;
    public long firstSeen;
    public long lastSeen;

    public String tagName() { return TAGS[Math.max(0, Math.min(TAGS.length - 1, tag))]; }

    public int tagColor() { return TAG_COLORS[Math.max(0, Math.min(TAGS.length - 1, tag))]; }

    public void cycleTag() { tag = (tag + 1) % TAGS.length; }
}
