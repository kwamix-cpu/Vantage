package vantage.coach;

import org.junit.jupiter.api.Test;
import vantage.data.FightRecord;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Plays thousands of random fights through the rank rules: a loss must never add RR. */
class RankLossTest {
    @Test
    void aLossNeverGivesRr() {
        Random rnd = new Random(42);
        for (int run = 0; run < 400; run++) {
            Rank.Ladder l = new Rank.Ladder();
            double winRate = 0.3 + rnd.nextDouble() * 0.5; // players from weak to strong
            long t = 1_000_000L;
            for (int i = 0; i < 600; i++) {
                Rank.Entry e = new Rank.Entry();
                e.start = t;
                e.end = t + 20_000;
                t += 60_000;
                e.result = rnd.nextDouble() < winRate ? FightRecord.WIN : FightRecord.LOSS;
                e.opp = "p" + rnd.nextInt(40);
                int tier = l.tier, rr = l.rr;
                Rank.apply(l, e);
                Rank.Change c = l.history.get(l.history.size() - 1);
                if (e.result != FightRecord.LOSS) continue;
                String where = "run " + run + " fight " + i + " (" + tier + "/" + rr + " -> " + l.tier + "/" + l.rr + ", " + c.note + ")";
                assertTrue(c.delta <= 0, "a loss showed +" + c.delta + " RR at " + where);
                assertTrue(l.tier <= tier || tier < 0, "a loss moved a tier up at " + where);
                if (tier >= 0 && l.tier == tier) assertTrue(l.rr <= rr, "a loss raised RR at " + where);
            }
        }
    }
}
