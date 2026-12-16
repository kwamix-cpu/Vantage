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

    // 1.3.7-beta.4: lines the owner writes, sent live in client.json
    public static final CustomText CUSTOM1 = new CustomText(0), CUSTOM2 = new CustomText(1), CUSTOM3 = new CustomText(2), CUSTOM4 = new CustomText(3),
            CUSTOM5 = new CustomText(4), CUSTOM6 = new CustomText(5), CUSTOM7 = new CustomText(6), CUSTOM8 = new CustomText(7);

    public static final List<HudModule> MODULES = List.of(PANEL, HIT, COMBO, DIRECTION, REACH, CPS, HITREG, SUMMARY, COACH, HITMAP, AIMANGLE, PROFILE, KEYS, ARMOR, EFFECTS, FPS,
            COORDS, SPEED, CLOCK, DAY, MEMORY, SERVER, PLAYTIME, SPRINT, WATERMARK, CUSTOM1, CUSTOM2, CUSTOM3, CUSTOM4,
            CUSTOM5, CUSTOM6, CUSTOM7, CUSTOM8);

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

    /** When the HUD was last drawn, to notice hitches (HUD caching). */
    private static long lastFrame;

    private static void renderModules(Gfx g, Font font, int sw, int sh) {
        int hz = Prefs.Performance.HUD_PICTURE.on() ? Prefs.Performance.hudRefreshHz() : 0;
        long now = System.nanoTime(), maxAge = hz <= 0 ? 0 : 1_000_000_000L / hz;
        // after a hitch (a resource reload swaps fonts and textures), nothing from before it is reused
        boolean hitch = now - lastFrame > 100_000_000L;
        lastFrame = now;
        // 1.3.6-beta.23: the whole HUD as one picture, drawn again at the refresh rate and reused in between
        if (maxAge > 0 && vantage.compat.HudLayer.frame(g, maxAge, hitch, gg -> drawModules(gg, font, sw, sh))) return;
        drawModules(g, font, sw, sh);
    }

    private static void drawModules(Gfx g, Font font, int sw, int sh) {
        stack(font, sw, sh, false);
        for (HudModule m : MODULES) {
            if (!m.enabled.on() || !m.active()) continue;
            if (m == PANEL && !Prefs.Combat.hud()) continue;
            m.render(g, font, sw, sh, false);
        }
    }

    /** The gap between elements stacked in a corner. */
    private static final int STACK_GAP = 3;

    /**
     * Stacks every element still in its starting corner into a tidy column there, top corners downward and
     * bottom corners upward, in a fixed order (the watermark first). editor: lay out every shown element,
     * not only those active right now, so the editor shows where each will go.
     */
    public static void stack(Font f, int sw, int sh, boolean editor) {
        int[] run = {6, 0, 6, 0, 0, 0, -6, 0, -6};
        for (int i = -1; i < MODULES.size(); i++) {
            HudModule m = i < 0 ? WATERMARK : MODULES.get(i);
            if (i >= 0 && m == WATERMARK) continue;
            m.stackY = Integer.MIN_VALUE;
            if (!m.enabled.on() || !m.autoPlaced() || !m.listed()) continue;
            if (!editor && (!m.active() || (m == PANEL && !Prefs.Combat.hud()))) continue;
            int a = m.anchor.i(), h = Math.max(1, Math.round(m.height(f) * m.scaleF()));
            if (a < 3) { m.stackY = run[a]; run[a] += h + STACK_GAP; }
            else { m.stackY = run[a]; run[a] -= h + STACK_GAP; }
        }
    }

    public static void resetAllLayouts() {
        for (HudModule m : MODULES) m.resetLayout();
        Settings.save();
    }
}
