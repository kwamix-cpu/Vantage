package vantage.hud;

import net.minecraft.client.Minecraft;
import vantage.config.BoolOption;
import vantage.ui.Theme;

/** How fast you move, in blocks per second. Idea from EvergreenHUD; written for Vantage. */
public final class SpeedHud extends InfoLine {
    final BoolOption vertical = own(new BoolOption("hud.speed.vertical", "Count up and down", "Include falling and jumping, not just walking", false));

    private double lastX, lastY, lastZ, speed;
    private long lastTick = -1;

    SpeedHud() { super("speed", "Speed", "How fast you're moving, in blocks per second", 2, 52); }

    @Override public Theme.Icon icon() { return Theme.Icon.MOVE; }

    @Override String label() { return "Speed"; }

    @Override String template() { return "00.00 b/s"; }

    @Override String value(boolean p) {
        if (p) return "5.61 b/s";
        var pl = Minecraft.getInstance().player;
        if (pl == null) return null;
        long t = pl.tickCount;
        if (t != lastTick) {
            double dx = pl.getX() - lastX, dy = vertical.on() ? pl.getY() - lastY : 0, dz = pl.getZ() - lastZ;
            double now = lastTick < 0 || t - lastTick > 5 ? 0 : Math.sqrt(dx * dx + dy * dy + dz * dz) * 20 / (t - lastTick);
            speed = speed * 0.5 + now * 0.5; // a little smoothing so it doesn't flicker
            lastX = pl.getX();
            lastY = pl.getY();
            lastZ = pl.getZ();
            lastTick = t;
        }
        return String.format("%.2f b/s", speed);
    }
}
