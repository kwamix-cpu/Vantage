package vantage.hud;

import vantage.ui.Theme;

/** How much memory the game uses. Idea from EvergreenHUD; written for Vantage. */
public final class MemoryHud extends InfoLine {
    MemoryHud() { super("memory", "Memory", "How much memory the game is using", 8, -6); }

    @Override public Theme.Icon icon() { return Theme.Icon.SIGNAL; }

    @Override String label() { return "Memory"; }

    @Override String template() { return "100% 00000/00000 MB"; }

    @Override String value(boolean p) {
        Runtime r = Runtime.getRuntime();
        long max = p ? 4096 : r.maxMemory() >> 20, used = p ? 1650 : (r.totalMemory() - r.freeMemory()) >> 20;
        return (max > 0 ? used * 100 / max : 0) + "% " + used + "/" + max + " MB";
    }
}
