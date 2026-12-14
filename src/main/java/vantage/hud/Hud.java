package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import vantage.config.Prefs;
import vantage.config.Settings;

import java.util.List;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.ui.Theme;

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
    public static final CoachPanel COACH = new CoachPanel();
    public static final HitMap HITMAP = new HitMap();
    public static final AimAngle AIMANGLE = new AimAngle();
    public static final ProfileHud PROFILE = new ProfileHud();
    public static final Keystrokes KEYS = new Keystrokes();
    public static final ArmorStatus ARMOR = new ArmorStatus();
    public static final PotionEffects EFFECTS = new PotionEffects();
    public static final FpsPing FPS = new FpsPing();
    // 1.3.3-beta.22: info elements (ideas from EvergreenHUD and PolySprint)
    public static final Coordinates COORDS = new Coordinates();
    public static final SpeedHud SPEED = new SpeedHud();
    public static final ClockHud CLOCK = new ClockHud();
    public static final DayHud DAY = new DayHud();
    public static final MemoryHud MEMORY = new MemoryHud();
    public static final ServerHud SERVER = new ServerHud();
    public static final PlayTime PLAYTIME = new PlayTime();
    public static final SprintStatus SPRINT = new SprintStatus();
    // 1.3.4-beta.7: from Vantage Client
    public static final WatermarkHud WATERMARK = new WatermarkHud();

    public static final List<HudModule> MODULES = List.of(PANEL, HIT, COMBO, DIRECTION, REACH, CPS, HITREG, SUMMARY, COACH, HITMAP, AIMANGLE, PROFILE, KEYS, ARMOR, EFFECTS, FPS,
            COORDS, SPEED, CLOCK, DAY, MEMORY, SERVER, PLAYTIME, SPRINT, WATERMARK);

    private Hud() {}

    public static void init() {}

    public static void render(Gfx g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (vantage.session.SessionPlayer.active() != null) return; // watching a session: the replay is the picture
        if (Mc.screen() instanceof HudEditorScreen) return; // the editor draws previews itself
        // the menu is see-through: modules drawn behind it showed through its rows as stray text
        if (Mc.screen() instanceof vantage.ui.MenuScreen) return;
        Font font = mc.font;
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        Theme.bakeSmall = true;
        try {
            renderModules(g, font, sw, sh);
        } finally {
            Theme.bakeSmall = false;
        }
    }

    private static void renderModules(Gfx g, Font font, int sw, int sh) {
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
