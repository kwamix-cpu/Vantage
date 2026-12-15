package vantage.hud;

import vantage.coach.GameMode;
import vantage.coach.LiveCoach;
import vantage.coach.Skill;
import vantage.config.Config;
import vantage.data.FightRecord;
import vantage.ui.Draw;

import java.util.Locale;
import java.util.Map;

/** A card after each fight: result, the key numbers, grades, and one thing to work on. */
public final class FightSummary extends HudModule {
    private static FightRecord last;
    private static long shownAt;

    FightSummary() { super("summary", "Fight summary", 0.36, 0.08, true); }

    public static void show(FightRecord f) {
        if (!Config.get().fightSummary) return;
        last = f;
        shownAt = System.currentTimeMillis();
    }

    @Override
    public boolean visible() { return last != null && System.currentTimeMillis() - shownAt < Config.get().summarySeconds * 1000L; }

    @Override
    public int[] draw(boolean editor) {
        FightRecord f = last;
        if (f == null) {
            Draw.round(0, 0, 170, 30, 0x90000000);
            Draw.shadow("Fight summary shows here", 6, 11, Draw.DIM);
            return new int[]{170, 30};
        }
        int w = 190;
        String advice = LiveCoach.afterFight(f);
        int adviceH = advice.isEmpty() ? 0 : Draw.wrappedHeight(advice, w - 12) + 4;
        int rows = (f.skills.size() + 1) / 2;
        int h = 46 + rows * 11 + adviceH + 4;
        Draw.round(0, 0, w, h, 0xC0000000);
        int rc = "WIN".equals(f.result) ? Draw.GOOD : "LOSS".equals(f.result) ? Draw.BAD : Draw.LABEL;
        String res = "WIN".equals(f.result) ? "Won" : "LOSS".equals(f.result) ? "Lost" : "Fight over";
        Draw.shadow(res + " vs " + f.opponent, 6, 5, rc);
        Draw.right(GameMode.byName(f.mode).label, w - 6, 5, Draw.DIM);
        Draw.text(String.format(Locale.ROOT, "Hits %d/%d   Combo %d   Reach %.2f", f.landed, f.taken, f.bestCombo, f.avgReach()), 6, 18, Draw.LABEL);
        Draw.text(String.format(Locale.ROOT, "Accuracy %d%%   %.1fs", Math.round(f.accuracy() * 100), f.durationMs / 1000.0), 6, 29, Draw.LABEL);
        int i = 0;
        for (Map.Entry<String, Integer> e : f.skills.entrySet()) {
            String label;
            try { label = Skill.valueOf(e.getKey()).label; } catch (IllegalArgumentException ex) { continue; }
            int x = 6 + (i % 2) * ((w - 12) / 2), y = 42 + (i / 2) * 11;
            Draw.text(label, x, y, Draw.TEXT);
            Draw.right(String.valueOf(e.getValue()), x + (w - 12) / 2 - 6, y, Draw.scoreColour(e.getValue()));
            i++;
        }
        if (!advice.isEmpty()) Draw.wrapped("§eWork on §r" + advice, 6, 44 + rows * 11, w - 12, Draw.TEXT);
        return new int[]{w, h};
    }
}
