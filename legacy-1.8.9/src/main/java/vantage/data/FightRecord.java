package vantage.data;

import java.util.LinkedHashMap;
import java.util.Map;

/** One fight, as the tracker saw it. Saved as JSON; field names are part of the file format. */
public final class FightRecord {
    public int version = 1;
    public long time;
    public String mode;
    public String opponent = "?";
    public String server = "";
    public long durationMs;
    public String result = "UNKNOWN";   // WIN, LOSS, UNKNOWN

    public int landed, taken;
    public int attacksInRange, iframeSwings, missedSwings, clicks;
    public int bestCombo, longestTaken, comboHits;
    public int crits, sprintHits, wTapHits, blockHits;
    public int resets;
    public int exchanges, firstHits;
    public double reachSum;
    public int reachCount;
    public double maxReach;
    public float healthLost;
    public int rodThrows, rodHits, rodFollowUps;
    public int arrowsShot, arrowsHit;
    public int potsThrown, potsLanded, potsWasted;
    public int heals, badHeals;
    public int blocksPlaced;
    public double avgCps;
    public float endHealth, oppEndHealth = -1;

    /** Skill scores 0-100 by {@link vantage.coach.Skill} name; skills without enough data are left out. */
    public Map<String, Integer> skills = new LinkedHashMap<String, Integer>();

    public double avgReach() { return reachCount == 0 ? 0 : reachSum / reachCount; }

    public double accuracy() {
        double d = attacksInRange + missedSwings * 0.5;
        return d <= 0 ? 0 : Math.min(1, landed / d);
    }
}
