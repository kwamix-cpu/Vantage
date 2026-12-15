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

    /** When the HUD was last drawn, to notice hitches (HUD caching). */
    private static long lastFrame;

    private static void renderModules(Gfx g, Font font, int sw, int sh) {
        stack(font, sw, sh, false);
        int hz = Prefs.Performance.hudRefreshHz();
        long now = System.nanoTime(), maxAge = hz <= 0 ? 0 : 1_000_000_000L / hz;
        // after a hitch (a resource reload swaps fonts and textures), nothing from before it is reused
        if (now - lastFrame > 100_000_000L) maxAge = 0;
        lastFrame = now;
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        for (HudModule m : MODULES) {
            if (!m.enabled.on() || !m.active()) continue;
            if (m == PANEL && !Prefs.Combat.hud()) continue;
            if (maxAge <= 0) {
                m.render(g, font, sw, sh, false);
                continue;
            }
            // HUD caching: reuse what this element drew last time while it's fresh and in the same place
            HudModule.Box b = m.bounds(font, sw, sh);
            long key = (((long) b.x() & 0xFFFF) << 48) ^ (((long) b.y() & 0xFFFF) << 32) ^ (((long) b.w() & 0xFFF) << 20)
                    ^ (((long) b.h() & 0xFFF) << 8) ^ Double.hashCode(scale) * 31L ^ ((long) sw * 7919 + sh);
            if (vantage.compat.HudCache.replay(g, m.cache, key, now, maxAge)) continue;
            m.cache = vantage.compat.HudCache.begin(m.cache, key, now);
            try {
                m.render(g, font, sw, sh, false);
            } finally {
                vantage.compat.HudCache.end();
            }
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
            if (!m.enabled.on() || !m.autoPlaced()) continue;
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
