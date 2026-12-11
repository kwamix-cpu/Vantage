package vantage.hud;

import net.minecraft.client.Minecraft;
import vantage.config.BoolOption;
import vantage.ui.Theme;

/** The in-game day and time. Idea from EvergreenHUD's Day and In Game Time; written for Vantage. */
public final class DayHud extends InfoLine {
    final BoolOption time = own(new BoolOption("hud.day.time", "Time of day", "Also show the in-game time, like 13:30", true));

    DayHud() { super("day", "Day and time", "The in-game day and time of day", 8, -60); }

    @Override public Theme.Icon icon() { return Theme.Icon.BULB; }

    @Override String label() { return "Day"; }

    @Override String template() { return "00000" + (time.on() ? " · 00:00" : ""); }

    @Override String value(boolean p) {
        long ticks;
        if (p) ticks = 24000L * 41 + 7500;
        else {
            var level = Minecraft.getInstance().level;
            if (level == null) return null;
            ticks = vantage.compat.Mc.dayTime(level);
        }
        long day = ticks / 24000L + 1;
        if (!time.on()) return String.valueOf(day);
        long tod = Math.floorMod(ticks + 6000, 24000L); // tick 0 is 06:00
        return day + " · " + String.format("%02d:%02d", tod / 1000, tod % 1000 * 60 / 1000);
    }
}
