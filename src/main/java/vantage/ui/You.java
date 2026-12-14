package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.PlayerSkin;
import vantage.coach.CoachMode;
import vantage.compat.Gfx;

/** You, as the main menu and the mod menu show you: your name, your skin's face and your tier badge. */
public final class You {
    private You() {}

    private static java.util.function.Supplier<PlayerSkin> skin;

    public static String name() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player != null) return mc.player.getName().getString();
            String n = mc.getUser().getName();
            return n == null || n.isEmpty() ? "Player" : n;
        } catch (Throwable t) {
            return "Player";
        }
    }

    /** Your face, size x size. Falls back to a letter badge if the skin can't be drawn. */
    public static void face(Gfx g, net.minecraft.client.gui.Font font, int x, int y, int size) {
        try {
            if (skin == null) skin = Minecraft.getInstance().getSkinManager().createLookup(Minecraft.getInstance().getGameProfile(), false);
            g.face(skin.get(), x, y, size);
            return;
        } catch (Throwable ignored) {
            // no skin system yet (very early) or a changed API: the letter badge below
        }
        Theme.gradientBox(g, x, y, size, size, Theme.accent(), Theme.accent2());
        Theme.centered(g, font, name().substring(0, 1).toUpperCase(), x + size / 2, y + (size - 8) / 2, 0xFFFFFFFF);
    }

    private static String badge;
    private static long badgeAt;

    /** "Sword LT3 64 RR" from your rank in the gamemode you play, "Sword placements 2/10", or "Unranked" before your first fight. */
    public static String badge() {
        long now = System.currentTimeMillis();
        if (badge != null && now - badgeAt < 2000) return badge;
        badgeAt = now;
        try {
            CoachMode kit = CoachMode.current();
            vantage.coach.Rank.Ladder r = vantage.coach.Rank.of(kit);
            badge = r.ranked() ? kit.label + " " + r.tierName() + " " + r.rr + " RR"
                    : r.placed > 0 ? kit.label + " placements " + r.placed + "/" + vantage.coach.Rank.PLACEMENTS : "Unranked";
        } catch (Throwable t) {
            badge = "Unranked";
        }
        return badge;
    }

    /** The tier badge as a small tinted pill; returns its width. */
    public static int drawBadge(Gfx g, net.minecraft.client.gui.Font font, int x, int y) {
        String b = badge().toUpperCase(java.util.Locale.ROOT);
        int col = b.startsWith("UNRANKED") ? Theme.LABEL : Theme.accent();
        float s = Theme.smallScale(g);
        int w = Math.round(Theme.width(font, b) * s) + 8;
        Theme.pill(g, x, y, w, 10, Theme.alpha(col, 0x40));
        Theme.small(g, font, b, x + 4, y + 2, Theme.mix(col, 0xFFFFFFFF, 0.4f));
        return w;
    }
}
