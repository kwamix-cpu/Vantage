package vantage.ui.pages;

import net.minecraft.client.gui.Font;
import vantage.Vantage;
import vantage.config.BoolOption;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.hud.Hud;
import vantage.hud.HudEditorScreen;
import vantage.hud.HudModule;
import vantage.compat.Mc;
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
 * Every Vantage mod as a card, like KwamiX's mod menu mockup (1.3.4-beta.11): the HUD elements and the
 * features you switch on and off (crosshair, hit sounds, toggle sprint...). Category tabs across the top;
 * each card has its switch, what it does, whether it's on, an Options button and its key. Click a card to
 * set it up in the config panel on the right.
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

    static final String COMBAT = "Combat", HUD = "HUD", COACHING = "Coaching", VISUALS = "Visuals", UTILITIES = "Utilities";
    static final String[] CATS = {COMBAT, HUD, COACHING, VISUALS, UTILITIES};

    private static List<Mod> mods;

    static List<Mod> mods() {
        if (mods != null) return mods;
        List<Mod> m = new ArrayList<>();
        for (HudModule h : List.of(Hud.PANEL, Hud.SUMMARY, Hud.DIRECTION, Hud.COMBO, Hud.HIT, Hud.REACH, Hud.HITREG, Hud.CPS)) m.add(hud(h, COMBAT));
        m.add(feature("Hit sounds", "A sound for each hit, picked per hit tier", COMBAT, Theme.Icon.SWORD, Prefs.Combat.HIT_SOUNDS,
                () -> Pages.COMBAT, null, Prefs.Combat.HIT_SOUNDS));
        m.add(feature("Optimizer", "Keeps TCP_NODELAY on for your own connection", COMBAT, Theme.Icon.BOLT, Prefs.HitReg.TCP_NODELAY,
                () -> Pages.HITREG, null, Prefs.HitReg.TCP_NODELAY));
        for (HudModule h : List.of(Hud.COACH, Hud.HITMAP, Hud.AIMANGLE, Hud.PROFILE)) m.add(hud(h, COACHING));
        m.add(feature("Coach chat", "The coach's tips in your chat", COACHING, Theme.Icon.BULB, Prefs.Coach.CHAT,
                () -> Pages.COACH, null, Prefs.Coach.CHAT, Prefs.Coach.MODE, Prefs.Coach.AUTO_MODE, Prefs.Coach.SOUND));
        m.add(feature("Opponent reminders", "Their tag, record and note when you meet again", COACHING, Theme.Icon.PEOPLE, Prefs.Opponents.REMINDERS,
                () -> Pages.PROFILE, null, Prefs.Opponents.REMINDERS));
        for (HudModule h : List.of(Hud.KEYS, Hud.ARMOR, Hud.EFFECTS, Hud.FPS, Hud.COORDS, Hud.SPEED, Hud.SPRINT, Hud.DAY,
                Hud.CLOCK, Hud.PLAYTIME, Hud.SERVER, Hud.MEMORY, Hud.WATERMARK)) m.add(hud(h, HUD));
        m.add(feature("Custom crosshair", "Your own crosshair, coloured by what you aim at", VISUALS, Theme.Icon.CROSSHAIR, Prefs.Crosshair.ENABLED,
                () -> Pages.CROSSHAIR, () -> Vantage.keyName(Vantage.crosshairKey()), Prefs.Crosshair.ENABLED, Prefs.Crosshair.HIT_FLASH, Prefs.Crosshair.SCALE_WITH_GUI));
        m.add(feature("Damage tint", "Change the red flash when something's hurt", VISUALS, Theme.Icon.POTION, Prefs.Tweaks.TINT,
                () -> Pages.TWEAKS, null, Prefs.Tweaks.TINT, Prefs.Tweaks.TINT_COLOR, Prefs.Tweaks.TINT_OPACITY));
        m.add(feature("Hitbox colours", "Recolour F3 + B hitboxes", VISUALS, Theme.Icon.HUD, Prefs.Tweaks.HITBOX,
                () -> Pages.TWEAKS, null, Prefs.Tweaks.HITBOX, Prefs.Tweaks.HITBOX_COLOR, Prefs.Tweaks.HITBOX_TARGET, Prefs.Tweaks.HITBOX_HURT));
        m.add(feature("Own nametag", "See your nametag in third person", VISUALS, Theme.Icon.PEOPLE, Prefs.Tweaks.OWN_NAMETAG,
                () -> Pages.TWEAKS, null, Prefs.Tweaks.OWN_NAMETAG));
        m.add(feature("Hide nametags", "Hide the names above players and mobs", VISUALS, Theme.Icon.PEOPLE, Prefs.Tweaks.HIDE_NAMETAGS,
                () -> Pages.TWEAKS, null, Prefs.Tweaks.HIDE_NAMETAGS));
        m.add(feature("Time changer", "Pick the time of day you see", VISUALS, Theme.Icon.SUN, Prefs.Tweaks.TIME,
                () -> Pages.TWEAKS, null, Prefs.Tweaks.TIME, Prefs.Tweaks.TIME_OF_DAY, Prefs.Tweaks.REAL_TIME));
        m.add(feature("Toggle sprint", "Sprint without holding the key", UTILITIES, Theme.Icon.BOLT, Prefs.Tweaks.TOGGLE_SPRINT,
                () -> Pages.TWEAKS, () -> Vantage.keyName(vantage.tweaks.Tweaks.sprintKey()), Prefs.Tweaks.TOGGLE_SPRINT));
        m.add(feature("Toggle sneak", "Sneak without holding the key", UTILITIES, Theme.Icon.BOLT, Prefs.Tweaks.TOGGLE_SNEAK,
                () -> Pages.TWEAKS, () -> Vantage.keyName(vantage.tweaks.Tweaks.sneakKey()), Prefs.Tweaks.TOGGLE_SNEAK, Prefs.Tweaks.SNEAK_OFF_FLYING));
        m.add(feature("Chat stacking", "Repeated messages stack into one line", UTILITIES, Theme.Icon.LIST, Prefs.Tweaks.STACK_CHAT,
                () -> Pages.TWEAKS, null, Prefs.Tweaks.STACK_CHAT));
        m.add(feature("Clean scoreboard", "Hide the red numbers on the sidebar", UTILITIES, Theme.Icon.LIST, Prefs.Tweaks.HIDE_SCORES,
                () -> Pages.TWEAKS, null, Prefs.Tweaks.HIDE_SCORES));
        mods = m;
        return m;
    }

    private static Mod hud(HudModule h, String cat) {
        List<Option<?>> o = new ArrayList<>(List.of(h.scale, h.color, h.background, h.opacity));
        o.addAll(h.ownOptions());
        return new Mod(h.name, h.description, cat, h.icon(), h.enabled, h, () -> new ModulePage(h), o, null);
    }

    private static Mod feature(String name, String desc, String cat, Theme.Icon icon, BoolOption on, Supplier<Page> page,
                               Supplier<String> key, Option<?>... options) {
        List<Option<?>> o = new ArrayList<>();
        for (Option<?> x : options) if (x != on) o.add(x);
        return new Mod(name, desc, cat, icon, on, null, page, o, key);
    }

    public static int enabledCount() {
        int n = 0;
        for (Mod m : mods()) if (m.on.on()) n++;
        return n;
    }

    public static int total() { return mods().size(); }

    // ------------------------------------------------------------------ page

    private static int tab;
    private static Mod selected;

    @Override public String title() { return "Mods"; }

    @Override public Theme.Icon icon() { return Theme.Icon.HUD; }

    @Override public String subtitle() { return "Flip a switch to turn a mod on or off · click a card to set it up"; }

    @Override public String badge() { return String.valueOf(total()); }

    @Override public List<String> tabs() {
        List<String> t = new ArrayList<>();
        t.add("All mods [" + total() + "]");
        t.add("Enabled [" + enabledCount() + "]");
        for (String c : CATS) {
            int n = 0;
            for (Mod m : mods()) if (m.cat.equals(c)) n++;
            t.add(c + " [" + n + "]");
        }
        return t;
    }

    @Override public int selectedTab() { return tab; }

    @Override public void selectTab(int i) { tab = i; }

    private static boolean shows(Mod m) {
        if (tab == 0) return true;
        if (tab == 1) return m.on.on();
        return m.cat.equals(CATS[Math.min(CATS.length - 1, tab - 2)]);
    }

    @Override public void build(MenuScreen s, Layout l) {
        List<Widget> cards = new ArrayList<>();
        for (Mod m : mods()) if (shows(m)) cards.add(new Card(m, s));
        if (selected == null && !mods().isEmpty()) selected = mods().get(0);
        if (cards.isEmpty()) {
            l.add(new Widgets.Note(() -> "Nothing is switched on here yet. Pick All mods to see everything."));
            return;
        }
        l.grid(l.width() >= 620 ? 4 : l.width() >= 360 ? 3 : 2, cards);
    }

    @Override public int sideWidth() { return 184; }

    @Override public void buildSide(MenuScreen s, Layout l) {
        Mod m = selected != null ? selected : mods().get(0);
        l.add(new Widgets.Heading("Mod config: " + m.name, null));
        l.add(new Preview(m));
        if (m.module != null) {
            l.row(new Widgets.Button("Edit layout", Theme.Icon.MOVE, true, () -> Mc.setScreen(new HudEditorScreen(s))),
                    new Widgets.Button("Settings", Theme.Icon.GEAR, false, () -> s.open(m.page.get())));
        } else {
            l.add(new Widgets.Button("All " + m.page.get().title() + " settings", Theme.Icon.GEAR, true, () -> s.open(m.page.get())));
            l.add(Widgets.compact(m.on));
        }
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
            List<String> lines = Theme.wrap(c.font, m.desc, w - 12);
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
            try {
                m.draw(c.g, f, true);
            } catch (RuntimeException e) {
                // a module that needs the game world for its preview: just leave it empty
            } finally {
                c.g.pop();
            }
        }
    }

    // ------------------------------------------------------------------ a mod card

    static final class Card extends Widget {
        static final java.util.Map<Mod, Float> ANIM = new java.util.HashMap<>();
        final Mod m;
        final MenuScreen s;
        float anim;

        Card(Mod m, MenuScreen s) {
            super(60);
            this.m = m;
            this.s = s;
            this.anim = ANIM.getOrDefault(m, m.on.on() ? 1f : 0f);
        }

        int switchX() { return x + w - 7 - 24; }

        boolean overSwitch(Ctx c) { return Theme.inside(c.mx, c.my, switchX() - 4, y + 2, 32, 18); }

        int optX() { return x + 6; }

        int optY() { return y + h - 17; }

        boolean overOptions(Ctx c) { return Theme.inside(c.mx, c.my, optX(), optY(), 46, 12); }

        @Override public void render(Ctx c) {
            boolean on = m.on.on(), sel = m == selected, hot = over(c), swHot = overSwitch(c);
            anim += ((on ? 1 : 0) - anim) * Math.min(1, c.dt * 14);
            ANIM.put(m, anim);
            int fill = sel ? Theme.alpha(Theme.accent(), 0x22) : hot ? Theme.ROW_HOVER : Theme.ROW;
            int border = sel ? Theme.alpha(Theme.accent(), 0xC0) : hot ? Theme.BORDER_HOT : Theme.BORDER;
            Theme.frame(c.g, x, y, w, h, fill, border);
            if (sel) Theme.boxPart(c.g, x, y, w, h, Theme.alpha(Theme.accent(), 0x30), x + 1, y + 1, x + w - 1, y + 2);

            // icon in a small tinted square, the name, the switch
            Theme.box(c.g, x + 6, y + 6, 13, 13, on ? Theme.alpha(Theme.accent(), 0x38) : 0x30FFFFFF);
            Theme.icon(c.g, m.icon, x + 8, y + 8, on ? Theme.accentSoft() : Theme.DIM);
            Theme.text(c.g, c.font, Theme.fit(c.font, m.name, switchX() - 6 - (x + 23)), x + 23, y + 8, on ? Theme.TEXT : Theme.LABEL);
            Widgets.switchKnob(c.g, switchX(), y + 7, anim, true);

            // what it does, then whether it's on
            float sc = Theme.smallScale(c.g);
            Theme.small(c.g, c.font, Theme.fit(c.font, m.desc, Math.round((w - 12) / sc)), x + 6, y + 23, Theme.DIM);
            int dot = on ? Theme.GOOD : Theme.DIM;
            Theme.dot(c.g, x + 9, y + 35, 2, dot);
            Theme.small(c.g, c.font, on ? "ENABLED" : "DISABLED", x + 14, y + 33, on ? Theme.mix(Theme.GOOD, 0xFFFFFFFF, 0.2f) : Theme.DIM);

            // Options, and the key on the right
            boolean oh = overOptions(c);
            Theme.frame(c.g, optX(), optY(), 46, 12, oh ? Theme.ROW_HOVER : Theme.CONTROL, oh ? Theme.BORDER_HOT : Theme.BORDER);
            Theme.icon(c.g, Theme.Icon.GEAR, optX() + 3, optY() + 2, oh ? Theme.accentSoft() : Theme.LABEL);
            Theme.small(c.g, c.font, "Options", optX() + 13, optY() + 3, Theme.TEXT);
            String k = m.key != null ? m.key.get() : null;
            String tag = m.key == null ? null : "[" + (k == null ? "NONE" : k.toUpperCase(java.util.Locale.ROOT)) + "]";
            if (tag != null) {
                int tw = Math.round(Theme.width(c.font, tag) * sc) + 6;
                Theme.frame(c.g, x + w - 6 - tw, optY(), tw, 12, 0x30000000, Theme.BORDER);
                Theme.small(c.g, c.font, tag, x + w - 3 - tw, optY() + 3, Theme.LABEL);
            } else if (m.module != null) {
                String a = m.module.anchor.text();
                Theme.small(c.g, c.font, a, x + w - 6 - Math.round(Theme.width(c.font, a) * sc), optY() + 3, Theme.DIM);
            }
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            clickSound();
            if (overSwitch(c)) { m.on.toggle(); s.requestRebuild(); return true; }
            if (overOptions(c)) { s.open(m.page.get()); return true; }
            selected = m;
            s.requestRebuild();
            return true;
        }

        @Override public String tooltip(Ctx c) {
            if (overSwitch(c)) return (m.on.on() ? "Click to turn off " : "Click to turn on ") + m.name.toLowerCase();
            if (overOptions(c)) return "All of " + m.name + "'s settings";
            return null;
        }
    }
}
