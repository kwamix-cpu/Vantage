package vantage.ui.pages;

import vantage.combat.HitQuality;
import vantage.combat.HitSounds;
import vantage.config.Prefs;
import vantage.hud.HudEvents;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

/** How fights are tracked and reported, and the colour and sound of each hit tier. */
public final class CombatPage extends Page {
    @Override public String title() { return "Combat"; }

    @Override public Theme.Icon icon() { return Theme.Icon.SWORD; }

    @Override public String subtitle() { return "Fight tracking, jump resets and where your stats show up"; }

    @Override public void build(MenuScreen s, Layout l) {
        // two columns: fights and jump resets on the left, where stats show up on the right
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Fights", "when they end and how hits count");
        a.add(Widgets.option(Prefs.Combat.FIGHT_END));
        a.add(Widgets.option(Prefs.Combat.COMBO_TIMEOUT));
        a.add(Widgets.option(Prefs.Combat.THREE_BLOCK));
        a.end();

        a.card("Jump resets");
        a.add(Widgets.option(Prefs.Combat.RESET_WINDOW_MS));
        a.add(Widgets.option(Prefs.Combat.RESET_CHAT));
        a.end();

        b.card("Stats output", "where your numbers show up");
        b.add(Widgets.option(Prefs.Combat.DISPLAY));
        b.add(Widgets.option(Prefs.Combat.CHAT_SUMMARY));
        b.add(Widgets.option(Prefs.Combat.CHAT_PER_HIT));
        b.end();

        b.card("Hit colours and sounds", "now on the Crosshair page");
        b.add(new Widgets.ActionRow("Hit tier colours and sounds", "The colour and sound of each hit tier", "Open", false,
                () -> s.open(Pages.CROSSHAIR)));
        l.join(a, b);
    }

    /** One tier: name in its colour, colour swatch, sound, and a test button. */
    static final class TierRow extends Widget {
        final HitQuality q;

        TierRow(HitQuality q) {
            super(26);
            this.q = q;
        }

        int swatchX() { return x + w - 182; }
        int soundX() { return x + w - 160; }
        int testX() { return x + w - 52; }

        @Override public void render(Ctx c) {
            Theme.card(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER), hover > 0.5f);
            Theme.leftEdge(c.g, x, y, w, h, 2, q.color());
            Theme.text(c.g, c.font, q.label, x + 8, y + 5, q.color());
            Theme.text(c.g, c.font, q.threeBlock() ? "Perfect hit" : q == HitQuality.WEAK ? "Uncharged swing" : "Charged hit",
                    x + 8, y + 15, Theme.DIM);
            int by = y + 5;
            Theme.box(c.g, swatchX() - 1, by - 1, 18, 18, Theme.TEXT);
            Theme.box(c.g, swatchX(), by, 16, 16, q.color());
            int si = q.sound();
            Theme.box(c.g, soundX(), by, 102, 16, Theme.inside(c.mx, c.my, soundX(), by, 102, 16) ? Theme.ROW_HOVER : si == 0 ? Theme.CONTROL : Theme.fade(Theme.accent(), 0.6f));
            Theme.centered(c.g, c.font, "♪ " + Prefs.Tiers.SOUND_NAMES[si], soundX() + 51, by + 4, Theme.TEXT);
            Theme.box(c.g, testX(), by, 44, 16, Theme.inside(c.mx, c.my, testX(), by, 44, 16) ? Theme.ROW_HOVER : Theme.CONTROL);
            Theme.centered(c.g, c.font, "Test", testX() + 22, by + 4, Theme.TEXT);
        }

        @Override public boolean click(Ctx c, int b) {
            int i = q.ordinal(), by = y + 5;
            if (Theme.inside(c.mx, c.my, swatchX(), by, 16, 16)) {
                c.screen.openPopover(new Widgets.ColorPopover(Prefs.Tiers.COLOR[i], swatchX() + 16, c.screen.screenY(by + 18)));
                clickSound();
                return true;
            }
            if (Theme.inside(c.mx, c.my, soundX(), by, 102, 16)) {
                if (b == 1) Prefs.Tiers.SOUND[i].previous(); else Prefs.Tiers.SOUND[i].next();
                HitSounds.play(q.sound(), q.pitch);
                return true;
            }
            if (Theme.inside(c.mx, c.my, testX(), by, 44, 16)) {
                HitSounds.play(q.sound(), q.pitch);
                HudEvents.hit(q, q.threeBlock() ? 3.02 : 2.71);
                return true;
            }
            return false;
        }

        @Override public String tooltip(Ctx c) {
            if (Theme.inside(c.mx, c.my, soundX(), y + 5, 102, 16)) return "Click for the next sound, right-click for the previous one";
            return null;
        }
    }
}
