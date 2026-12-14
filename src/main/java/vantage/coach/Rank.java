package vantage.coach;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import vantage.Vantage;
import vantage.config.Settings;
import vantage.data.FightRecord;
import vantage.data.Io;
import vantage.data.Store;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ranked tiers that work like Valorant's (1.3.5): each tier (LT5 to HT1) has 0-100 rank points (RR). A win gains
 * about 10-30 RR and a loss costs about 4-18 (20 at most), depending on how well you played that fight for your rank (its fight
 * score against the score your tier stands for) and on your hidden MMR: when your MMR is above your rank, wins give
 * more and losses take less, and the other way round. At 100 you rank up and the rest carries over; below 0 you
 * rank down, but a loss from above 0 stops at 0 first. Only fights that end in a win or a loss count; fights with
 * no result, and free hits (you were AFK or never fought back), don't. Your first {@link #PLACEMENTS} counted
 * fights in a kit (and overall) are placements, which put you in a tier from how you played them.
 *
 * <p>Every fight's result and score go into a ledger (config/vantage/rank.json) that outlives the 300 kept fights,
 * so your points are saved and don't change when old fights are deleted. The ranks are the ledger played back in
 * order, so correcting a fight's result fixes its points too. Without a ledger yet, it's filled from your saved fights.
 */
public final class Rank {
    private Rank() {}

    /** Placement fights per kit (and overall) before you get a tier. */
    public static final int PLACEMENTS = 5;
    /** The highest tier placements can put you in (HT3), like Valorant capping placements below the top. */
    public static final int PLACE_CAP = 5;
    /** The top tier: its points go past 100. */
    private static final int TOP = 9;
    private static final int MAX_ENTRIES = 20000, HISTORY = 30;

    /** One fight in the ledger. */
    static final class Entry {
        long start;
        String mode;
        int result;
        int score;
        /** A free hit: you were AFK or never fought back. Doesn't count. */
        boolean free;
        /** How close the fight was, 0-100 (your share of hits, damage and pops), or -1; null on older ledgers. */
        Integer close;
    }

    private static final class SaveFile {
        int version = 1;
        List<Entry> fights = new ArrayList<>();
    }

    /** One rank change, for the history bars. */
    public static final class Change {
        public final long start;
        public final int delta, tier, rr, result;
        /** 1 ranked up, -1 ranked down, 2 placed, 0 neither. */
        public final int move;
        /** Placement number (1..5) while in placements, else 0. */
        public final int placement;

        Change(long start, int delta, int tier, int rr, int result, int move, int placement) {
            this.start = start; this.delta = delta; this.tier = tier; this.rr = rr; this.result = result;
            this.move = move; this.placement = placement;
        }
    }

    /** A rank: one kit's, or overall. */
    public static final class Ladder {
        /** 0 (LT5) to 9 (HT1), or -1 while in placements. */
        public int tier = -1;
        /** Rank points in the tier: 0-100 (more at HT1). */
        public int rr;
        /** Fights counted. */
        public int played, wins, losses;
        /** Placement fights played so far. */
        public int placed;
        public int peakTier = -1, peakRr;
        /** Hidden MMR, on the same scale as {@link #position()} (100 per tier). */
        int mmr;
        /** False for Sword (1.3.5-beta.5): its RR comes from the result and how you played only. */
        boolean mmrOn = true;
        /** Your usual fight score here (a running average), or -1 before the first scored fight. */
        double usual = -1;
        final List<Change> history = new ArrayList<>();
        private int placeSum, placeWins, placeLosses;

        public boolean ranked() { return tier >= 0; }

        /** Does this rank use a hidden MMR? (Not Sword.) */
        public boolean hasMmr() { return mmrOn; }

        /** Where the rank sits on one scale: 100 per tier plus the rank points. */
        public int position() { return tier < 0 ? -1 : tier * 100 + rr; }

        /** -1, 0 or 1: is your hidden MMR clearly below, around or above your rank? */
        public int mmrLean() {
            if (tier < 0 || !mmrOn) return 0;
            int gap = mmr - position();
            return gap >= 60 ? 1 : gap <= -60 ? -1 : 0;
        }

        /** The latest change, or null. */
        public Change last() { return history.isEmpty() ? null : history.get(history.size() - 1); }

        /** Changes, oldest first (up to 30). */
        public List<Change> history() { return history; }

        /** "LT2", or "-" in placements. */
        public String tierName() { return tier < 0 ? "-" : Profile.TIERS[tier]; }

        /** "LT2 · 64 RR", "Placements 2/5", or "Unranked". */
        public String label() {
            if (tier >= 0) return tierName() + " · " + rr + " RR";
            return placed == 0 ? "Unranked" : "Placements " + placed + "/" + PLACEMENTS;
        }

        /** "Peak HT3 80 RR", or "" while unranked. */
        public String peak() { return peakTier < 0 ? "" : "Peak " + Profile.TIERS[peakTier] + " " + peakRr + " RR"; }
    }

    // ------------------------------------------------------------------ the ledger

    private static final Gson GSON = new GsonBuilder().create();
    private static final List<Entry> LEDGER = new ArrayList<>();
    private static final Map<Long, Entry> BY_START = new HashMap<>();
    private static boolean loaded;
    private static int syncedRev = Integer.MIN_VALUE;
    private static long syncedAt;
    private static Ladder overall = new Ladder();
    private static Map<CoachMode, Ladder> kits = new EnumMap<>(CoachMode.class);
    private static int revision;

    /** Bumps whenever a rank changes, so screens know to redraw. */
    public static int revision() { sync(); return revision; }

    private static Path file() { return Settings.dir().resolve("rank.json"); }

    private static void load() {
        if (loaded) return;
        loaded = true;
        boolean fresh = true;
        try {
            Path f = file();
            if (Files.exists(f)) {
                SaveFile s = GSON.fromJson(Files.readString(f), SaveFile.class);
                if (s != null && s.fights != null) {
                    for (Entry e : s.fights) if (e != null && !BY_START.containsKey(e.start)) { LEDGER.add(e); BY_START.put(e.start, e); }
                    fresh = false;
                }
            }
        } catch (Exception e) {
            Vantage.LOG.warn("Could not read ranks", e);
        }
        // No ledger yet: the first sync fills it from every saved fight, so your rank starts where your fights put you
        if (fresh) Vantage.LOG.info("No rank file yet: ranking your saved fights");
    }

    /**
     * Brings the ledger up to date with the saved fights: new fights are added, and fights whose result or kit was
     * corrected are updated. Cheap when nothing changed; at most a scan a second otherwise.
     */
    private static void sync() {
        load();
        int rev = Store.fightsRevision();
        long now = System.currentTimeMillis();
        if (rev == syncedRev && now - syncedAt < 1000) return;
        syncedRev = rev;
        syncedAt = now;
        boolean changed = false;
        for (FightRecord f : Store.fights()) changed |= put(f);
        if (changed || revision == 0) rebuildLadders();
        if (changed) save();
    }

    /** Adds or updates one fight's entry; true if anything changed. */
    private static boolean put(FightRecord f) {
        if (f == null || f.start <= 0) return false;
        Entry e = BY_START.get(f.start);
        if (e == null) {
            e = new Entry();
            e.start = f.start;
            e.mode = f.mode;
            e.result = f.result;
            e.score = safeScore(f);
            e.free = Profile.freeHit(f);
            e.close = closeness(f);
            BY_START.put(e.start, e);
            // keep the ledger in time order (fights almost always arrive newest last)
            int i = LEDGER.size();
            while (i > 0 && LEDGER.get(i - 1).start > e.start) i--;
            LEDGER.add(i, e);
            while (LEDGER.size() > MAX_ENTRIES) BY_START.remove(LEDGER.remove(0).start);
            return true;
        }
        boolean ch = false;
        if (e.result != f.result) { e.result = f.result; ch = true; }
        if (f.mode != null && !f.mode.equals(e.mode)) { e.mode = f.mode; ch = true; }
        boolean free = Profile.freeHit(f);
        if (free != e.free) { e.free = free; ch = true; }
        if (e.close == null) { e.close = closeness(f); ch = true; }
        return ch;
    }

    private static int safeScore(FightRecord f) {
        try {
            return Profile.fightScore(f);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Ranks a fight that just ended (before it's saved), so the after-fight line can show its points. */
    public static void record(FightRecord f) {
        load();
        if (put(f)) { rebuildLadders(); save(); }
    }

    /** Throws away the saved points and ranks your saved fights again from scratch (placements first). */
    public static void reset() {
        load();
        LEDGER.clear();
        BY_START.clear();
        for (FightRecord f : Store.fights()) put(f);
        rebuildLadders();
        save();
    }

    private static void save() {
        SaveFile s = new SaveFile();
        for (Entry e : LEDGER) {
            Entry c = new Entry();
            c.start = e.start; c.mode = e.mode; c.result = e.result; c.score = e.score; c.free = e.free; c.close = e.close;
            s.fights.add(c);
        }
        Io.run(() -> {
            try {
                Path f = file();
                Files.createDirectories(f.getParent());
                Path tmp = f.resolveSibling("rank.json.tmp");
                Files.writeString(tmp, GSON.toJson(s));
                Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                Vantage.LOG.warn("Could not save ranks", e);
            }
        });
    }

    // ------------------------------------------------------------------ playing the ledger back

    private static void rebuildLadders() {
        Ladder all = new Ladder();
        Map<CoachMode, Ladder> by = new EnumMap<>(CoachMode.class);
        for (Entry e : LEDGER) {
            // only wins and losses count; fights with no result and free hits don't use a placement or move RR
            if (e.result != FightRecord.WIN && e.result != FightRecord.LOSS || e.free) continue;
            apply(all, e);
            CoachMode m = mode(e.mode);
            if (m != null) apply(by.computeIfAbsent(m, k -> {
                Ladder l = new Ladder();
                l.mmrOn = k != CoachMode.SWORD;   // no hidden MMR for Sword
                return l;
            }), e);
        }
        overall = all;
        kits = by;
        revision++;
    }

    private static CoachMode mode(String name) {
        if (name == null) return null;
        for (CoachMode m : CoachMode.values()) if (m.name().equals(name)) return m;
        return null;
    }

    /** The fight score a tier stands for: the middle of its band (97 for HT1). */
    static int expected(int tier) {
        int lo = Profile.TIER_MIN[tier], hi = tier >= TOP ? 100 : Profile.TIER_MIN[tier + 1];
        return (lo + hi) / 2;
    }

    /**
     * How close a fight was, 0-100: your share of the hits, of the damage (when it was worked out) and of the totem
     * pops. A 50/50 trade is 50. -1 when there's too little to go on.
     */
    static int closeness(FightRecord f) {
        double sum = 0;
        int n = 0;
        if (f.hitsDealt + f.taken >= 3) { sum += f.hitsDealt / (double) (f.hitsDealt + f.taken); n++; }
        if (f.dmgHits >= 3 && f.damageDealt + f.damageTaken > 0) { sum += f.damageDealt / (f.damageDealt + f.damageTaken); n++; }
        if (f.popsDealt + f.popsTaken > 0) { sum += f.popsDealt / (double) (f.popsDealt + f.popsTaken); n++; }
        return n == 0 ? -1 : (int) Math.round(sum / n * 100);
    }

    /**
     * How well a fight went for your rank, 0..1 (1.3.5-beta.4): half from its skill score against a bar between the
     * score your tier stands for and your own usual score (0 to 1 over 30 points either side), half from how close the fight was (a
     * 50/50 trade is 0.5). Before beta.4 it was the score alone over 20 points either side, which put most losses
     * at 0, so every loss cost the same.
     */
    static double performance(int score, int close, int tier, double usual) {
        // the bar: halfway between what your tier stands for and your own usual fight score, since one fight's
        // score runs lower than your overall skill score
        double bar = usual < 0 ? expected(tier) : (expected(tier) + usual) / 2;
        double s = score < 0 ? -1 : Math.max(0, Math.min(1, (score - bar + 30) / 60.0));
        double c = close < 0 ? -1 : Math.max(0, Math.min(1, (close - 20) / 60.0));
        if (s < 0 && c < 0) return 0.5;
        if (s < 0) return c;
        if (c < 0) return s;
        return (s + c) / 2;
    }

    /**
     * Points for a fight. A win gives +10..+30 from how you played, scaled by your hidden MMR against your rank (half
     * as much up to half more): 5..45. A loss takes -4..-18 from how you played (softened in 1.3.5-beta.3), and the
     * MMR can take up to half off when it's above your rank (a low MMR doesn't add to it since beta.4): 2..18.
     */
    static int points(int result, double perf, int mmrGap) {
        double lean = Math.max(-0.5, Math.min(0.5, mmrGap / 200.0));
        if (result == FightRecord.WIN) return (int) Math.max(5, Math.min(45, Math.round((10 + 20 * perf) * (1 + lean))));
        if (result == FightRecord.LOSS) {
            double base = 4 + 14 * (1 - perf);
            // beta.4: a low MMR no longer makes losses bigger; a high one still softens them
            return -(int) Math.max(2, Math.min(18, Math.round(base * (1 - Math.max(0, lean)))));
        }
        return 0;
    }

    /** Where one fight's score alone would put you, on the 100-per-tier scale. */
    static int scorePosition(int score) {
        int t = Profile.tierIndex(Math.max(0, score));
        int lo = Profile.TIER_MIN[t], hi = t >= TOP ? 100 : Profile.TIER_MIN[t + 1];
        return t * 100 + (int) Math.round(Math.max(0, Math.min(99, (score - lo) * 100.0 / Math.max(1, hi - lo))));
    }

    /** Moves the hidden MMR: toward where the fight's score puts you, plus a step for winning or losing. */
    private static void moveMmr(Ladder l, Entry e) {
        int target = e.score < 0 ? l.mmr : scorePosition(e.score);
        // the result step shrinks for a close loss (or a one-sided win), so the MMR follows how you played too
        double p = performance(e.score, e.close == null ? -1 : e.close, Math.max(0, l.tier), l.usual);
        double step = (target - l.mmr) * 0.15 + (e.result == FightRecord.WIN ? 8 + 8 * p : -8 - 8 * (1 - p));
        l.mmr = (int) Math.round(Math.max(0, Math.min(TOP * 100 + 300, l.mmr + step)));
    }

    private static void apply(Ladder l, Entry e) {
        l.played++;
        if (e.result == FightRecord.WIN) l.wins++;
        else if (e.result == FightRecord.LOSS) l.losses++;
        int delta = 0, move = 0, placement = 0;
        if (l.tier < 0) {
            // placements: no points until they're done, then a tier from how you played them
            l.placed++;
            placement = l.placed;
            l.placeSum += e.score < 0 ? 45 : e.score;
            if (e.result == FightRecord.WIN) l.placeWins++;
            else if (e.result == FightRecord.LOSS) l.placeLosses++;
            if (l.placed >= PLACEMENTS) {
                double avg = l.placeSum / (double) l.placed;
                int t = Profile.tierIndex((int) Math.round(avg));
                if (l.placeWins >= 4) t++;
                else if (l.placeLosses >= 4) t--;
                t = Math.max(0, Math.min(PLACE_CAP, t));
                int lo = Profile.TIER_MIN[t], hi = Profile.TIER_MIN[t + 1];
                int rr = (int) Math.round((avg - lo) * 100.0 / (hi - lo));
                l.tier = t;
                l.rr = Math.max(0, Math.min(90, rr));
                // the MMR starts where your placement fights put you, before the cap and win/loss nudge
                l.mmr = scorePosition((int) Math.round(avg)) + (l.placeWins - l.placeLosses) * 15;
                move = 2;
            }
        } else {
            delta = points(e.result, performance(e.score, e.close == null ? -1 : e.close, l.tier, l.usual), l.mmrOn ? l.mmr - l.position() : 0);
            moveMmr(l, e);
            int was = l.rr;
            l.rr += delta;
            if (l.rr >= 100 && l.tier < TOP) {
                l.tier++;
                l.rr -= 100;
                move = 1;
            } else if (l.rr < 0) {
                if (l.tier == 0 || was > 0) l.rr = 0;          // a loss from above 0 stops at 0 first
                else { l.tier--; l.rr = 100 + l.rr; move = -1; }
            }
        }
        if (e.score >= 0) l.usual = l.usual < 0 ? e.score : l.usual * 0.9 + e.score * 0.1;
        if (l.tier > l.peakTier || l.tier == l.peakTier && l.rr > l.peakRr) { l.peakTier = l.tier; l.peakRr = l.rr; }
        l.history.add(new Change(e.start, delta, l.tier, l.rr, e.result, move, placement));
        if (l.history.size() > HISTORY) l.history.remove(0);
    }

    // ------------------------------------------------------------------ reading

    /** A kit's rank (null = overall). Never null. */
    public static Ladder of(CoachMode kit) {
        sync();
        if (kit == null) return overall;
        Ladder l = kits.get(kit);
        return l != null ? l : new Ladder();
    }

    /** What a fight did to a rank (null = overall), or null if it isn't in its history any more. */
    public static Change changeFor(long start, CoachMode kit) {
        Ladder l = of(kit);
        for (int i = l.history.size() - 1; i >= 0; i--) if (l.history.get(i).start == start) return l.history.get(i);
        return null;
    }

    /** "+21 RR", "-12 RR", "±0 RR", "Placement 3/5", "Placed LT3", "Ranked up to LT2". */
    public static String changeText(Change c) {
        if (c == null) return "";
        if (c.move == 2) return "Placed " + Profile.TIERS[c.tier];
        if (c.placement > 0) return "Placement " + c.placement + "/" + PLACEMENTS;
        String d = signed(c.delta) + " RR";
        if (c.move == 1) return d + ", ranked up to " + Profile.TIERS[c.tier];
        if (c.move == -1) return d + ", ranked down to " + Profile.TIERS[c.tier];
        return d;
    }

    /** "+21", "-12" or "±0". */
    public static String signed(int d) { return d > 0 ? "+" + d : d < 0 ? String.valueOf(d) : "±0"; }

    /** "Sword HT3 · 64 RR (+21)", for the chat line after a fight. */
    public static String line(String name, CoachMode kit, long start) {
        Ladder l = of(kit);
        Change c = changeFor(start, kit);
        String ch = changeText(c);
        if (!l.ranked()) return name + " " + l.label();
        return name + " " + l.label() + (ch.isEmpty() || c.placement > 0 && c.move != 2 ? "" : " (" + ch + ")");
    }

    /** A made-up rank for HUD previews. */
    public static Ladder sample() {
        Ladder l = new Ladder();
        l.tier = 5; l.rr = 64; l.mmr = 560; l.played = 42; l.wins = 27; l.losses = 15; l.peakTier = 6; l.peakRr = 12;
        l.history.add(new Change(0, 21, 5, 64, FightRecord.WIN, 0, 0));
        return l;
    }

    /** For sorting ranks: higher is better; unranked is lowest. */
    public static int order(Ladder l) { return l.tier < 0 ? -1 : l.tier * 1000 + l.rr; }

    /** The tier index for colours: -1 while unranked. */
    public static int tierOf(CoachMode kit) { return of(kit).tier; }
}
