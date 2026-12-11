package vantage.hud;

import vantage.config.BoolOption;
import vantage.ui.Theme;

import java.time.LocalTime;

/** The real time on your computer. Idea from EvergreenHUD; written for Vantage. */
public final class ClockHud extends InfoLine {
    final BoolOption twelve = own(new BoolOption("hud.clock.twelve", "12-hour clock", "Show 3:45 PM instead of 15:45", false));
    final BoolOption seconds = own(new BoolOption("hud.clock.seconds", "Seconds", "Show the seconds too", false));

    ClockHud() { super("clock", "Clock", "The real time on your computer", 2, 70); }

    @Override public Theme.Icon icon() { return Theme.Icon.BULB; }

    @Override String label() { return ""; }

    @Override String template() { return (seconds.on() ? "00:00:00" : "00:00") + (twelve.on() ? " PM" : ""); }

    @Override String value(boolean p) {
        LocalTime t = p ? LocalTime.of(15, 45, 12) : LocalTime.now();
        int h = t.getHour();
        String hh = twelve.on() ? String.valueOf(h % 12 == 0 ? 12 : h % 12) : String.format("%02d", h);
        String s = hh + String.format(":%02d", t.getMinute()) + (seconds.on() ? String.format(":%02d", t.getSecond()) : "");
        return twelve.on() ? s + (h < 12 ? " AM" : " PM") : s;
    }
}
