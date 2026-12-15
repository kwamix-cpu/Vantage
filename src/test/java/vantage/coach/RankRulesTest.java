package vantage.coach;

import org.junit.jupiter.api.Test;
import vantage.data.FightRecord;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Simulated fights through the rank rules: placements, per-kit ranks, series, phases, demotion and joined fights. */
class RankRulesTest {
    private static final int W = FightRecord.WIN, L = FightRecord.LOSS, NONE = FightRecord.ENDED;
    private long t = 1_000_000L;

    private Rank.Entry fight(String mode, int result) { return fight(mode, result, "p" + (t / 60_000), false); }

    private Rank.Entry fight(String mode, int result, String opp, boolean weak) {
        Rank.Entry e = new Rank.Entry();
        e.start = t;
        e.end = t + 20_000;
        e.mode = mode;
        e.result = result;
        e.opp = opp;
        e.weak = weak;
        e.rules = Rank.RULES;
        t += 60_000;
        return e;
    }

    /** A ranked ladder whose hidden MMR sits right at its rank, so points are the plain 15 / 17. */
    private static Rank.Ladder at(int tier, int rr) {
        Rank.Ladder l = new Rank.Ladder();
        l.tier = tier;
        l.rr = rr;
        l.mmr = l.position();
        return l;
    }

    private Rank.Change apply(Rank.Ladder l, int result) {
        Rank.apply(l, fight("SWORD", result));
        l.mmr = l.position(); // keep the MMR at the rank so each step is predictable
        return l.last();
    }

    @Test
    void placementsCountOnlyFinishedWinsAndLossesForEveryKit() {
        Random rnd = new Random(7);
        List<Rank.Entry> ledger = new ArrayList<>();
        Map<CoachMode, Integer> counted = new EnumMap<>(CoachMode.class);
        int all = 0;
        for (int i = 0; i < 400; i++) {
            CoachMode m = CoachMode.values()[rnd.nextInt(CoachMode.values().length)];
            int r = rnd.nextInt(10) < 3 ? NONE : rnd.nextBoolean() ? W : L;
            Rank.Entry e = fight(m.name(), r);
            e.free = rnd.nextInt(10) == 0;
            ledger.add(e);
            if (r != NONE && !e.free) { counted.merge(m, 1, Integer::sum); all++; }
        }
        Map<CoachMode, Rank.Ladder> by = new EnumMap<>(CoachMode.class);
        Rank.Ladder overall = Rank.play(ledger, 0, t, by);
        assertEquals(all, overall.played, "overall counts every finished fight");
        for (CoachMode m : CoachMode.values()) {
            int n = counted.getOrDefault(m, 0);
            Rank.Ladder l = by.get(m);
            if (n == 0) { assertNull(l, m + " has no counted fights"); continue; }
            assertEquals(n, l.played, m + " counts only its own finished fights");
            assertEquals(n, l.wins + l.losses, m + " wins + losses");
            assertEquals(Math.min(n, Rank.PLACEMENTS), n >= Rank.PLACEMENTS ? Rank.PLACEMENTS : l.placed, m + " placements");
            assertEquals(n >= Rank.PLACEMENTS, l.ranked(), m + " ranked after exactly " + Rank.PLACEMENTS + " fights");
        }
    }

    @Test
    void placementTierFollowsWins() {
        for (int wins = 0; wins <= Rank.PLACEMENTS; wins++) {
            Rank.Ladder l = new Rank.Ladder();
            for (int i = 0; i < Rank.PLACEMENTS; i++) {
                Rank.apply(l, fight("SWORD", i < wins ? W : L));
                if (i < Rank.PLACEMENTS - 1) {
                    assertFalse(l.ranked());
                    assertEquals(0, l.last().delta, "placements give no RR");
                }
            }
            assertTrue(l.ranked());
            assertEquals(Math.min(wins, Rank.PLACE_CAP), l.tier);
            assertEquals(25, l.rr);
        }
    }

    @Test
    void fightsBeforeTheSeasonDontCount() {
        List<Rank.Entry> ledger = new ArrayList<>();
        for (int i = 0; i < 5; i++) ledger.add(fight("SWORD", W));
        long season = t;
        for (int i = 0; i < 3; i++) ledger.add(fight("SWORD", W));
        Rank.Ladder o = Rank.play(ledger, season, t, new EnumMap<>(CoachMode.class));
        assertEquals(3, o.played);
        assertEquals(3, o.placed);
    }

    @Test
    void oldFightsKeepTheirJoins() {
        // rules 12 (before beta.13): a weak (teleport) ending followed 2 s later by the same player was one fight
        List<Rank.Entry> ledger = new ArrayList<>();
        Rank.Entry a = fight("SWORD", W, "Bob", true);
        Rank.Entry b = fight("SWORD", L, "Bob", false);
        a.rules = null;
        a.start = b.start = 1000;   // before beta.13 came out
        a.end = 2000;
        b.start = a.end + 2000;
        assertEquals(12, Rank.rules(a));
        ledger.add(a);
        ledger.add(b);
        Rank.Ladder o = Rank.play(ledger, 0, t, new EnumMap<>(CoachMode.class));
        assertEquals(1, o.played);
        assertEquals(1, o.losses);
        // a real death ending (or a rematch after 5 s) is its own fight
        a.weak = false;
        assertEquals(2, Rank.play(ledger, 0, t, new EnumMap<>(CoachMode.class)).played);
        a.weak = true;
        b.start = a.end + Rank.SAME_FIGHT_MS + 1;
        assertEquals(2, Rank.play(ledger, 0, t, new EnumMap<>(CoachMode.class)).played);
        // another player is never joined
        b.start = a.end + 1000;
        b.opp = "Cid";
        assertEquals(2, Rank.play(ledger, 0, t, new EnumMap<>(CoachMode.class)).played);
    }

    @Test
    void promotionSeriesWinsPromote() {
        Rank.Ladder l = at(3, 90);
        Rank.Change c = apply(l, W);
        assertEquals(100, l.rr);
        assertEquals(0, l.seriesW);
        assertTrue(c.note.startsWith("Promotion series"), c.note);
        c = apply(l, W);
        assertEquals("Promotion series 1-0", c.note);
        c = apply(l, L);
        assertEquals("Promotion series 1-1", c.note);
        assertTrue(c.delta < 0);
        c = apply(l, W);
        assertEquals("Promotion series 2-1", c.note);
        c = apply(l, W);
        assertEquals(1, c.move, c.note);
        assertEquals(4, l.tier);
        assertEquals(20, l.rr, "a promotion starts the tier at 20 RR");
        assertEquals(-1, l.seriesW);
        // RR moves normally after the series
        c = apply(l, W);
        assertEquals(15, c.delta);
        assertEquals(35, l.rr);
        c = apply(l, L);
        assertEquals(-17, c.delta);
        assertEquals(18, l.rr);
    }

    @Test
    void promotionSeriesLossesEndIt() {
        Rank.Ladder l = at(2, 95);
        apply(l, W);
        assertEquals(0, l.seriesW);
        apply(l, L);
        apply(l, L);
        Rank.Change c = apply(l, L);
        assertEquals("Lost the promotion series", c.note);
        assertEquals(2, l.tier);
        assertEquals(-1, l.seriesW);
        assertEquals(100 - 17 * 3, l.rr, "RR carries on from the losses");
        // RR moves normally after a lost series, and 100 again starts a new one
        c = apply(l, W);
        assertEquals(15, c.delta);
        assertEquals(-1, l.seriesW);
    }

    @Test
    void demotionZoneAndDefence() {
        Rank.Ladder l = at(4, 5);
        Rank.Change c = apply(l, L);
        assertEquals(-12, l.rr);
        assertEquals("Demotion zone", c.note);
        c = apply(l, L);
        assertEquals(-29, l.rr);
        assertEquals("Defend your tier: win 2 before losing 2", c.note);
        assertEquals(0, l.defendW);
        apply(l, W);
        c = apply(l, W);
        assertEquals("Defended your tier", c.note);
        assertEquals(4, l.tier);
        assertTrue(l.rr >= 0);
        // losing a defence drops a tier, to 70% of the lower tier's target
        l = at(4, -20);
        apply(l, L);
        assertEquals(0, l.defendW);
        apply(l, L);
        c = apply(l, L);
        assertEquals(-1, c.move, c.note);
        assertEquals(3, l.tier);
        assertEquals(70, l.rr);
    }

    @Test
    void tierTwoShieldTakesOneLoss() {
        Rank.Ladder l = at(Rank.T2, 0);
        l.shield = true;
        Rank.Change c = apply(l, L);
        assertEquals("Shield broke", c.note);
        assertEquals(Rank.T2, l.tier);
        c = apply(l, L);
        assertEquals(-1, c.move);
        assertEquals(Rank.T2 - 1, l.tier);
    }

    @Test
    void failedPhaseShowsTheRrItCost() {
        Rank.Ladder l = at(Rank.HIGH, Rank.target(Rank.HIGH) - 5);
        apply(l, W);
        assertEquals(1, l.phase);
        int before = l.rr;
        Rank.Change c = apply(l, L);
        assertEquals(0, l.phase);
        assertEquals(before / 2, l.rr);
        assertEquals(l.rr - before, c.delta, "the halving shows as a loss of RR");
    }

    @Test
    void randomSeasonsKeepEveryRule() {
        Random rnd = new Random(1234);
        for (int run = 0; run < 300; run++) {
            Rank.Ladder l = new Rank.Ladder();
            double rate = 0.25 + rnd.nextDouble() * 0.6;
            for (int i = 0; i < 800; i++) {
                int r = rnd.nextDouble() < rate ? W : L;
                int tier = l.tier, rr = l.rr;
                Rank.apply(l, fight("SWORD", r, "p" + rnd.nextInt(30), false));
                Rank.Change c = l.last();
                String at = "run " + run + " fight " + i + " " + tier + "/" + rr + " -> " + l.tier + "/" + l.rr + " " + c.note;
                assertTrue(l.tier >= -1 && l.tier <= 14, at);
                if (tier < 0) continue;
                if (r == W) {
                    assertTrue(c.delta >= 0, "a win took RR at " + at);
                    assertTrue(l.tier >= tier, "a win dropped a tier at " + at);
                    if (l.tier == tier) assertTrue(l.rr >= rr, "a win lowered RR at " + at);
                } else {
                    assertTrue(c.delta <= 0, "a loss gave RR at " + at);
                    assertTrue(l.tier <= tier, "a loss raised a tier at " + at);
                    if (l.tier == tier) assertTrue(l.rr <= rr, "a loss raised RR at " + at);
                }
                if (tier < Rank.HIGH && l.tier == tier) assertTrue(l.rr <= 100, "RR over 100 below HT3 at " + at);
                assertTrue(l.rr > -100 || l.tier == 0, "RR at -100 without a drop at " + at);
                assertEquals(c.rr, l.rr);
            }
        }
    }

    /** KwamiX's series (1.3.6-beta.13): W-L-L-W-W ends at 96 RR; it must still promote, not restart at 100. */
    @Test
    void wonSeriesPromotesEvenBelow100() {
        Rank.Ladder l = at(3, 90);
        apply(l, W);
        assertEquals(0, l.seriesW);
        int[] seq = {W, L, L, W, W};
        Rank.Change c = null;
        for (int r : seq) c = apply(l, r);
        assertEquals(1, c.move, c.note);
        assertEquals("Won the promotion series", c.note);
        assertEquals(4, l.tier);
        assertEquals(20, l.rr);
        assertEquals(-1, l.seriesW, "no new series after a promotion");
    }

    /** A lost series never restarts at 100 RR on its own: you need wins to climb back first. */
    @Test
    void lostSeriesNeverRestartsAt100() {
        int[][] series = {{L, L, L}, {W, L, L, L}, {W, W, L, L, L}, {L, W, L, W, L}};
        for (int[] seq : series) {
            for (int gap = -200; gap <= 200; gap += 50) {
                Rank.Ladder l = at(3, 90);
                Rank.apply(l, fight("SWORD", W));
                assertEquals(0, l.seriesW);
                Rank.Change c = null;
                for (int r : seq) {
                    l.mmr = l.position() + gap;
                    Rank.apply(l, fight("SWORD", r));
                    c = l.last();
                }
                assertEquals("Lost the promotion series", c.note);
                assertEquals(3, l.tier);
                assertEquals(-1, l.seriesW, "series over");
                assertTrue(l.rr < 100, "RR below 100 after a lost series, was " + l.rr);
            }
        }
    }

    /** Every series ends after at most 5 fights: 3 wins promote, 3 losses end it. */
    @Test
    void everySeriesEndsCorrectly() {
        for (int mask = 0; mask < 32; mask++) {
            for (int gap = -200; gap <= 200; gap += 100) {
                Rank.Ladder l = at(2, 95);
                Rank.apply(l, fight("SWORD", W));
                int w = 0, lo = 0;
                for (int i = 0; i < 5 && w < 3 && lo < 3; i++) {
                    boolean won = (mask >> i & 1) == 1;
                    l.mmr = l.position() + gap;
                    Rank.apply(l, fight("SWORD", won ? W : L));
                    if (won) w++; else lo++;
                }
                if (w == 3) { assertEquals(3, l.tier, "3 wins promote, mask " + mask); assertEquals(20, l.rr); }
                else { assertEquals(2, l.tier, "3 losses don't, mask " + mask); assertTrue(l.rr < 100); assertEquals(-1, l.seriesW); }
            }
        }
    }

    /** KwamiX on beta.13: lost a series 2-3 at MT3 and got HT3. A duel rematch joined the last loss away. */
    @Test
    void lostSeriesStaysLostAfterAQuickRematch() {
        List<Rank.Entry> ledger = new ArrayList<>();
        // placements to MT3 (7 wins of 10), then climb to 100 RR
        for (int i = 0; i < 10; i++) ledger.add(fight("SWORD", i < 7 ? W : L));
        Map<CoachMode, Rank.Ladder> by = new EnumMap<>(CoachMode.class);
        Rank.Ladder o = Rank.play(ledger, 0, t, by);
        while (o.seriesW < 0) { ledger.add(fight("SWORD", W)); o = Rank.play(ledger, 0, t, by); }
        assertEquals(0, o.seriesW);
        assertEquals(7, o.tier);
        assertTrue(o.seriesW >= 0, "in the series");
        int[] seq = {W, L, W, L};
        for (int r : seq) ledger.add(fight("SWORD", r, "Duelist", false));
        Rank.Entry last = fight("SWORD", L, "Duelist", true);   // the round ends on a teleport
        ledger.add(last);
        o = Rank.play(ledger, 0, t, by);
        assertEquals(7, o.tier, "2-3 is a lost series");
        assertEquals("Lost the promotion series", o.last().note);
        // the rematch starts 3 seconds later and you win it
        Rank.Entry next = fight("SWORD", W, "Duelist", false);
        next.start = last.end + 3000;
        ledger.add(next);
        o = Rank.play(ledger, 0, t, by);
        assertEquals(7, o.tier, "a win after a lost series must not promote");
    }

    /** From rules 13 nothing is joined: every counted result stays counted. */
    @Test
    void newFightsAreNeverJoined() {
        List<Rank.Entry> ledger = new ArrayList<>();
        Rank.Entry a = fight("SWORD", L, "Bob", true);
        Rank.Entry b = fight("SWORD", W, "Bob", false);
        b.start = a.end + 500;
        ledger.add(a);
        ledger.add(b);
        Rank.Ladder o = Rank.play(ledger, 0, t, new EnumMap<>(CoachMode.class));
        assertEquals(2, o.played);
        assertEquals(1, o.losses);
        // an entry saved by beta.13 (no version) after it came out counts as rules 13
        a.rules = null;
        a.start = Rank.RULES_13_FROM + 1;
        assertEquals(13, Rank.rules(a));
    }

    /** A series played on older rules stays as it was: updating never re-ranks it. */
    @Test
    void oldSeriesIsNotReRanked() {
        Rank.Ladder l = at(3, 90);
        int[] seq = {W, W, L, L, W, W};
        for (int r : seq) {
            Rank.Entry e = fight("SWORD", r);
            e.rules = 12;
            Rank.apply(l, e);
            l.mmr = l.position();
        }
        assertEquals(3, l.tier, "rules 12 needed 100 RR on the last win");
        assertEquals("Series won but under 100 RR", l.last().note);
    }

    /** Any order of wins and losses, with quick rematches against one player: 3 losses in a series never promote. */
    @Test
    void lostSeriesNeverPromotesWithRematches() {
        Random rnd = new Random(99);
        for (int run = 0; run < 3000; run++) {
            List<Rank.Entry> ledger = new ArrayList<>();
            Map<CoachMode, Rank.Ladder> by = new EnumMap<>(CoachMode.class);
            for (int i = 0; i < 10; i++) ledger.add(fight("SWORD", i < 7 ? W : L));
            Rank.Ladder o = Rank.play(ledger, 0, t, by);
            while (o.seriesW < 0) { ledger.add(fight("SWORD", W)); o = Rank.play(ledger, 0, t, by); }
            int w = 0, lo = 0;
            Rank.Entry prev = null;
            while (w < 3 && lo < 3) {
                boolean won = rnd.nextBoolean();
                Rank.Entry e = fight("SWORD", won ? W : L, "Duelist", rnd.nextBoolean());
                if (prev != null && rnd.nextBoolean()) e.start = prev.end + rnd.nextInt(4000);
                ledger.add(e);
                prev = e;
                if (won) w++; else lo++;
            }
            // and a few fights after it, some quick rematches
            for (int k = 0; k < 3; k++) {
                Rank.Entry e = fight("SWORD", rnd.nextBoolean() ? W : L, "Duelist", rnd.nextBoolean());
                if (rnd.nextBoolean()) e.start = prev.end + rnd.nextInt(4000);
                Rank.Ladder before = Rank.play(ledger, 0, t, by);
                ledger.add(e);
                prev = e;
                o = Rank.play(ledger, 0, t, by);
                if (lo == 3 && k == 0) assertEquals(7, before.tier, "run " + run + ": a lost series promoted");
            }
            if (w == 3) assertTrue(o.tier >= 8 || o.tier == 7 && o.rr < 100, "run " + run);
        }
    }
}
