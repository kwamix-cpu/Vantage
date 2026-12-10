package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.entity.player.Player;
import vantage.combat.AimTrack;
import vantage.compat.Gfx;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.ui.Theme;

/**
 * Their hitbox as you see it, with a dot for each of your recent swings: green where a hit landed, red
 * where a swing missed. A white cross shows where your crosshair is on them right now.
 */
public final class HitMap extends HudModule {
    final IntOption dots = own(new IntOption("hud.hitmap.dots", "Dots", "How many recent swings to show", 40, 5, 120, 5, String::valueOf));
    final IntOption hideAfter = own(new IntOption("hud.hitmap.hide", "Hide after", "Time with no one to aim at before it hides (0: always shown)",
            5, 0, 60, 1, v -> v == 0 ? "Never" : v + " s"));
    final BoolOption crosshair = own(new BoolOption("hud.hitmap.cross", "Live crosshair", "Show where your crosshair is on their box right now", true));
    final BoolOption fade = own(new BoolOption("hud.hitmap.fade", "Fade old dots", "Older swings fade out", true));
    final BoolOption stats = own(new BoolOption("hud.hitmap.stats", "Hit rate", "Show hits out of the swings shown", true));

    private static final int W = 72, H = 96, BOX_W = 30, BOX_H = 72;
    private long lastSeen;

    HitMap() {
        super("hitmap", "Hit map", "Their hitbox with a dot for each swing: green hits, red misses", false, 3, 6, -20, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.CROSSHAIR; }

    @Override public int width(Font f) { return W; }

    @Override public int height(Font f) { return stats.on() ? H + 11 : H; }

    @Override public boolean active() {
        long now = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (AimTrack.target(mc) != null) lastSeen = now;
        if (hideAfter.i() == 0) return true;
        long last = Math.max(lastSeen, AimTrack.lastDotAt);
        return last > 0 && now - last < hideAfter.i() * 1000L;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        int h = height(f);
        panel(g, W, h, false);
        int bx = (W - BOX_W) / 2, by = (H - BOX_H) / 2;
        int cx = bx + BOX_W / 2, cy = by + BOX_H / 2;
        // guides through the middle, then the box
        g.fill(2, cy, W - 2, cy + 1, Theme.fade(Theme.LINE, 0.9f));
        g.fill(cx, 2, cx + 1, H - 2, Theme.fade(Theme.LINE, 0.9f));
        g.fill(bx, by, bx + BOX_W, by + BOX_H, Theme.fade(Theme.CONTROL, 0.35f));
        g.outline(bx, by, BOX_W, BOX_H, Theme.fade(0xFFFFFFFF, 0.55f));
        // head line: the top quarter of a player's box is their head
        g.fill(bx + 1, by + BOX_H / 4, bx + BOX_W - 1, by + BOX_H / 4 + 1, Theme.fade(0xFFFFFFFF, 0.15f));

        AimTrack.Dot[] ds = p ? demo() : AimTrack.recent(dots.i());
        int hits = 0;
        long now = System.currentTimeMillis();
        for (int i = 0; i < ds.length; i++) {
            AimTrack.Dot d = ds[i];
            if (d.hit()) hits++;
            int x = cx + Math.round(d.u() * BOX_W / 2f), y = by + BOX_H - Math.round(d.v() * BOX_H);
            x = Math.max(2, Math.min(W - 4, x));
            y = Math.max(2, Math.min(H - 4, y));
            float a = !fade.on() ? 1f : 0.35f + 0.65f * (i + 1) / ds.length;
            if (!p && fade.on() && now - d.at() > 60000) a *= 0.5f;
            int col = d.hit() ? Theme.GOOD : Theme.BAD;
            g.fill(x - 1, y - 1, x + 1, y + 1, Theme.fade(col, a));
        }

        if (crosshair.on()) {
            AimTrack.Aim a = p ? new AimTrack.Aim(0.25f, 0.7f, 0, 0, 20, 0.2f, 3) : liveAim();
            if (a != null && a.u() < 8) {
                int x = cx + Math.round(a.u() * BOX_W / 2f), y = by + BOX_H - Math.round(a.v() * BOX_H);
                x = Math.max(3, Math.min(W - 4, x));
                y = Math.max(3, Math.min(H - 4, y));
                g.fill(x - 3, y, x + 4, y + 1, 0xFFFFFFFF);
                g.fill(x, y - 3, x + 1, y + 4, 0xFFFFFFFF);
            }
        }
        if (stats.on()) {
            String s = ds.length == 0 ? "No swings yet" : hits + "/" + ds.length + " hit";
            centered(g, f, s, W / 2, H + 1, ds.length == 0 ? Theme.DIM : highlight());
        }
    }

    private static AimTrack.Aim liveAim() {
        Minecraft mc = Minecraft.getInstance();
        Player t = AimTrack.target(mc);
        return t == null || mc.player == null ? null : AimTrack.aim(mc.player, t);
    }

    private static AimTrack.Dot[] demo() {
        float[][] pts = {{0.1f, 0.62f, 1}, {-0.3f, 0.7f, 1}, {0.4f, 0.55f, 1}, {0.0f, 0.8f, 1}, {-0.6f, 0.45f, 1}, {0.7f, 0.66f, 1},
                {1.4f, 0.6f, 0}, {-1.3f, 0.75f, 0}, {0.2f, 0.4f, 1}, {-0.1f, 0.9f, 1}, {1.2f, 0.3f, 0}, {0.5f, 0.85f, 1}, {-0.8f, 0.6f, 1},
                {0.3f, 1.12f, 0}, {-0.2f, 0.5f, 1}};
        AimTrack.Dot[] out = new AimTrack.Dot[pts.length];
        for (int i = 0; i < pts.length; i++) out[i] = new AimTrack.Dot(pts[i][0], pts[i][1], pts[i][2] > 0, 0);
        return out;
    }
}
