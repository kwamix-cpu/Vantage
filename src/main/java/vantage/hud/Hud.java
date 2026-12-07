package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import vantage.config.Prefs;
import vantage.config.Settings;

import java.util.List;

/** All HUD modules, in drawing order, and the in-game drawing of them. */
public final class Hud {
    public static final FightPanel PANEL = new FightPanel();
    public static final HitIndicator HIT = new HitIndicator();
    public static final ComboCounter COMBO = new ComboCounter();
    public static final DirectionLight DIRECTION = new DirectionLight();
    public static final ReachDisplay REACH = new ReachDisplay();
    public static final CpsCounter CPS = new CpsCounter();
    public static final HitRegDisplay HITREG = new HitRegDisplay();
    public static final FightSummary SUMMARY = new FightSummary();

    public static final List<HudModule> MODULES = List.of(PANEL, HIT, COMBO, DIRECTION, REACH, CPS, HITREG, SUMMARY);

    private Hud() {}

    public static void init() {}

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mc.gui.screen() instanceof HudEditorScreen) return; // the editor draws previews itself
        Font font = mc.font;
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        for (HudModule m : MODULES) {
            if (!m.enabled.on() || !m.active()) continue;
            if (m == PANEL && !Prefs.Combat.hud()) continue;
            m.render(g, font, sw, sh, false);
        }
    }

    public static void resetAllLayouts() {
        for (HudModule m : MODULES) m.resetLayout();
        Settings.save();
    }
}
