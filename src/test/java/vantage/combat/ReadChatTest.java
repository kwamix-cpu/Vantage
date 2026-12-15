package vantage.combat;

import org.junit.jupiter.api.Test;
import vantage.data.FightRecord;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Kill feeds and duel results read as the right winner; chat lines and combat notices never do. */
class ReadChatTest {
    private static final int W = FightRecord.WIN, L = FightRecord.LOSS, N = FightRecord.ENDED;

    private static void check(int want, String line) {
        assertEquals(want, FightTracker.readChat(line, "Kwami", "Steve"), line);
    }

    @Test
    void killFeeds() {
        check(W, "Steve was slain by Kwami");
        check(L, "Kwami was slain by Steve");
        check(W, "Kwami killed Steve");
        check(L, "Steve killed Kwami");
        check(W, "Steve was killed by Kwami using [Diamond Sword]");
        check(L, "Kwami fell from a high place while fighting Steve");
        check(W, "§cSteve §7was eliminated by §aKwami");
        check(L, "You died!");
        check(W, "You killed Steve!");
    }

    @Test
    void duelResults() {
        check(W, "Winner: Kwami");
        check(L, "Winner: Steve");
        check(W, "Kwami won the duel against Steve");
        check(L, "Steve won the duel against Kwami");
    }

    @Test
    void notResults() {
        check(N, "<Steve> I killed so many people today");
        check(N, "Steve: was that a lag?");
        check(N, "You are now in combat with Steve");
        check(N, "Steve used a totem");
        check(N, "Alex was slain by Bob");
        check(N, "Welcome to the server!");
    }
}
