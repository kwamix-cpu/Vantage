package vantage.hud;

import vantage.ui.Theme;

/** The word Vantage in a corner of the screen. From Vantage Client; off until you turn it on. */
public final class WatermarkHud extends InfoLine {
    WatermarkHud() { super("watermark", "Watermark", "Shows the Vantage name on screen", 0, 6, 6); }

    @Override public Theme.Icon icon() { return Theme.Icon.HOME; }

    @Override String label() { return ""; }

    @Override String template() { return "Vantage"; }

    @Override String value(boolean p) { return "Vantage"; }
}
