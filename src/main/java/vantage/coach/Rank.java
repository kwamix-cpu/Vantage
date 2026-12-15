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
 * about 20 RR and a loss costs about 20, nudged by your hidden MMR (moved by wins, losses and streaks): when your
 * MMR is above your rank, wins give more and losses take less, and the other way round. How you played doesn't
 * change RR (Skill does that). At 100 you rank up and the rest carries over; below 0 you
 * rank down, but a loss from above 0 stops at 0 first. Only fights that end in a win or a loss count; fights with
 * no result, and free hits (you were AFK or never fought back), don't. Your first {@link #PLACEMENTS} counted
 * fights in a kit (and overall) are placements, which put you in a tier from how many of them you won.
 *
 * <p>Every fight's result and score go into a ledger (config/vantage/rank.json) that outlives the 300 kept fights,
 * so your points are saved and don't change when old fights are deleted. The ranks are the ledger played back in
 * order, so correcting a fight's result fixes its points too. Without a ledger yet, it's filled from your saved fights.
 */
public final class Rank {
    private Rank() {}

    /** Placement fights per kit (and overall) before you get a tier. */
    public static final int PLACEMENTS = 10;   // 5 before 1.3.5-beta.10
    /** The highest tier placements can put you in (HT3), like Valorant capping placements below the top. */
    public static final int PLACE_CAP = 8;   // HT3
    /** The top tier: it tops out at 100 RR. */
    private static final int TOP = 14;   // HT1 (15 tiers with mid tiers, 1.3.5-beta.11)
    private static final int MAX_ENTRIES = 20000, HISTORY = 30;

    /** One fight in the ledger. */
    static final class Entry {
        long start;
        String mode;
        int result;
        int score;
        /** A free hit: you were AFK or never fought back. Doesn't count. */
        boolean free;
        /** How close the fight was (beta.4 and beta.5 only; no longer used). */
        Integer close;
        /** Who it was against and when it ended (1.3.6-beta.1), to join a fight the tracker split in pieces. */
        String opp;
        long end;
    }

    /**
     * A fight against the same player that starts this soon after the last one ended is the same fight carried on
     * (1.3.6-beta.1). The tracker can call a fight over mid-fight: they pearl or wind-charge away, run out of sight, or a
     * chat line names them. Without this, every piece used a placement, so one long fight could finish them all.
     */
    static final long SAME_FIGHT_MS = 15000;

    private static final class SaveFile {
        int version = 2;
        /** Fights before this time don't count (a fresh start, 1.3.5-beta.7). 0 on older files. */
        long season;
        List<Entry> fights = new ArrayList<>();
    }

    /**
     * The season start: fights before it are kept in the ledger but don't count, so everyone starts from placements
     * when ranks are reset. beta.7 starts one for everyone, because ranking every old fight put good players
     * straight into HT1 with their placements hundreds of fights back.
     */
    private static long season;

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
        int mmr = MMR_START;
        /** Wins (positive) or losses (negative) in a row. */
        int streak;
        final List<Change> history = new ArrayList<>();
        private int placeWins, placeLosses;

        public boolean ranked() { return tier >= 0; }

        /** Does this rank use a hidden MMR? (Not Sword.) */
        public boolean hasMmr() { return true; }

        /** Where the rank sits on one scale: 100 per tier plus the rank points. */
        public int position() { return tier < 0 ? -1 : tier * 100 + rr; }

        /** -1, 0 or 1: is your hidden MMR clearly below, around or above your rank? */
        public int mmrLean() {
            if (tier < 0) return 0;
            int gap = mmr - position();
            return gap >= 60 ? 1 : gap <= -60 ? -1 : 0;
        }

        /** The latest change, or null. */
        public Change last() { return history.isEmpty() ? null : history.get(history.size() - 1); }

        /** Changes, oldest first (up to 30). */
        public List<Change> history() { return history; }

        /** "LT2", or "-" in placements. */
        public String tierName() { return tier < 0 ? "-" : Profile.TIERS[tier]; }

        /** "LT2 · 64 RR", "Placements 2/10", or "Unranked". */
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
    private static boolean loaded, needSave;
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
                season = s != null && s.version >= 2 ? s.season : 0;
            }
        } catch (Exception e) {
            Vantage.LOG.warn("Could not read ranks", e);
        }
        // No season yet (a new install, or a file from before beta.7): start one now, so your rank begins with
        // placements on your next fights instead of every old fight
        if (season == 0) {
            season = System.currentTimeMillis();
            Vantage.LOG.info(fresh ? "No rank file yet: ranks start with placements" : "Ranks reset: placements start now");
            needSave = true;
        }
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
        if (changed || needSave) { needSave = false; save(); }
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
            e.opp = f.opponent;
            e.end = f.start + Math.max(0, f.durationMs);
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
        if (e.opp == null && f.opponent != null && !f.opponent.isEmpty()) {
            e.opp = f.opponent;
            e.end = f.start + Math.max(0, f.durationMs);
            ch = true;
        }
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

    /** Starts a new season: every rank goes back to placements, and only fights from now on count. */
    public static void reset() {
        load();
        season = System.currentTimeMillis();
        rebuildLadders();
        save();
    }

    private static void save() {
        SaveFile s = new SaveFile();
        s.season = season;
        for (Entry e : LEDGER) {
            Entry c = new Entry();
            c.start = e.start; c.mode = e.mode; c.result = e.result; c.score = e.score; c.free = e.free; c.close = e.close; c.opp = e.opp; c.end = e.end;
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
        for (int i = 0; i < LEDGER.size(); i++) {
            Entry e = LEDGER.get(i);
            // a piece of a fight that carried on: only the last piece counts, with its result (1.3.6-beta.1)
            if (i + 1 < LEDGER.size() && carriedOn(e, LEDGER.get(i + 1))) continue;
            // only wins and losses count; fights with no result and free hits don't use a placement or move RR
            if (e.result != FightRecord.WIN && e.result != FightRecord.LOSS || e.free || e.start < season) continue;
            apply(all, e);
            CoachMode m = mode(e.mode);
            if (m != null) apply(by.computeIfAbsent(m, k -> new Ladder()), e);
        }
        overall = all;
        kits = by;
        revision++;
    }

    /** Is the next fight the same fight carried on: same player, starting within {@link #SAME_FIGHT_MS} of this one's end? */
    private static boolean carriedOn(Entry e, Entry next) {
        if (e.opp == null || e.opp.isEmpty() || e.end <= 0 || !e.opp.equalsIgnoreCase(next.opp)) return false;
        return next.start - e.end < SAME_FIGHT_MS;
    }

    private static CoachMode mode(String name) {
        if (name == null) return null;
        for (CoachMode m : CoachMode.values()) if (m.name().equals(name)) return m;
        return null;
    }

    /**
     * Points for a fight (1.3.5-beta.6), Valorant-style: a win is +20 and a loss -20, nudged by your hidden MMR
     * against your rank. When your MMR is above your rank, wins give more and losses take less (up to half), and the
     * other way round when it's below: 10..30, never under 5. How you played doesn't change RR; that's what Skill
     * is for.
     */
    static int points(int result, int mmrGap) {
        double lean = Math.max(-0.5, Math.min(0.5, mmrGap / 200.0));
        if (result == FightRecord.WIN) return (int) Math.max(5, Math.round(20 * (1 + lean)));
        if (result == FightRecord.LOSS) return -(int) Math.max(5, Math.round(20 * (1 - lean)));
        return 0;
    }

    /** Where a new MMR starts, and the MMR a 50% win rate settles at: the middle of LT3. */
    private static final int MMR_START = 650;   // the middle of LT3

    /**
     * Moves the hidden MMR by the result alone, Elo-style: a win adds more the lower your MMR is, and a loss takes
     * more the higher it is, so it settles where your win rate puts it (50% around LT3, 55% around HT3, 60% around
     * HT2, 70% HT1) instead of drifting off on a lucky run. Streaks move it a little faster (up to half again).
     */
    private static void moveMmr(Ladder l, Entry e) {
        boolean won = e.result == FightRecord.WIN;
        l.streak = won ? Math.max(1, l.streak + 1) : Math.min(-1, l.streak - 1);
        double expect = 1 / (1 + Math.pow(10, -(l.mmr - MMR_START) / 2800.0));
        double k = 60 * Math.min(1.5, 1 + (Math.abs(l.streak) - 1) * 0.1);
        l.mmr = (int) Math.round(Math.max(0, Math.min(TOP * 100 + 100, l.mmr + k * ((won ? 1 : 0) - expect))));
    }

    private static void apply(Ladder l, Entry e) {
        l.played++;
        if (e.result == FightRecord.WIN) l.wins++;
        else if (e.result == FightRecord.LOSS) l.losses++;
        int delta = 0, move = 0, placement = 0;
        if (l.tier < 0) {
            // placements: no points until they're done, then a tier from your wins and losses in them (beta.6:
            // not from how you played). Ten fights since beta.10: 8+ wins places HT3, 7 MT3, 6 LT3, 4-5 HT4,
            // 3 MT4, 2 LT4, 1 HT5, 0 MT5.
            l.placed++;
            placement = l.placed;
            if (e.result == FightRecord.WIN) l.placeWins++;
            else l.placeLosses++;
            moveMmr(l, e);
            if (l.placed >= PLACEMENTS) {
                int won = l.placeWins;
                int t = Math.max(0, Math.min(PLACE_CAP, won <= 4 ? 1 + won : won));
                l.tier = t;
                l.rr = 50;
                move = 2;
            }
        } else {
            delta = points(e.result, l.mmr - l.position());
            moveMmr(l, e);
            int was = l.rr;
            l.rr += delta;
            if (l.rr >= 100 && l.tier < TOP) {
                l.tier++;
                l.rr -= 100;
                move = 1;
            } else if (l.rr > 100) {
                l.rr = 100;                                     // HT1 tops out at 100 (beta.6)
            } else if (l.rr < 0) {
                if (l.tier == 0 || was > 0) l.rr = 0;          // a loss from above 0 stops at 0 first
                else { l.tier--; l.rr = 100 + l.rr; move = -1; }
            }
        }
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

    /** "+21 RR", "-12 RR", "±0 RR", "Placement 3/10", "Placed LT3", "Ranked up to LT2". */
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
        l.tier = 8; l.rr = 64; l.mmr = 900; l.played = 42; l.wins = 27; l.losses = 15; l.peakTier = 9; l.peakRr = 12;
        l.history.add(new Change(0, 24, 8, 64, FightRecord.WIN, 0, 0));
        return l;
    }

    /** For sorting ranks: higher is better; unranked is lowest. */
    public static int order(Ladder l) { return l.tier < 0 ? -1 : l.tier * 1000 + l.rr; }

    /** The tier index for colours: -1 while unranked. */
    public static int tierOf(CoachMode kit) { return of(kit).tier; }
}
