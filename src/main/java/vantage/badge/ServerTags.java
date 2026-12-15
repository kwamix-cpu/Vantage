package vantage.badge;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Many servers hide the game's nametag and draw their own above each player: a text display or armour stand riding
 * the player (rank icon, name, ping...). The Vantage logo goes into that tag, in front of the name, and the game's
 * own tag stays without a logo so nobody shows two.
 */
public final class ServerTags {
    private ServerTags() {}

    /** Player UUID to the last time we drew a server tag for them. */
    private static final Map<UUID, Long> seen = new ConcurrentHashMap<>();
    private static final long FRESH_MS = 1500;

    /** The player this server-made tag belongs to, or null if it isn't one. */
    public static Player ownerOf(Entity tag, Component text) {
        if (tag == null || tag instanceof Player || text == null) return null;
        String plain = text.getString();
        if (plain.length() > 256) return null;
        String lower = plain.toLowerCase(Locale.ROOT);
        // riding the player (how most servers attach their tags), and showing their name
        for (Entity v = tag.getVehicle(); v != null; v = v.getVehicle()) {
            if (v instanceof Player p) return indexOfName(lower, p.getName().getString().toLowerCase(Locale.ROOT)) >= 0 ? p : null;
        }
        // not riding: a tag standing just above a player whose name it shows
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        for (Player p : mc.level.players()) {
            double dx = p.getX() - tag.getX(), dz = p.getZ() - tag.getZ(), dy = tag.getY() - p.getY();
            if (dx * dx + dz * dz > 1.0 || dy < 0.5 || dy > 4.0) continue;
            if (indexOfName(lower, p.getName().getString().toLowerCase(Locale.ROOT)) >= 0) return p;
        }
        return null;
    }

    public static void markSeen(Player p) {
        seen.put(p.getUUID(), System.currentTimeMillis());
    }

    /** True if a server-made tag was drawn for this player just now. */
    public static boolean hasServerTag(Entity p) {
        Long t = seen.get(p.getUUID());
        if (t == null) return false;
        if (System.currentTimeMillis() - t > FRESH_MS) {
            seen.remove(p.getUUID());
            return false;
        }
        return true;
    }

    /** The tag with the badge put right before the player's name, or before the whole tag if the name isn't plain text. */
    public static Component insert(Component text, String name, Component badge) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        boolean[] done = {false};
        MutableComponent out = copy(text, lowerName, badge, done);
        if (done[0]) return out;
        return Component.empty().append(badge).append(" ").append(text);
    }

    private static MutableComponent copy(Component c, String lowerName, Component badge, boolean[] done) {
        MutableComponent out;
        if (!done[0] && c.getContents() instanceof PlainTextContents plain) {
            String s = plain.text();
            int i = indexOfName(s.toLowerCase(Locale.ROOT), lowerName);
            if (i >= 0) {
                done[0] = true;
                out = Component.empty().withStyle(c.getStyle());
                if (i > 0) out.append(Component.literal(s.substring(0, i)));
                out.append(badge).append(Component.literal(" " + s.substring(i)));
            } else {
                out = MutableComponent.create(c.getContents()).withStyle(c.getStyle());
            }
        } else {
            out = MutableComponent.create(c.getContents()).withStyle(c.getStyle());
        }
        for (Component sib : c.getSiblings()) out.append(copy(sib, lowerName, badge, done));
        return out;
    }

    /** Where the whole name starts in the text (not inside a longer name), or -1. */
    static int indexOfName(String lowerText, String lowerName) {
        if (lowerName.isEmpty()) return -1;
        int from = 0;
        while (true) {
            int i = lowerText.indexOf(lowerName, from);
            if (i < 0) return -1;
            int end = i + lowerName.length();
            boolean before = i == 0 || !nameChar(lowerText.charAt(i - 1));
            boolean after = end >= lowerText.length() || !nameChar(lowerText.charAt(end));
            if (before && after) return i;
            from = i + 1;
        }
    }

    private static boolean nameChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
    }
}
