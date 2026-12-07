package vantage.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import vantage.combat.FightTracker;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.ui.Theme;

/** Your current combo next to the crosshair. */
public final class ComboCounter extends HudModule {
    final BoolOption label = own(new BoolOption("hud.combo.label", "\"COMBO\" label", "Small text under the number", true));
    final IntOption min = own(new IntOption("hud.combo.min", "Show from", "Smallest combo that appears", 2, 1, 6, 1, v -> v + (v == 1 ? " hit" : " hits")));

    ComboCounter() {
        super("combo", "Combo counter", "Your combo, beside the crosshair", true, 4, 30, -26, false, 0xFFFFD43B);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    @Override public int width(Font f) { return Math.max(f.width("COMBO"), f.width("99")) + 4; }

    @Override public int height(Font f) { return label.on() ? 20 : 11; }

    @Override public boolean active() {
        return FightTracker.comboLive() && FightTracker.combo >= min.i();
    }

    @Override public void draw(GuiGraphicsExtractor g, Font f, boolean p) {
        int w = width(f);
        panel(g, w, height(f), false);
        centered(g, f, String.valueOf(p ? 7 : FightTracker.combo), w / 2, 2, highlight());
        if (label.on()) centered(g, f, "COMBO", w / 2, 11, Theme.DIM);
    }
}
