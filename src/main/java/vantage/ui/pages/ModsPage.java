package vantage.ui.pages;

import net.minecraft.client.gui.Font;
import vantage.config.BoolOption;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.hud.Hud;
import vantage.hud.HudModule;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The HUD page (1.3.4-beta.12): every HUD element as a card, the same ones Edit layout moves. Each card has
 * its switch and an Options button; click a card for its settings.
 */
public final class ModsPage extends Page {
    /** One mod on the page: a HUD element or a feature with its own on/off option. */
    public static final class Mod {
        final String name, desc, cat;
        final Theme.Icon icon;
        final BoolOption on;
        final HudModule module;                 // null for a feature
        final Supplier<Page> page;              // its full settings
        final List<Option<?>> options;          // what the config panel shows
        final Supplier<String> key;             // its keybind, or null

        /** The owner's name for a custom element, else the built-in one. */
        String shownName() { return module != null ? module.displayName() : name; }

        String shownDesc() { return module != null ? module.displayDescription() : desc; }

        Mod(String name, String desc, String cat, Theme.Icon icon, BoolOption on, HudModule module, Supplier<Page> page,
            List<Option<?>> options, Supplier<String> key) {
            this.name = name;
            this.desc = desc;
            this.cat = cat;
            this.icon = icon;
            this.on = on;
            this.module = module;
            this.page = page;
            this.options = options;
            this.key = key;
        }
    }

    static final String COMBAT = "Combat", COACHING = "Coaching", INFO = "Info", GAME = "Game";
    static final String[] CATS = {COMBAT, COACHING, INFO, GAME};

    private static List<Mod> mods;

    /** Every HUD element: the same list Edit layout moves around. */
    static List<Mod> mods() {
        if (mods != null) return mods;
        List<HudModule> combat = List.of(Hud.PANEL, Hud.SUMMARY, Hud.DIRECTION, Hud.COMBO, Hud.HIT, Hud.REACH, Hud.HITREG, Hud.CPS);
        List<HudModule> coaching = List.of(Hud.COACH, Hud.HITMAP, Hud.AIMANGLE, Hud.PROFILE);
        List<Mod> m = new ArrayList<>();
        for (HudModule h : Hud.MODULES) m.add(hud(h, combat.contains(h) ? COMBAT : coaching.contains(h) ? COACHING : INFO));
        // 1.3.4-beta.13: what changes how the game looks, each with its own card (the Tweaks page before)
        m.add(game("Crosshair", "Your own crosshair, coloured by what you aim at", Theme.Icon.CROSSHAIR, Prefs.Crosshair.ENABLED, () -> Pages.CROSSHAIR));
        m.add(game("Nametags", "Size, background, health and ping, badges, tiers, nick hider", Theme.Icon.PEOPLE, null,
                NametagsPage::new));
        m.add(game("Performance", "FPS boost and the Optimizer, in Settings", Theme.Icon.BOLT, null,
                () -> Pages.SETTINGS.at(SettingsPage.PERFORMANCE)));
        m.add(game("Time & Weather", "The time and weather only you see", Theme.Icon.SUN, Prefs.Tweaks.TIME,
                () -> new OptionsPage("Time & Weather", Theme.Icon.SUN, "only you see it", Prefs.Tweaks.TIME, Prefs.Tweaks.TIME_OF_DAY,
                        Prefs.Tweaks.REAL_TIME, Prefs.Tweaks.WEATHER, Prefs.Tweaks.WEATHER_STRENGTH)));
        m.add(game("Hitboxes", "Colours for F3 + B hitboxes", Theme.Icon.HUD, Prefs.Tweaks.HITBOX,
                () -> new OptionsPage("Hitboxes", Theme.Icon.HUD, "turn them on with F3 + B", Prefs.Tweaks.HITBOX, Prefs.Tweaks.HITBOX_COLOR,
                        Prefs.Tweaks.HITBOX_TARGET, Prefs.Tweaks.HITBOX_HURT, Prefs.Tweaks.HITBOX_EYES)));
        m.add(game("Chat", "Repeated messages stack into one line", Theme.Icon.LIST, Prefs.Tweaks.STACK_CHAT,
                () -> new OptionsPage("Chat", Theme.Icon.LIST, null, Prefs.Tweaks.STACK_CHAT)));
        m.add(game("Instant sounds", "Mace smash and anchor charge sounds without waiting for your ping", Theme.Icon.BOLT, null,
                () -> new OptionsPage("Instant sounds", Theme.Icon.BOLT, "sound only, nothing sent", Prefs.Tweaks.INSTANT_MACE, Prefs.Tweaks.INSTANT_ANCHOR)));
        m.add(game("Scoreboard", "Hide the red numbers on the sidebar", Theme.Icon.LIST, Prefs.Tweaks.HIDE_SCORES,
                () -> new OptionsPage("Scoreboard", Theme.Icon.LIST, null, Prefs.Tweaks.HIDE_SCORES)));
        m.add(game("Damage tint", "The flash when something takes damage", Theme.Icon.POTION, Prefs.Tweaks.TINT,
                () -> new OptionsPage("Damage tint", Theme.Icon.POTION, null, Prefs.Tweaks.TINT, Prefs.Tweaks.TINT_COLOR, Prefs.Tweaks.TINT_OPACITY)));
        mods = m;
        return m;
    }

    private static Mod hud(HudModule h, String cat) {
        List<Option<?>> o = new ArrayList<>(List.of(h.scale, h.color, h.background, h.opacity));
        o.addAll(h.ownOptions());
        return new Mod(h.name, h.description, cat, h.icon(), h.enabled, h, () -> new ModulePage(h), o, null);
    }

    private static Mod game(String name, String desc, Theme.Icon icon, BoolOption on, Supplier<Page> page) {
        return new Mod(name, desc, GAME, icon, on, null, page, List.of(), null);
    }

    public static int enabledCount() {
        int n = 0;
        for (Mod m : mods()) if (m.on != null && m.on.on() && listed(m)) n++;
        return n;
    }

    /** Custom text slots the owner hasn't written aren't counted or shown. */
    static boolean listed(Mod m) { return m.module == null || m.module.listed(); }

    public static int total() {
        int n = 0;
        for (Mod m : mods()) if (listed(m)) n++;
        return n;
    }

    // ------------------------------------------------------------------ page

    private static int tab;
    private static Mod selected;

    @Override public String title() { return "HUD"; }

    @Override public Theme.Icon icon() { return Theme.Icon.HUD; }

    @Override public String badge() { return String.valueOf(total()); }

    @Override public List<String> tabs() {
        List<String> t = new ArrayList<>();
        t.add("All [" + total() + "]");
        t.add("Enabled [" + enabledCount() + "]");
        for (String c : CATS) {
            int n = 0;
            for (Mod m : mods()) if (m.cat.equals(c) && listed(m)) n++;
            t.add(c + " [" + n + "]");
        }
        return t;
    }

    @Override public int selectedTab() { return tab; }

    @Override public void selectTab(int i) { tab = i; }

    private static boolean shows(Mod m) {
        if (tab == 0) return true;
        if (tab == 1) return m.on != null && m.on.on();
        return m.cat.equals(CATS[Math.min(CATS.length - 1, tab - 2)]);
    }

    @Override public void build(MenuScreen s, Layout l) {
        List<Widget> cards = new ArrayList<>();
        for (Mod m : vantage.ui.MenuEdits.sort("hud", mods(), x -> x.name))
            if (shows(m) && !vantage.ui.MenuEdits.gone("hud:" + m.name) && (m.module == null || m.module.listed())) cards.add(new Card(m, s));
        if (selected == null && !mods().isEmpty()) selected = mods().get(0);
        if (cards.isEmpty()) {
            l.add(new Widgets.Note(() -> "Nothing is on yet."));
            return;
        }
        l.grid(l.width() >= 560 ? 4 : l.width() >= 380 ? 3 : 2, cards);
    }

    @Override public int sideWidth() { return 0; }

    @Override public void buildSide(MenuScreen s, Layout l) {
        Mod m = selected != null ? selected : mods().get(0);
        l.add(new Widgets.Heading(m.shownName(), null));
        l.add(new Preview(m));
        l.add(Widgets.compact(m.on));
        for (Option<?> o : m.options) l.add(Widgets.compact(o));
    }

    // ------------------------------------------------------------------ the config panel's preview

    /** What the selected mod looks like: a HUD element's own drawing, or the feature's icon and what it does. */
    static final class Preview extends Widget {
        final Mod m;

        Preview(Mod m) {
            super(64);
            this.m = m;
        }

        @Override public void render(Ctx c) {
            Theme.frame(c.g, x, y, w, h, 0x50000000, Theme.BORDER);
            if (m.module != null) {
                Tile.preview(c, m.module, x, y, w, h);
                return;
            }
            Theme.gradientBox(c.g, x + w / 2 - 12, y + 10, 24, 24, Theme.mix(Theme.accent(), 0xFF0F1620, 0.3f), Theme.mix(Theme.accent2(), 0xFF0F1620, 0.3f));
            c.g.push();
            c.g.translate(x + w / 2 - 8, y + 14);
            c.g.scale(2, 2);
            Theme.icon(c.g, m.icon, 0, 0, 0xFFFFFFFF);
            c.g.pop();
            List<String> lines = Theme.wrap(c.font, m.shownDesc(), w - 12);
            for (int i = 0; i < Math.min(2, lines.size()); i++) Theme.smallCentered(c.g, c.font, lines.get(i), x + w / 2, y + 40 + i * 9, Theme.LABEL);
        }
    }

    /** Draws a HUD module scaled to fit a box. Never lets a drawing error break the menu. */
    static final class Tile {
        static void preview(Widget.Ctx c, HudModule m, int px, int py, int pw, int ph) {
            Font f = c.font;
            int mw, mh;
            try {
                mw = Math.max(1, m.width(f));
                mh = Math.max(1, m.height(f));
            } catch (RuntimeException e) {
                return;
            }
            float sc = Math.min(1.5f, Math.min((pw - 12) / (float) mw, (ph - 12) / (float) mh));
            float dx = px + (pw - mw * sc) / 2f, dy = py + (ph - mh * sc) / 2f;
            c.g.push();
            c.g.translate(Math.round(dx), Math.round(dy));
            c.g.scale(sc, sc);
            vantage.ui.MenuEdits.hud(true);
            try {
                m.draw(c.g, f, true);
            } catch (RuntimeException e) {
                // a module that needs the game world for its preview: just leave it empty
            } finally {
                vantage.ui.MenuEdits.hud(false);
                c.g.pop();
            }
        }
    }

    // ------------------------------------------------------------------ a mod card

    static final class Card extends Widget implements vantage.ui.Movable {
        static final java.util.Map<Mod, Float> ANIM = new java.util.HashMap<>();
        final Mod m;
        final MenuScreen s;
        float anim;

        Card(Mod m, MenuScreen s) {
            super(58);
            this.m = m;
            this.s = s;
            this.anim = ANIM.getOrDefault(m, m.on != null && m.on.on() ? 1f : 0f);
        }

        @Override public String moveGroup() { return "hud"; }

        @Override public String moveKey() { return m.name; }

        int switchX() { return x + w - 12 - 24; }

        boolean overSwitch(Ctx c) { return Theme.inside(c.mx, c.my, switchX() - 4, y + 6, 32, 20); }

        int optX() { return x + 10; }

        int optY() { return y + h - 24; }

        boolean overOptions(Ctx c) { return Theme.inside(c.mx, c.my, optX(), optY(), 58, 14); }

        @Override public void render(Ctx c) {
            boolean on = m.on == null || m.on.on(), hot = over(c);
            anim += ((on ? 1 : 0) - anim) * Math.min(1, c.dt * 14);
            ANIM.put(m, anim);
            Theme.frame(c.g, x, y, w, h, hot ? Theme.ROW_HOVER : Theme.ROW, hot ? Theme.BORDER_HOT : Theme.BORDER);

            // icon in a tinted square, the name, the switch; Options under them
            Theme.box(c.g, x + 10, y + 9, 18, 18, on ? Theme.alpha(Theme.accent(), 0x38) : 0x24FFFFFF);
            Theme.icon(c.g, m.icon, x + 15, y + 14, on ? Theme.accentSoft() : Theme.DIM);
            vantage.ui.MenuEdits.key("hud:" + m.name);
            Theme.text(c.g, c.font, Theme.fit(c.font, m.shownName(), (m.on != null ? switchX() - 8 : x + w - 10) - (x + 36)), x + 36, y + 14, on ? Theme.TEXT : Theme.LABEL);
            if (m.on != null) Widgets.switchKnob(c.g, switchX(), y + 12, anim, true);
            boolean oh = overOptions(c);
            Theme.frame(c.g, optX(), optY(), 58, 14, oh ? Theme.ROW_HOVER : Theme.CONTROL, oh ? Theme.BORDER_HOT : Theme.BORDER);
            Theme.icon(c.g, Theme.Icon.GEAR, optX() + 5, optY() + 3, oh ? Theme.accentSoft() : Theme.LABEL);
            vantage.ui.MenuEdits.key(null);
            Theme.small(c.g, c.font, "Options", optX() + 17, optY() + 4, Theme.TEXT);
            if (vantage.ui.MenuEdits.hidden("hud:" + m.name)) {
                Theme.box(c.g, x, y, w, h, 0xA0000000);
                Theme.small(c.g, c.font, "HIDDEN", x + w - 34, y + h - 12, Theme.WARN);
            }
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            clickSound();
            if (m.on != null && overSwitch(c)) { m.on.toggle(); s.requestRebuild(); return true; }
            s.open(m.page.get());
            return true;
        }

        @Override public String tooltip(Ctx c) {
            if (m.on != null && overSwitch(c)) return (m.on.on() ? "Click to turn off " : "Click to turn on ") + m.shownName().toLowerCase();
            return m.shownDesc();
        }
    }
}
