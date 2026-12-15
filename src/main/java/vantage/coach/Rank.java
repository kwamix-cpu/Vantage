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
 * Ranked tiers (1.3.6-beta.3, after the ranked rules KwamiX sent): each tier (LT5 to HT1) has rank rating (RR).
 * A win gains about 15 RR and a loss costs about 17, nudged by your hidden MMR (moved by wins, losses and streaks).
 * How you played doesn't change RR (Skill does that). Only fights that end in a win or a loss count; fights with no
 * result and free hits don't. Your first {@link #PLACEMENTS} counted fights in a kit (and overall) are placements.
 *
 * <ul>
 * <li>Up to MT3 a tier is 0-100 RR. At 100 a promotion series starts: win 3 before you lose 3 to go up a tier. RR still
 * moves in it (capped at 100), so a lost series leaves you below 100 to climb back.</li>
 * <li>From HT3 up you need more RR to qualify ({@link #target}), then a two-phase promotion of 4 points each. Phase 1:
 * a win is 2 points (1 if your MMR is below your tier) and your first loss ends it. Phase 2: a win is 2 points if your
 * MMR is up at the next tier, else 1; a loss costs a point and your second loss ends it. Failing halves your RR.</li>
 * <li>Below 0 RR is the demotion zone. At -25 you defend your tier: win 2 before you lose 2, or drop a tier. At -100
 * you drop at once.</li>
 * <li>Tier 2 (LT2, MT2, HT2) has a shield, given each time you enter the tier: a loss at 0 RR or below breaks it
 * instead of dropping you. Without one, you drop. Tier 1 doesn't drop from losses.</li>
 * <li>In Tier 2 and Tier 1, three days below 0 RR drops you a tier, even without playing.</li>
 * <li>MT1 comes from an 8-fight candidacy at LT1's target, each against a different player, still at the target
 * after the last, and taken only on a win (1.3.6-beta.11: a loss never promotes). HT1 is a two-phase promotion from MT1.</li>
 * </ul>
 *
 * <p>The tier rules on real servers look at your opponents' tiers. Vantage only sees your own fights, so it uses your
 * hidden MMR in their place: "beat a player at your tier" is a win while your MMR is at your tier.
 *
 * <p>Every fight's result goes into a ledger (config/vantage/rank.json) that outlives the 300 kept fights. The ranks
 * are the ledger played back in order, so correcting a fight's result fixes its points too.
 */
public final class Rank {
    private Rank() {}

    /** Placement fights per kit (and overall) before you get a tier. */
    public static final int PLACEMENTS = 10;   // 5 before 1.3.5-beta.10
    /** The highest tier placements can put you in (HT3), like Valorant capping placements below the top. */
    public static final int PLACE_CAP = 7;   // MT3 since 1.3.6-beta.3 (HT3 before)
    /** The first tier with two-phase promotions (HT3), Tier 2 (LT2..HT2), Tier 1 (LT1..HT1) and MT1. */
    public static final int HIGH = 8, T2 = 9, T1 = 12, MT1 = 13;
    /** Promotion series and demotion defence lengths, and the high-tier phase goal. */
    static final int SERIES = 3, DEFEND = 2, PHASE_POINTS = 4, CANDIDACY = 8;
    /** The demotion zone: defend at -25, drop at -100. */
    static final int DEFEND_AT = -25, DROP_AT = -100;
    /** Three days below 0 in Tier 2 or Tier 1 drops a tier. */
    static final long BELOW_MS = 3L * 24 * 3600 * 1000;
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
        /** Ended by a teleport or vanish alone (1.3.6-beta.5); null on older entries. Only these can be joined. */
        Boolean weak;
        /**
         * The rules version this fight is ranked under (1.3.6-beta.14); null on older entries, see {@link #rules}.
         * Ranks are the ledger played back, so without this a rules change re-ranked every old fight too.
         */
        Integer rules;
    }

    /**
     * The current rules version (1.3.6-beta.14). From 13: winning a promotion series always promotes, and a fight is
     * never joined to the next one, so a counted result can't be taken back by a later fight.
     */
    static final int RULES = 13;
    /** Fights before this (2026-12-15 14:00 UTC, when beta.13 came out) with no rules version keep the old rules. */
    static final long RULES_13_FROM = 1797343200000L;

    /** The rules a fight is ranked under: its own version, or by when it was played for older entries. */
    static int rules(Entry e) {
        if (e.rules != null) return e.rules;
        return e.start >= RULES_13_FROM ? 13 : 12;
    }

    /**
     * A fight against the same player that starts this soon after the last one ended is the same fight carried on
     * (1.3.6-beta.1). The tracker can call a fight over mid-fight: they pearl or wind-charge away, run out of sight, or a
     * chat line names them. Without this, every piece used a placement, so one long fight could finish them all.
     * 1.3.6-beta.10: 5 seconds, down from 15. A quick rematch on a duels server (the win ends on a teleport, then the
     * next round starts a few seconds later) was joined to the round before, which threw that win away: a win then
     * looked like it didn't count, because the next fight took the earlier one's place.
     */
    static final long SAME_FIGHT_MS = 5000;

    private static final class SaveFile {
        int version = 3;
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
        /** Placement number (1..10) while in placements, else 0. */
        public final int placement;
        /** What else happened: "Promotion series 2-1", "Shield broke", "" (1.3.6-beta.3). */
        public final String note;

        Change(long start, int delta, int tier, int rr, int result, int move, int placement) {
            this(start, delta, tier, rr, result, move, placement, "");
        }

        Change(long start, int delta, int tier, int rr, int result, int move, int placement, String note) {
            this.start = start; this.delta = delta; this.tier = tier; this.rr = rr; this.result = result;
            this.move = move; this.placement = placement; this.note = note == null ? "" : note;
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
        /** Promotion series (up to MT3): wins and losses in it; -1 wins when not in one. */
        int seriesW = -1, seriesL;
        /** Two-phase promotion (HT3 up): 0 none, 1 or 2; points and losses in the phase. */
        int phase, phasePts, phaseLosses;
        /** MT1 candidacy: fights played in it (-1 none) and the players faced. */
        int candidacy = -1;
        final java.util.Set<String> candidates = new java.util.HashSet<>();
        /** Demotion defence: wins and losses in it; -1 wins when not defending. */
        int defendW = -1, defendL;
        /** Tier 2 shield. */
        boolean shield;
        /** When RR went below 0 in Tier 2 or Tier 1 (0 = not below). */
        long belowSince;

        public boolean ranked() { return tier >= 0; }

        /** Does this rank use a hidden MMR? (Not Sword.) */
        public boolean hasMmr() { return true; }

        /** Where the rank sits on one scale: 100 per tier plus how far through the tier's RR you are. */
        public int position() {
            if (tier < 0) return -1;
            return tier * 100 + Math.max(-100, Math.min(100, rr * 100 / Rank.target(tier)));
        }

        /** The RR to qualify for the next tier: 100 up to MT3, more from HT3 up (HT1 has no next tier; its bar uses 450). */
        public int target() { return tier < 0 ? 100 : Rank.target(tier); }

        /** How full the tier's bar is, 0..100 (negative RR shows empty). */
        public int fill() { return tier < 0 ? placed * 100 / PLACEMENTS : Math.max(0, Math.min(100, rr * 100 / Rank.target(tier))); }

        /** "64 RR", "214/250 RR" from HT3 up, or "" in placements. */
        public String trText() {
            if (tier < 0) return "";
            return tier >= HIGH && tier < TOP ? rr + "/" + Rank.target(tier) + " RR" : rr + " RR";
        }

        /** Shield in Tier 2? */
        public boolean shield() { return shield && tier >= T2 && tier < T1; }

        /**
         * What's going on with the rank right now: "Promotion series 2-1 (win 3 before losing 3)", "Phase 1: 2/4
         * points", "Demotion zone", "Defending your tier 1-0", "MT1 candidate 3/8", or "".
         */
        public String status() {
            if (tier < 0) return "";
            if (seriesW >= 0) return "Promotion series " + seriesW + "-" + seriesL + " (win " + SERIES + " before losing " + SERIES + ")";
            if (phase > 0) return "Promotion phase " + phase + ": " + phasePts + "/" + PHASE_POINTS + " points"
                    + (phase == 2 ? ", " + phaseLosses + "/2 losses" : ", first loss ends it");
            if (candidacy >= 0) return "MT1 candidate " + candidacy + "/" + CANDIDACY + " (each fight a different player)";
            if (defendW >= 0) return "Defending your tier " + defendW + "-" + defendL + " (win " + DEFEND + " before losing " + DEFEND + ")";
            if (rr < 0 && tier >= T1) return "Below 0 RR: 3 days here drops a tier";
            if (rr < 0 && tier >= T2) return shield() ? "Below 0 RR: your shield takes the next loss" : "Below 0 RR, no shield: a loss drops a tier";
            if (rr < 0) return "Demotion zone: at " + DEFEND_AT + " RR you defend your tier";
            if (tier >= T2 && tier < T1) return shield() ? "Shield up" : "No shield";
            return "";
        }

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

        /** "LT2 · 64 RR", "HT3 · 214/250 RR", "Placements 2/10", or "Unranked". */
        public String label() {
            if (tier >= 0) return tierName() + " · " + trText();
            return placed == 0 ? "Unranked" : "Placements " + placed + "/" + PLACEMENTS;
        }

        /** "Peak HT3 80 RR", or "" while unranked. */
        public String peak() { return peakTier < 0 ? "" : "Peak " + Profile.TIERS[peakTier] + " " + peakRr + " RR"; }
    }

    /** The RR to qualify for the tier above: 100 up to MT3, then 150 at HT3 rising 50 a tier (HT1 has none). */
    public static int target(int tier) {
        if (tier < HIGH) return 100;
        return 100 + 50 * (Math.min(tier, TOP) - HIGH + 1);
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
                // 1.3.6-beta.5: a fresh season. beta.1 to beta.4 joined back-to-back fights against the same player
                // (rematches) into one, which threw away results, so ranks start over with placements.
                if (s != null && s.version < 3) season = 0;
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
            e.weak = f.weakEnd;
            e.rules = RULES;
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
        // 1.3.6-beta.12: a kill message after a teleport ending makes it a real result, so it's never joined to a rematch
        if (Boolean.TRUE.equals(e.weak) && !f.weakEnd) { e.weak = false; ch = true; }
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
            c.start = e.start; c.mode = e.mode; c.result = e.result; c.score = e.score; c.free = e.free; c.close = e.close; c.opp = e.opp; c.end = e.end; c.weak = e.weak; c.rules = e.rules;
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
        Map<CoachMode, Ladder> by = new EnumMap<>(CoachMode.class);
        overall = play(LEDGER, season, System.currentTimeMillis(), by);
        kits = by;
        revision++;
    }

    /**
     * Plays a ledger back in order (1.3.6-beta.12: split out so tests can run it): the overall rank is returned and
     * each kit's rank goes into {@code by}. Only wins and losses from this season count; free hits and the earlier
     * pieces of a fight that carried on don't.
     */
    static Ladder play(List<Entry> ledger, long season, long now, Map<CoachMode, Ladder> by) {
        Ladder all = new Ladder();
        for (int i = 0; i < ledger.size(); i++) {
            Entry e = ledger.get(i);
            // a piece of a fight that carried on: only the last piece counts, with its result (1.3.6-beta.1)
            if (i + 1 < ledger.size() && carriedOn(e, ledger.get(i + 1))) continue;
            // only wins and losses count; fights with no result and free hits don't use a placement or move RR
            if (e.result != FightRecord.WIN && e.result != FightRecord.LOSS || e.free || e.start < season) continue;
            decay(all, e.start);
            apply(all, e);
            CoachMode m = mode(e.mode);
            if (m != null) {
                Ladder l = by.computeIfAbsent(m, k -> new Ladder());
                decay(l, e.start);
                apply(l, e);
            }
        }
        decay(all, now);
        for (Ladder l : by.values()) decay(l, now);
        return all;
    }

    /** Is the next fight the same fight carried on: same player, starting within {@link #SAME_FIGHT_MS} of this one's end? */
    static boolean carriedOn(Entry e, Entry next) {
        // 1.3.6-beta.5: only a fight that ended on a teleport or vanish alone. A real death or kill message is a
        // real result, so a quick rematch against the same player is a new fight (beta.1 to beta.4 joined those,
        // which threw away every result but the last).
        if (!Boolean.TRUE.equals(e.weak)) return false;
        // 1.3.6-beta.14: never from rules 13. A duel rematch a few seconds after a loss that ended on a teleport
        // was joined to it, which threw the loss away after it had counted: a lost series (2-3) turned into 2-2,
        // and the rematch win then promoted.
        if (rules(e) >= 13) return false;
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
        // 1.3.6-beta.3: harder to climb. A win is 15 and a loss 17 before the MMR nudge (5..23 and 9..26), so a
        // 50% win rate slowly sinks and climbing takes winning more than you lose.
        double lean = Math.max(-0.5, Math.min(0.5, mmrGap / 200.0));
        if (result == FightRecord.WIN) return (int) Math.max(5, Math.round(15 * (1 + lean)));
        if (result == FightRecord.LOSS) return -(int) Math.max(5, Math.round(17 * (1 - lean)));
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

    static void apply(Ladder l, Entry e) {
        l.played++;
        boolean won = e.result == FightRecord.WIN;
        if (won) l.wins++;
        else l.losses++;
        int delta = 0, move = 0, placement = 0;
        String note = "";
        if (l.tier < 0) {
            // placements: no points until they're done, then a tier from your wins in them (not how you played).
            // Ten fights; since 1.3.6-beta.3 one tier step per win, up to MT3: 0 wins LT5 .. 7+ MT3.
            l.placed++;
            placement = l.placed;
            if (won) l.placeWins++;
            else l.placeLosses++;
            moveMmr(l, e);
            if (l.placed >= PLACEMENTS) {
                enter(l, Math.max(0, Math.min(PLACE_CAP, l.placeWins)), 25);
                move = 2;
            }
        } else {
            int mmrGap = l.mmr - l.position();
            moveMmr(l, e);
            if (l.phase > 0) {
                // two-phase promotion (HT3 up): RR holds still, points decide it
                int before = l.rr;
                int[] r = phase(l, won, mmrGap);
                move = r[0];
                // 1.3.6-beta.12: a failed promotion shows the RR it cost (halved), not ±0
                if (r[1] == 3) delta = l.rr - before;
                note = r[1] == 1 ? "Phase " + l.phase + ": " + l.phasePts + "/" + PHASE_POINTS : r[1] == 2 ? "Phase 1 done" : r[1] == 3 ? "Promotion failed, RR halved" : "";
                if (move == 1) note = "Promoted";
            } else {
                delta = points(e.result, mmrGap);
                int was = l.rr;
                l.rr += delta;
                if (l.candidacy >= 0) {
                    // MT1 candidacy: 8 fights, each a different player, still at LT1's target after the last
                    l.candidacy++;
                    if (e.opp != null) l.candidates.add(e.opp.toLowerCase(java.util.Locale.ROOT));
                    if (l.candidacy >= CANDIDACY && !won && l.rr >= target(l.tier)) {
                        // 1.3.6-beta.11: never promoted on a loss; the candidacy waits for your next win
                        note = "MT1 candidate: win your next fight to take MT1";
                    } else if (l.candidacy >= CANDIDACY) {
                        boolean ok = l.rr >= target(l.tier) && l.candidates.size() >= CANDIDACY;
                        l.candidacy = -1;
                        l.candidates.clear();
                        if (ok) { enter(l, MT1, 20); move = 1; note = "Took MT1"; }
                        else note = "MT1 candidacy over";
                    } else if (l.rr < target(l.tier)) {
                        l.candidacy = -1;
                        l.candidates.clear();
                        note = "MT1 candidacy over";
                    } else note = "MT1 candidate " + l.candidacy + "/" + CANDIDACY;
                } else if (l.seriesW >= 0) {
                    // promotion series (up to MT3): RR keeps moving, topping out at 100
                    if (won) l.seriesW++;
                    else l.seriesL++;
                    l.rr = Math.min(100, l.rr);
                    if (l.seriesW >= SERIES) {
                        // 1.3.6-beta.13: winning the series always promotes. Before, the last win also had to bring
                        // RR back to 100, so a W-L-L-W-W series ended at 96 RR with no promotion and the next win
                        // started the series over at 100. Older fights keep that rule (rules 12), so updating
                        // doesn't re-rank a series played before.
                        boolean ok = rules(e) >= 13 || l.rr >= 100;
                        l.seriesW = -1; l.seriesL = 0;
                        if (ok) { enter(l, l.tier + 1, 20); move = 1; note = "Won the promotion series"; }
                        else note = "Series won but under 100 RR";
                    } else if (l.seriesL >= SERIES) {
                        l.seriesW = -1; l.seriesL = 0;
                        note = "Lost the promotion series";
                    } else note = "Promotion series " + l.seriesW + "-" + l.seriesL;
                } else if (l.defendW >= 0) {
                    // defending your tier: win 2 before you lose 2
                    if (won) l.defendW++;
                    else l.defendL++;
                    if (l.rr <= DROP_AT) { drop(l); move = -1; note = "Dropped a tier"; }
                    else if (l.defendW >= DEFEND) { l.defendW = -1; l.defendL = 0; l.rr = Math.max(0, l.rr); note = "Defended your tier"; }
                    else if (l.defendL >= DEFEND) { drop(l); move = -1; note = "Lost the defence"; }
                    else note = "Defending " + l.defendW + "-" + l.defendL;
                } else if (!won && was <= 0 && l.tier >= T2 && l.tier < T1) {
                    // Tier 2: a loss at 0 or below breaks the shield, or drops you without one
                    if (l.shield) { l.shield = false; note = "Shield broke"; }
                    else { drop(l); move = -1; note = "Dropped a tier"; }
                } else if (l.tier >= T1) {
                    // Tier 1 doesn't drop from losses (only three days below 0 does)
                    l.rr = Math.max(DROP_AT + 1, l.rr);
                } else if (l.tier >= T2) {
                    l.rr = Math.max(DROP_AT + 1, l.rr);
                } else if (l.rr < 0) {
                    if (l.tier == 0) l.rr = 0;
                    else if (l.rr <= DROP_AT) { drop(l); move = -1; note = "Dropped a tier"; }
                    else if (l.rr <= DEFEND_AT) { l.defendW = 0; l.defendL = 0; note = "Defend your tier: win 2 before losing 2"; }
                    else if (was >= 0) note = "Demotion zone";
                }
                // reaching the tier's target starts what comes next
                if (move == 0 && l.tier < TOP && l.rr >= target(l.tier) && l.seriesW < 0 && l.candidacy < 0 && l.phase == 0) {
                    if (l.tier < HIGH) { l.rr = 100; l.seriesW = 0; l.seriesL = 0; note = "Promotion series: win 3 before losing 3"; }
                    else if (l.tier == T1) { l.candidacy = 0; l.candidates.clear(); note = "MT1 candidacy: 8 fights, each a different player"; }
                    else { l.rr = target(l.tier); l.phase = 1; l.phasePts = 0; l.phaseLosses = 0; note = "Promotion phase 1: 4 points"; }
                }
                if (l.tier == TOP) l.rr = Math.min(l.rr, 999);
                if (l.rr >= 0) { l.belowSince = 0; if (l.defendW >= 0 && l.rr > 0) { l.defendW = -1; l.defendL = 0; } }
                else if (l.belowSince == 0 && l.tier >= T2) l.belowSince = e.end > 0 ? e.end : e.start;
            }
        }
        if (l.tier > l.peakTier || l.tier == l.peakTier && l.rr > l.peakRr) { l.peakTier = l.tier; l.peakRr = l.rr; }
        l.history.add(new Change(e.start, delta, l.tier, l.rr, e.result, move, placement, note));
        if (l.history.size() > HISTORY) l.history.remove(0);
    }

    /**
     * One fight in a two-phase promotion. Phase 1: a win is 2 points while your MMR is at your tier (1 below it),
     * and your first loss ends it. Phase 2: a win is 2 points while your MMR is up at the next tier, else 1; a loss
     * costs a point and your second loss ends it. Failing halves your RR. Returns {move, what happened}.
     */
    private static int[] phase(Ladder l, boolean won, int mmrGap) {
        int mmr = l.mmr;
        if (l.phase == 1) {
            if (won) {
                l.phasePts += mmr >= l.tier * 100 ? 2 : 1;
                if (l.phasePts >= PHASE_POINTS) { l.phase = 2; l.phasePts = 0; l.phaseLosses = 0; return new int[]{0, 2}; }
                return new int[]{0, 1};
            }
            failPhase(l);
            return new int[]{0, 3};
        }
        if (won) {
            l.phasePts += mmr >= (l.tier + 1) * 100 ? 2 : 1;
            if (l.phasePts >= PHASE_POINTS) {
                l.phase = 0;
                enter(l, l.tier + 1, 20);
                return new int[]{1, 0};
            }
            return new int[]{0, 1};
        }
        l.phaseLosses++;
        l.phasePts = Math.max(0, l.phasePts - 1);
        if (l.phaseLosses >= 2) { failPhase(l); return new int[]{0, 3}; }
        return new int[]{0, 1};
    }

    private static void failPhase(Ladder l) {
        l.phase = 0; l.phasePts = 0; l.phaseLosses = 0;
        l.rr = l.rr / 2;
    }

    /** Moves into a tier with this much RR, clearing series and defences; Tier 2 hands out a fresh shield. */
    private static void enter(Ladder l, int tier, int tr) {
        l.tier = Math.max(0, Math.min(TOP, tier));
        l.rr = tr;
        l.seriesW = -1; l.seriesL = 0;
        l.defendW = -1; l.defendL = 0;
        l.phase = 0; l.phasePts = 0; l.phaseLosses = 0;
        l.candidacy = -1; l.candidates.clear();
        l.shield = l.tier >= T2 && l.tier < T1;
        l.belowSince = 0;
    }

    /** Drops a tier, landing at 70% of the lower tier's target. */
    private static void drop(Ladder l) {
        if (l.tier <= 0) { l.rr = 0; l.defendW = -1; l.defendL = 0; return; }
        int t = l.tier - 1;
        enter(l, t, target(t) * 7 / 10);
    }

    /** Three days below 0 RR in Tier 2 or Tier 1 drops a tier, even without playing. */
    private static void decay(Ladder l, long now) {
        while (l.tier >= T2 && l.rr < 0 && l.belowSince > 0 && now - l.belowSince >= BELOW_MS) {
            long since = l.belowSince + BELOW_MS;
            drop(l);
            l.history.add(new Change(since, 0, l.tier, l.rr, FightRecord.ENDED, -1, 0, "3 days below 0 RR"));
            if (l.history.size() > HISTORY) l.history.remove(0);
        }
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

    /** "+15 RR", "-17 RR", "Placement 3/10", "Placed LT3", "+15 RR, Promotion series 1-0", "Promoted to LT2". */
    public static String changeText(Change c) {
        if (c == null) return "";
        if (c.move == 2) return "Placed " + Profile.TIERS[c.tier];
        if (c.placement > 0) return "Placement " + c.placement + "/" + PLACEMENTS;
        if (c.move == 1) return "Promoted to " + Profile.TIERS[c.tier];
        if (c.move == -1) return (c.delta != 0 ? signed(c.delta) + " RR, " : "") + "dropped to " + Profile.TIERS[c.tier];
        String d = c.delta != 0 || c.note.isEmpty() ? signed(c.delta) + " RR" : "";
        if (c.note.isEmpty()) return d;
        return d.isEmpty() ? c.note : d + ", " + c.note;
    }

    /**
     * What a saved fight did to its kit's rank, for the Fights list: "Placement 3/10", "+15 RR", or why it didn't
     * count ("No result: not ranked", "Free hit: not ranked", "Before this season").
     */
    public static String fightText(FightRecord f) {
        if (f == null) return "";
        sync();
        if (f.start < season) return "Before this season";
        if (f.result != FightRecord.WIN && f.result != FightRecord.LOSS) return "No result: not ranked";
        if (Profile.freeHit(f)) return "Free hit: not ranked";
        CoachMode kit = Profile.kitOf(f);
        Change c = changeFor(f.start, kit != null ? kit : null);
        if (c != null) return changeText(c);
        Entry e = BY_START.get(f.start);
        int i = e == null ? -1 : LEDGER.indexOf(e);
        if (i >= 0 && i + 1 < LEDGER.size() && carriedOn(e, LEDGER.get(i + 1))) return "Joined with the next fight";
        return "";
    }

    /** "+21", "-12" or "±0". */
    public static String signed(int d) { return d > 0 ? "+" + d : d < 0 ? String.valueOf(d) : "±0"; }

    /** "Sword HT3 · 64 RR (+15 RR)", for the chat line after a fight. */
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
        l.tier = 7; l.rr = 64; l.mmr = 760; l.played = 42; l.wins = 25; l.losses = 17; l.peakTier = 8; l.peakRr = 12;
        l.history.add(new Change(0, 15, 7, 64, FightRecord.WIN, 0, 0));
        return l;
    }

    /** For sorting ranks: higher is better; unranked is lowest. */
    public static int order(Ladder l) { return l.tier < 0 ? -1 : l.tier * 1000 + l.rr; }

    /** The tier index for colours: -1 while unranked. */
    public static int tierOf(CoachMode kit) { return of(kit).tier; }
}
