package vantage.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import vantage.combat.FightTracker;
import vantage.combat.HitReg;
import vantage.config.BoolOption;
import vantage.ui.Theme;

/** BetterHitReg: how many of your hits the server registered this session, and how fast. */
public final class HitRegDisplay extends HudModule {
    final BoolOption onlyFights = own(new BoolOption("hud.hitreg.fights", "Only during fights", "Hide when you're not fighting", true));
    final BoolOption delay = own(new BoolOption("hud.hitreg.delay", "Show delay", "Average time for the server to confirm a hit", true));

    HitRegDisplay() {
        super("hitreg", "Hit registration", "Share of your hits the server accepted (BetterHitReg)", false, 0, 6, 156, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public int width(Font f) { return f.width("Reg") + 8 + f.width("100% · 999ms") + 8; }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() { return !onlyFights.on() || FightTracker.active(); }

    @Override public void draw(GuiGraphicsExtractor g, Font f, boolean p) {
        int ok = p ? 18 : HitReg.sOk, tried = p ? 20 : HitReg.sOk + HitReg.sFail, d = p ? 84 : HitReg.sDelayAvg();
        int col = tried == 0 ? Theme.LABEL : ok * 10 >= tried * 9 ? Theme.GOOD : ok * 10 >= tried * 7 ? Theme.WARN : Theme.BAD;
        String v = Theme.pct(ok, tried) + (delay.on() && d > 0 ? " · " + d + "ms" : "");
        int w = width(f);
        panel(g, w, 14, false);
        text(g, f, "Reg", 5, 3, Theme.LABEL);
        right(g, f, v, w - 5, 3, col);
    }
}
