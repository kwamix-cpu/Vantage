package vantage.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import vantage.combat.FightTracker;
import vantage.config.ChoiceOption;
import vantage.ui.Theme;

/** A stoplight showing whether the opponent is coming at you (green), holding (yellow) or backing off (red). */
public final class DirectionLight extends HudModule {
    static final int GO = 0xFF4CD964, STOP = 0xFFE03131, WAIT = 0xFFFFD43B;
    final ChoiceOption style = own(new ChoiceOption("hud.direction.style", "Style", "Lights, a word, or both", 0, "Lights", "Word", "Both"));

    DirectionLight() {
        super("direction", "Direction light", "Whether your opponent is coming at you or backing off", true, 4, 0, 14, false, 0);
    }

    static String word(FightTracker.Direction d) {
        return d == FightTracker.Direction.FORWARD ? "COMING" : d == FightTracker.Direction.BACKWARD ? "BACKING OFF" : "HOLDING";
    }

    static int color(FightTracker.Direction d) {
        return d == FightTracker.Direction.FORWARD ? GO : d == FightTracker.Direction.BACKWARD ? STOP : WAIT;
    }

    @Override public Theme.Icon icon() { return Theme.Icon.MOVE; }

    @Override public int width(Font f) { return style.i() == 0 ? 22 : Math.max(22, f.width("BACKING OFF") + 4); }

    @Override public int height(Font f) { return style.i() == 0 ? 8 : style.i() == 1 ? 10 : 19; }

    @Override public boolean active() { return FightTracker.active(); }

    @Override public void draw(GuiGraphicsExtractor g, Font f, boolean p) {
        FightTracker.Direction d = p ? FightTracker.Direction.FORWARD : FightTracker.direction;
        int w = width(f);
        panel(g, w, height(f), false);
        int y = 1;
        if (style.i() != 1) {
            int x = w / 2 - 10;
            light(g, x, y + 1, STOP, d == FightTracker.Direction.BACKWARD);
            light(g, x + 8, y + 1, WAIT, d == FightTracker.Direction.IDLE);
            light(g, x + 16, y + 1, GO, d == FightTracker.Direction.FORWARD);
            y += 9;
        }
        if (style.i() != 0) centered(g, f, word(d), w / 2, y + 1, color(d));
    }

    private static void light(GuiGraphicsExtractor g, int x, int y, int color, boolean on) {
        Theme.box(g, x - 1, y - 1, 6, 6, 0x59000000);
        Theme.box(g, x, y, 4, 4, on ? color : Theme.fade(color, 0.25f));
    }
}
