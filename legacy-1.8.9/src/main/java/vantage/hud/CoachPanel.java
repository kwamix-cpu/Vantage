package vantage.hud;

import vantage.coach.LiveCoach;
import vantage.config.Config;
import vantage.ui.Draw;

/** The live coach: one tip at a time during a fight. */
final class CoachPanel extends HudModule {
    CoachPanel() { super("coach", "Coach", 0.30, 0.78, true); }

    @Override
    public boolean visible() { return Config.get().coachOn && Config.get().coachLive && LiveCoach.showing(); }

    @Override
    public int[] draw(boolean editor) {
        String t = LiveCoach.showing() ? LiveCoach.tip() : "Coach tips show here in fights";
        int c = LiveCoach.showing() ? LiveCoach.colour() : Draw.DIM;
        int w = Draw.width(t) + 14;
        if (Config.get().hudBackground) Draw.round(0, 0, w, 16, 0x90000000);
        Draw.rect(0, 2, 2, 12, c);
        Draw.shadow(t, 8, 4, c);
        return new int[]{w, 16};
    }
}
