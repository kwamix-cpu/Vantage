package vantage.tweaks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import vantage.config.Prefs;

import java.util.Map;
import java.util.WeakHashMap;

/** How nametags look: size, the box behind them, text shadow, and health or ping after players' names. */
public final class NameTagStyle {
    private NameTagStyle() {}

    /** The game draws nametags at this scale; ours multiplies it. */
    public static float scale() { return Prefs.Tweaks.TAG_SCALE.i() / 100f; }

    /** The box colour behind a nametag, from the game's own (0 means the game draws none, so we don't either). */
    public static int background(int vanilla) {
        if (vanilla == 0) return 0;
        int a = Math.round(Prefs.Tweaks.TAG_BG_OPACITY.pct() * 255f);
        if (a <= 0) return 0;
        return (a << 24) | (Prefs.Tweaks.TAG_BG_COLOR.argb() & 0xFFFFFF);
    }

    public static boolean shadow() { return Prefs.Tweaks.TAG_SHADOW.on(); }

    public static boolean seeThrough(boolean vanilla) { return vanilla && Prefs.Tweaks.TAG_THROUGH_WALLS.on(); }

    private record Built(Component base, int health, int ping, Component out) {}

    private static final Map<Entity, Built> BUILT = new WeakHashMap<>();

    /** The name with health and ping after it, when those are on; the same name back when they're off. */
    public static Component withStats(Entity e, Component name) {
        if (name == null || !(e instanceof Player p)) return name;
        boolean hp = Prefs.Tweaks.TAG_HEALTH.on(), pg = Prefs.Tweaks.TAG_PING.on();
        if (!hp && !pg) return name;
        int health = hp ? Math.round((p.getHealth() + p.getAbsorptionAmount())) : -1; // half hearts
        int ping = pg ? ping(p) : -1;
        Built b = BUILT.get(e);
        if (b != null && b.base == name && b.health == health && b.ping == ping) return b.out;
        Component out = stats(name, health, p.getMaxHealth(), ping);
        BUILT.put(e, new Built(name, health, ping, out));
        return out;
    }

    /** Builds "Name 10❤ 45ms"; health in half hearts (-1 to leave out), ping in ms (-1 to leave out). */
    public static Component stats(Component name, int health, float max, int ping) {
        MutableComponent m = Component.empty().append(name);
        if (health >= 0) {
            float f = health / Math.max(1f, max);
            int col = f > 0.66f ? 0x55FF55 : f > 0.33f ? 0xFFFF55 : 0xFF5555;
            String hearts = health % 2 == 0 ? String.valueOf(health / 2) : (health / 2) + ".5";
            m.append(Component.literal(" " + hearts).withStyle(Style.EMPTY.withColor(col)))
             .append(Component.literal("❤").withStyle(Style.EMPTY.withColor(0xFF5555)));
        }
        if (ping >= 0) {
            int col = ping < 80 ? 0x55FF55 : ping < 150 ? 0xFFFF55 : 0xFF5555;
            m.append(Component.literal(" " + ping).withStyle(Style.EMPTY.withColor(col)))
             .append(Component.literal("ms").withStyle(Style.EMPTY.withColor(0xAAAAAA)));
        }
        return m;
    }

    private static int ping(Player p) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return -1;
        PlayerInfo info = conn.getPlayerInfo(p.getUUID());
        return info == null ? -1 : info.getLatency();
    }
}
