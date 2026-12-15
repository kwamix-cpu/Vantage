package vantage.ui.pages;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import vantage.badge.Roles;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.tweaks.NameTagStyle;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;

import java.util.UUID;

/** Nametags: a live preview, then how they look, what they show, Vantage badges and tiers, and the nick hider. */
final class NametagsPage extends Page {
    @Override public String title() { return "Nametags"; }

    @Override public Theme.Icon icon() { return Theme.Icon.PEOPLE; }

    @Override public String subtitle() { return "How names above players look, and what they show"; }

    @Override public void build(MenuScreen s, Layout l) {
        l.card("Preview", "changes as you edit");
        l.add(new Preview());
        l.end();

        Layout[] c = l.columns();
        card(c[0], "Look", null, Prefs.Tweaks.TAG_SCALE, Prefs.Tweaks.TAG_BG_OPACITY, Prefs.Tweaks.TAG_BG_COLOR,
                Prefs.Tweaks.TAG_SHADOW, Prefs.Tweaks.TAG_THROUGH_WALLS);
        card(c[0], "Show", null, Prefs.Tweaks.OWN_NAMETAG, Prefs.Tweaks.HIDE_NAMETAGS, Prefs.Tweaks.TAG_HEALTH, Prefs.Tweaks.TAG_PING);
        card(c[1], "Badges & tiers", "Vantage players", Prefs.Tweaks.ROLE_BADGES, Prefs.Tweaks.TAB_BADGES, Prefs.Tweaks.SHOW_TIERS,
                Prefs.Tweaks.TIER_SHOWN, Prefs.Tweaks.TIER_COLORS, Prefs.Tweaks.TIER_SEPARATOR, Prefs.Tweaks.SHARE_TIER,
                Prefs.Tweaks.CHECK_IN);
        card(c[1], "Nick hider", "only you see it", Prefs.Tweaks.NICK_HIDER, Prefs.Tweaks.NICK, Prefs.Tweaks.SERVER_NICK,
                Prefs.Tweaks.HIDE_SKIN);
        l.join(c);
    }

    private static void card(Layout l, String title, String hint, Option<?>... options) {
        l.card(title, hint);
        for (Option<?> o : options) l.add(Widgets.option(o));
        l.end();
    }

    /** A nametag drawn the way it will look in game, with your name, logo, an example tier and stats. */
    static final class Preview extends Widget {
        Preview() { super(64); }

        @Override public void render(Ctx c) {
            // a sky-like backdrop, so the box behind the name reads like it does in game
            c.g.fillGradient(x, y, x + w, y + h, 0xFF7FA6E0, 0xFF5E8F45);
            if (Prefs.Tweaks.HIDE_NAMETAGS.on()) {
                Theme.smallCentered(c.g, c.font, "Nametags are hidden", x + w / 2, y + h / 2 - 4, 0xFFFFFFFF);
                return;
            }
            Component tag = tag();
            float scale = 2f * NameTagStyle.scale();
            int tw = c.font.width(tag);
            scale = Math.min(scale, (w - 12) / (float) Math.max(1, tw));
            c.g.push();
            c.g.translate(x + w / 2f, y + h / 2f);
            c.g.scale(scale, scale);
            int left = -tw / 2, top = -4;
            int bg = NameTagStyle.background(0x40000000);
            if (bg != 0) c.g.fill(left - 1, top - 1, left + tw + 1, top + 9, bg);
            c.g.text(c.font, tag, left, top, 0xFFFFFFFF, NameTagStyle.shadow());
            c.g.pop();
        }

        private static Component tag() {
            Minecraft mc = Minecraft.getInstance();
            String name = mc.player != null ? mc.player.getName().getString() : mc.getUser().getName();
            UUID id = mc.player != null ? mc.player.getUUID() : null;
            MutableComponent m = Component.empty();
            if (Prefs.Tweaks.ROLE_BADGES.on()) {
                Roles.Role r = Roles.roleOf(id, name);
                if (r == null) r = Roles.Role.MEMBER;
                String tier = id != null ? vantage.badge.TierTags.shown(id) : null;
                if (tier == null && Prefs.Tweaks.SHOW_TIERS.on()) tier = "HT3"; // an example, until you have a skill tier
                m.append(Roles.label(r, tier));
            }
            m.append(Component.literal(name));
            return NameTagStyle.stats(m, Prefs.Tweaks.TAG_HEALTH.on() ? 20 : -1, 20f, Prefs.Tweaks.TAG_PING.on() ? 42 : -1);
        }
    }
}
