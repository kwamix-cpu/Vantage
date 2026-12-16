package vantage.remote;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import vantage.badge.Presence;
import vantage.badge.Roles;
import vantage.config.Prefs;

/**
 * Mod Mode: a "MOD MODE" line above a staff member's nametag, seen by every Vantage player. Staff are the owner,
 * manager, dev, admin and mod lists in roles.json. Whether it's on goes out with the check-in (see {@link Presence}),
 * and other clients only draw it for players who are staff in roles.json, so nobody else can show it.
 */
public final class ModMode {
    private ModMode() {}

    /** Built tags by role, colour and text. Render thread. */
    private static final java.util.Map<String, Component> TAGS = new java.util.HashMap<>();

    /** Each staff player's line and what it was made from. Render thread. */
    private record Made(Roles.Role role, Roles.ModTag style, Component tag) {}

    private static final java.util.Map<java.util.UUID, Made> MADE = new java.util.HashMap<>();

    /** True when you are staff and have Mod Mode on. */
    public static boolean active() {
        return Prefs.Updates.MOD_MODE.on() && Roles.isStaff(Roles.mine());
    }

    /** Turns Mod Mode on or off and tells the check-in server straight away. */
    public static void set(boolean on) {
        Prefs.Updates.MOD_MODE.set(on);
        vantage.config.Settings.save();
        Presence.soon();
    }

    /** The player with this entity id, or null. Render thread. */
    public static Player player(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getEntity(entityId) instanceof Player p ? p : null;
    }

    /** The Mod Mode line for a player, or null when they're not in Mod Mode (or not staff). Render thread. */
    public static Component tagFor(Player p) {
        Minecraft mc = Minecraft.getInstance();
        if (p == null || !Prefs.Tweaks.ROLE_BADGES.on()) return null;
        boolean on = p == mc.player ? active() : Presence.isMod(p.getUUID());
        if (!on) return null;
        Roles.Role r = Roles.roleOf(p);
        if (!Roles.isStaff(r)) return null;
        Roles.ModTag style = Roles.modTag(p.getName().getString());
        // 1.3.7-beta.4: asked for every staff nametag every frame, so the line they had last frame comes straight back
        Made last = MADE.get(p.getUUID());
        if (last != null && last.role == r && last.style == style) return last.tag;
        String text = style != null ? style.text() : "MOD MODE";
        int color = style != null && style.color() >= 0 ? style.color() : r.color;
        String key = r.ordinal() + ":" + color + ":" + text;
        Component t = TAGS.get(key);
        if (t == null) {
            if (TAGS.size() > 64) TAGS.clear();
            t = Component.empty().append(Roles.badge(r)).append(" ")
                    .append(Component.literal(text).withStyle(Style.EMPTY.withColor(color).withBold(true)));
            TAGS.put(key, t);
        }
        if (MADE.size() > 256) MADE.clear();
        MADE.put(p.getUUID(), new Made(r, style, t));
        return t;
    }

    /** The line to draw above a player's nametag (by entity id), or null for none. Render thread. */
    public static Component tag(int entityId) {
        return tagFor(player(entityId));
    }

    /** Players whose Mod Mode line went inside a server's text display tag just now (UUID to time). */
    private static final java.util.Map<java.util.UUID, Long> inDisplay = new java.util.HashMap<>();

    /** The Mod Mode line was put on the top line of this player's server-made text display tag. Render thread. */
    public static void markInDisplay(Player p) {
        if (inDisplay.size() > 512) inDisplay.clear();
        inDisplay.put(p.getUUID(), System.currentTimeMillis());
    }

    /**
     * When the game doesn't draw a player's own nametag (servers that hide it to draw their own, or yourself in third
     * person): should the Mod Mode line still be drawn above them? Not when it's already in the server's text display
     * tag, and not over invisible players.
     */
    public static boolean drawWithoutName(Player p) {
        Minecraft mc = Minecraft.getInstance();
        if (Prefs.Tweaks.HIDE_NAMETAGS.on() || (p != mc.player && p.isInvisible())) return false;
        Long t = inDisplay.get(p.getUUID());
        return t == null || System.currentTimeMillis() - t > 1000;
    }

    /** Lines to lift the Mod Mode line by when the game's nametag is hidden: one over a server-made armour stand tag. */
    public static int linesUp(Player p) {
        return vantage.badge.ServerTags.hasServerTag(p) ? 1 : 0;
    }
}
