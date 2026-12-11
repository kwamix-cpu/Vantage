package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.ui.Theme;
import vantage.compat.Gfx;

/** The reach of your last hit, as a small readout. */
public final class ReachDisplay extends HudModule {
    final IntOption decimals = own(new IntOption("hud.reach.decimals", "Decimals", "Digits after the point", 2, 1, 3, 1, String::valueOf));
    final IntOption hideAfter = own(new IntOption("hud.reach.hide", "Hide after", "Time without a hit before it hides (0: always shown)", 3, 0, 30, 1, v -> v == 0 ? "Never" : v + " s"));
    final BoolOption suffix = own(new BoolOption("hud.reach.suffix", "\"blocks\"", "Write \"blocks\" after the number", true));

    ReachDisplay() {
        super("reach", "Reach display", "The reach of your last hit", false, 0, 6, 120, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.MOVE; }

    private static final String[] PATTERNS = {"%.0f", "%.1f", "%.2f", "%.3f"};
    private final vantage.ui.Fmt fmt = new vantage.ui.Fmt(), sampleFmt = new vantage.ui.Fmt();
    private String lastValue, lastWithSuffix;

    private String value(boolean p) {
        double r = p ? 2.97 : HudEvents.lastReach;
        int d = decimals.i();
        String pattern = d >= 0 && d < PATTERNS.length ? PATTERNS[d] : "%." + d + "f";
        String s = HudEvents.lastTier == null && !p ? "-" : (p ? sampleFmt : fmt).of(pattern, r);
        if (!suffix.on()) return s;
        if (s != lastValue) {
            lastValue = s;
            lastWithSuffix = s + " blocks";
        }
        return lastWithSuffix;
    }

    @Override public int width(Font f) { return Theme.width(f, "Reach") + 8 + Theme.width(f, "3.000 blocks") + 8; }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() {
        if (hideAfter.i() == 0) return true;
        return HudEvents.lastTier != null && System.currentTimeMillis() - HudEvents.lastHitAt < hideAfter.i() * 1000L;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        int w = width(f);
        panel(g, w, 14, false);
        text(g, f, "Reach", 5, 3, Theme.LABEL);
        right(g, f, value(p), w - 5, 3, highlight());
    }
}
