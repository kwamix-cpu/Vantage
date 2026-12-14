package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.combat.HitQuality;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.ui.Theme;
import vantage.compat.Gfx;

/** A pill under the crosshair for each hit: reach and hit tier, in the tier's colour. */
public final class HitIndicator extends HudModule {
    final BoolOption showReach = own(new BoolOption("hud.hit.reach", "Show reach", "The distance of the hit", true));
    final BoolOption showTier = own(new BoolOption("hud.hit.tier", "Show hit tier", "3-BLOCK CRIT, SPRINT, ...", true));
    final IntOption duration = own(new IntOption("hud.hit.duration", "Shown for", "How long the pill stays after a hit", 1200, 300, 5000, 100, v -> String.format("%.1f s", v / 1000.0)));
    final BoolOption bar = own(new BoolOption("hud.hit.bar", "Colour bar", "A strip in the tier colour on the left", true));

    HitIndicator() {
        super("hit", "Hit indicator", "Reach and hit quality of every hit, under the crosshair", true, 4, 0, 28, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.SWORD; }

    private final vantage.ui.Fmt fmt = new vantage.ui.Fmt(), sampleFmt = new vantage.ui.Fmt();

    private String label(HitQuality q, double reach) {
        // the sample (for the width) and the live hit each keep their own, so neither pushes the other out
        String r = (q == HitQuality.THREE_BLOCK_SPRINT && reach == 2.97 ? sampleFmt : fmt).of("%.2f", reach);
        boolean sr = showReach.on() || !showTier.on();
        if (sr && showTier.on()) return r + "  " + q.label;
        return sr ? r : q.label;
    }

    @Override public int width(Font f) { return Theme.width(f, label(HitQuality.THREE_BLOCK_SPRINT, 2.97)) + 12; }

    @Override public int height(Font f) { return 13; }

    @Override public boolean active() {
        long age = System.currentTimeMillis() - HudEvents.lastHitAt;
        return HudEvents.lastTier != null && age >= 0 && age <= duration.i();
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        HitQuality q = p ? HitQuality.THREE_BLOCK_CRIT : HudEvents.lastTier;
        double reach = p ? 2.97 : HudEvents.lastReach;
        if (q == null) return;
        float a = 1f;
        if (!p) {
            long age = System.currentTimeMillis() - HudEvents.lastHitAt, total = duration.i(), fadeFrom = total * 2 / 3;
            if (age > fadeFrom) a = 1f - (age - fadeFrom) / (float) Math.max(1, total - fadeFrom);
            if (a <= 0.02f) return;
        }
        String s = label(q, reach);
        int w = width(f), tw = Theme.width(f, s) + 12, x = (w - tw) / 2;
        if (background.on()) {
            Theme.box(g, x, 0, tw, 13, Theme.fade(Theme.alpha(0x101318, Math.round(opacity.i() * 2.55f)), a));
            shine(g, x, 0, tw, 13, a * opacity.i() / 100f);
        }
        if (bar.on()) Theme.leftEdge(g, x, 0, tw, 13, 2, Theme.fade(q.color(), a));
        text(g, f, s, x + 7, 3, Theme.fade(q.color(), a));
    }
}
