package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.effect.MobEffectInstance;
import vantage.config.BoolOption;
import vantage.ui.Theme;
import vantage.compat.Gfx;

import java.util.ArrayList;
import java.util.List;

/** Your active potion effects: name, level and time left, with a bar that empties as it runs out. */
public final class PotionEffects extends HudModule {
    final BoolOption bars = own(new BoolOption("hud.effects.bars", "Time bars", "A bar under each effect that empties as it runs out", true));
    final BoolOption blink = own(new BoolOption("hud.effects.blink", "Warn when ending", "The time turns red and blinks in an effect's last 10 seconds", true));

    static final int ROW = 16, W = 124;

    private record Line(String name, String time, int color, float left, boolean ending) {}

    /** The longest duration seen for each effect, so its bar has something to empty from. */
    private final java.util.Map<String, Integer> longest = new java.util.HashMap<>();

    PotionEffects() {
        super("effects", "Potion effects", "Your active effects with their level and time left", false, 2, -6, 40, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.POTION; }

    @Override public int width(Font f) { return W; }

    @Override public int height(Font f) { return 6 + ROW * Math.max(1, lines(true).size()); }

    @Override public boolean active() {
        var pl = Minecraft.getInstance().player;
        return pl != null && !pl.getActiveEffects().isEmpty();
    }

    private static final String[] ROMAN = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};

    private List<Line> lines(boolean preview) {
        List<Line> out = new ArrayList<>();
        var pl = Minecraft.getInstance().player;
        if (preview || pl == null) {
            out.add(new Line("Speed II", "1:30", 0xFF33EBFF, 0.5f, false));
            out.add(new Line("Strength II", "0:45", 0xFFFFC700, 0.25f, false));
            out.add(new Line("Fire Resistance", "4:12", 0xFFFF9900, 0.85f, false));
            return out;
        }
        for (MobEffectInstance e : pl.getActiveEffects()) {
            String key = e.getEffect().value().getDescriptionId();
            String name = e.getEffect().value().getDisplayName().getString();
            int amp = e.getAmplifier();
            name += amp > 0 && amp < ROMAN.length ? ROMAN[amp] : amp > 0 ? " " + (amp + 1) : "";
            boolean infinite = e.isInfiniteDuration();
            int d = e.getDuration();
            int max = Math.max(d, longest.getOrDefault(key, 0));
            longest.put(key, max);
            String time = infinite ? "∞" : Theme.clock(d * 50L);
            out.add(new Line(name, time, 0xFF000000 | e.getEffect().value().getColor(), infinite ? 1f : d / (float) Math.max(1, max), !infinite && d < 200));
        }
        return out;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        List<Line> ls = lines(p);
        int h = 6 + ROW * Math.max(1, ls.size());
        panel(g, W, h, false);
        int y = 4;
        boolean on = (System.currentTimeMillis() / 400) % 2 == 0;
        for (Line l : ls) {
            Theme.statusDot(g, 8, y + 4, Theme.mix(l.color(), 0xFFFFFFFF, 0.15f));
            int tw = Theme.width(f, l.time());
            text(g, f, Theme.fit(f, l.name(), W - 22 - tw - 4), 15, y, Theme.TEXT);
            boolean warnNow = blink.on() && l.ending();
            if (!warnNow || on) right(g, f, l.time(), W - 5, y, warnNow ? Theme.BAD : Theme.LABEL);
            if (bars.on()) {
                Theme.pill(g, 15, y + 10, W - 20, 2, 0x30FFFFFF);
                Theme.pill(g, 15, y + 10, Math.max(2, Math.round((W - 20) * l.left())), 2, l.color());
            }
            y += ROW;
        }
    }
}
