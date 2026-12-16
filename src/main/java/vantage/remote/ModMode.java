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

    private static final Component[] TAGS = new Component[Roles.Role.values().length];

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

    /** The line to draw above a player's nametag (by entity id), or null for none. Render thread. */
    public static Component tag(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !Prefs.Tweaks.ROLE_BADGES.on()) return null;
        Entity e = mc.level.getEntity(entityId);
        if (!(e instanceof Player p)) return null;
        boolean on = p == mc.player ? active() : Presence.isMod(p.getUUID());
        if (!on) return null;
        Roles.Role r = Roles.roleOf(p);
        if (!Roles.isStaff(r)) return null;
        Component t = TAGS[r.ordinal()];
        if (t == null) {
            TAGS[r.ordinal()] = t = Component.empty().append(Roles.badge(r)).append(" ")
                    .append(Component.literal("MOD MODE").withStyle(Style.EMPTY.withColor(r.color).withBold(true)));
        }
        return t;
    }
}
