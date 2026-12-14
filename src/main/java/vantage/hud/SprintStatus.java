package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.config.BoolOption;
import vantage.config.Prefs;
import vantage.compat.Gfx;
import vantage.tweaks.Tweaks;
import vantage.ui.Theme;

/**
 * Toggle Sprint (1.3.4-beta.13, Sprint status before): the toggle sprint and sneak settings, and a small HUD
 * chip with what you're doing and how: a dot (accent when toggled, amber when the key is held), the action
 * and the mode after it. Idea from PolySprint; written for Vantage.
 */
public final class SprintStatus extends HudModule {
    final BoolOption brackets = own(new BoolOption("hud.sprint.brackets", "Brackets", "Show it as [Sprinting (toggled)]", false));

    SprintStatus() {
        super("sprint", "Toggle Sprint", "Sprint and sneak without holding the key, and what you're doing on screen", false, 7, 0, -62, false, 0);
        own(Prefs.Tweaks.TOGGLE_SPRINT);
        own(Prefs.Tweaks.TOGGLE_SNEAK);
        own(Prefs.Tweaks.SNEAK_OFF_FLYING);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.MOVE; }

    /** "Sprinting (toggled)" as {"Sprinting", "toggled"}; no second part for "Riding". */
    private static String[] split(String s) {
        int i = s.indexOf(" (");
        return i < 0 ? new String[]{s, null} : new String[]{s.substring(0, i), s.substring(i + 2, s.length() - 1)};
    }

    private String label(String s) {
        String[] p = split(s);
        String t = p[0] + (p[1] == null ? "" : "  " + p[1].substring(0, 1).toUpperCase() + p[1].substring(1));
        return brackets.on() ? "[" + t + "]" : t;
    }

    @Override public int width(Font f) { return Theme.width(f, label("Sprinting (key held)")) + 20; }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() { return Tweaks.movementState() != null; }

    @Override public void draw(Gfx g, Font f, boolean p) {
        String s = p ? "Sprinting (toggled)" : Tweaks.movementState();
        if (s == null) return;
        String[] parts = split(s);
        int w = width(f);
        panel(g, w, 14, false);
        String mode = parts[1] == null ? "" : parts[1];
        int dot = mode.contains("toggled") ? highlight() : mode.contains("held") ? Theme.WARN : Theme.LABEL;
        Theme.dot(g, 7, 7, 2, dot);
        String head = (brackets.on() ? "[" : "") + parts[0];
        text(g, f, head, 13, 3, 0xFFFFFFFF);
        if (parts[1] != null) {
            String tail = "  " + mode.substring(0, 1).toUpperCase() + mode.substring(1) + (brackets.on() ? "]" : "");
            text(g, f, tail, 13 + Theme.width(f, head), 3, Theme.mix(dot, 0xFFFFFFFF, 0.35f));
        } else if (brackets.on()) text(g, f, "]", 13 + Theme.width(f, head), 3, 0xFFFFFFFF);
    }
}
