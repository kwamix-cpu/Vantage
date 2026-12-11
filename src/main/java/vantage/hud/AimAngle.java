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
 * The angle of their hitbox from where you stand, seen from above, and how far your crosshair is off its
 * centre. Hitboxes don't turn, so at a diagonal you're facing a corner: the box looks up to 41% wider.
 */
public final class AimAngle extends HudModule {
    final BoolOption topDown = own(new BoolOption("hud.aimangle.top", "Top-down view", "Draw their box from above, with your aim line", true));
    final BoolOption offsets = own(new BoolOption("hud.aimangle.off", "Crosshair offset", "How many degrees your crosshair is off their centre", true));
    final IntOption hideAfter = own(new IntOption("hud.aimangle.hide", "Hide after", "Time with no one to aim at before it hides (0: always shown)",
            3, 0, 60, 1, v -> v == 0 ? "Never" : v + " s"));

    private static final int W = 112, VIEW = 44;
    private long lastSeen;

    AimAngle() {
        super("aimangle", "Aim angle", "The angle of their hitbox from you, and how far your crosshair is off it", false, 3, 6, 70, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.MOVE; }

    @Override public int width(Font f) { return W; }

    @Override public int height(Font f) {
        int lines = 1 + (offsets.on() ? 2 : 0);
        return Math.max(topDown.on() ? VIEW + 8 : 0, 6 + lines * 11 + 2);
    }

    @Override public boolean active() {
        long now = System.currentTimeMillis();
        if (AimTrack.target(Minecraft.getInstance()) != null) lastSeen = now;
        if (hideAfter.i() == 0) return true;
        return lastSeen > 0 && now - lastSeen < hideAfter.i() * 1000L;
    }

    private final vantage.ui.Fmt yawFmt = new vantage.ui.Fmt(), pitchFmt = new vantage.ui.Fmt();

    @Override public void draw(Gfx g, Font f, boolean p) {
        int h = height(f);
        panel(g, W, h, false);
        Minecraft mc = Minecraft.getInstance();
        Player t = p ? null : AimTrack.target(mc);
        AimTrack.Aim a = p ? new AimTrack.Aim(0.3f, 0.6f, 4.2f, -1.5f, 31f, 0.37f, 2.9)
                : t == null || mc.player == null ? null : AimTrack.aim(mc.player, t, AimTrack.partialTick());
        int tx = topDown.on() ? VIEW + 8 : 6;
        if (topDown.on()) drawTop(g, a, mc, t, p, 4, (h - VIEW) / 2);
        if (a == null) {
            text(g, f, "No target", tx, 6, Theme.DIM);
            return;
        }
        int y = 5;
        String view = Math.round(a.viewAngle()) + "° " + (a.viewAngle() >= 30 ? "corner" : a.viewAngle() <= 12 ? "flat" : "angled");
        text(g, f, Theme.fit(f, view, W - tx - 4), tx, y, a.viewAngle() >= 30 ? Theme.GOOD : highlight());
        y += 11;
        if (offsets.on()) {
            boolean inside = Math.abs(a.u()) <= 1 && a.v() >= 0 && a.v() <= 1;
            int col = inside ? Theme.GOOD : Theme.WARN;
            text(g, f, yawFmt.of("%s %.1f°", a.yawOff() >= 0 ? "R" : "L", Math.abs(a.yawOff())), tx, y, col);
            y += 11;
            text(g, f, pitchFmt.of("%s %.1f°", a.pitchOff() >= 0 ? "Low" : "High", Math.abs(a.pitchOff())), tx, y, col);
        }
    }

    /** Their box from above: a square that turns with your angle to it, and your aim line from the bottom. */
    private void drawTop(Gfx g, AimTrack.Aim a, Minecraft mc, Player t, boolean p, int x0, int y0) {
        g.fill(x0, y0, x0 + VIEW, y0 + VIEW, Theme.fade(Theme.CONTROL, 0.35f));
        int cx = x0 + VIEW / 2, cy = y0 + VIEW / 2 - 6;
        // box corners relative to you, rotated so you're looking up the panel
        double ang;
        if (p) ang = Math.toRadians(31);
        else if (a == null || t == null || mc.player == null) ang = 0;
        else {
            float pt = AimTrack.partialTick();
            net.minecraft.world.phys.Vec3 tp = t.getPosition(pt), mp = mc.player.getPosition(pt);
            double lx = tp.x - mp.x, lz = tp.z - mp.z;
            ang = -Math.atan2(lx, lz);
        }
        double s = 9;
        double[][] c = {{-s, -s}, {s, -s}, {s, s}, {-s, s}};
        int[][] pt = new int[4][2];
        for (int i = 0; i < 4; i++) {
            double rx = c[i][0] * Math.cos(ang) - c[i][1] * Math.sin(ang);
            double ry = c[i][0] * Math.sin(ang) + c[i][1] * Math.cos(ang);
            pt[i][0] = cx + (int) Math.round(rx);
            pt[i][1] = cy + (int) Math.round(ry);
        }
        int boxCol = a == null ? Theme.OFF : a.viewAngle() >= 30 ? Theme.GOOD : highlight();
        for (int i = 0; i < 4; i++) line(g, pt[i][0], pt[i][1], pt[(i + 1) % 4][0], pt[(i + 1) % 4][1], boxCol);
        // you, at the bottom, and your aim line toward the box
        int yx = cx, yy = y0 + VIEW - 4;
        g.fill(yx - 1, yy - 1, yx + 2, yy + 2, 0xFFFFFFFF);
        if (a != null) {
            double off = Math.toRadians(Math.max(-40, Math.min(40, a.yawOff())));
            int ex = yx + (int) Math.round(Math.sin(off) * (VIEW - 6)), ey = yy - (int) Math.round(Math.cos(off) * (VIEW - 6));
            line(g, yx, yy, ex, ey, Theme.fade(0xFFFFFFFF, 0.6f));
        }
    }

    private static void line(Gfx g, int x1, int y1, int x2, int y2, int col) {
        int n = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= n; i++) {
            int x = x1 + Math.round((x2 - x1) * (i / (float) Math.max(1, n)));
            int y = y1 + Math.round((y2 - y1) * (i / (float) Math.max(1, n)));
            g.fill(x, y, x + 1, y + 1, col);
        }
    }
}
