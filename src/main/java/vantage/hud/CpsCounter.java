package vantage.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import vantage.combat.FightTracker;
import vantage.config.BoolOption;
import vantage.ui.Theme;

/** Attack clicks per second. */
public final class CpsCounter extends HudModule {
    final BoolOption onlyFights = own(new BoolOption("hud.cps.fights", "Only during fights", "Hide when you're not fighting", false));

    CpsCounter() {
        super("cps", "CPS counter", "How many times you clicked to attack in the last second", false, 0, 6, 138, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public int width(Font f) { return f.width("CPS") + 8 + f.width("20") + 8; }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() { return !onlyFights.on() || FightTracker.active(); }

    @Override public void draw(GuiGraphicsExtractor g, Font f, boolean p) {
        int w = width(f);
        panel(g, w, 14, false);
        text(g, f, "CPS", 5, 3, Theme.LABEL);
        right(g, f, String.valueOf(p ? 9 : HudEvents.cps()), w - 5, 3, highlight());
    }
}
