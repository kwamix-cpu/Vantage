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

    /** "Key held" from "key held". Each word is drawn on its own, so the owner can rename it (HUD text). */
    private static String cap(String m) { return m.substring(0, 1).toUpperCase() + m.substring(1); }

    /** The words as drawn: [, the action, the mode, ]. One space between the action and the mode. */
    private int textWidth(Font f, String action, String mode) {
        int w = Theme.width(f, action);
        if (mode != null) w += Theme.width(f, " ") + Theme.width(f, cap(mode));
        if (brackets.on()) w += Theme.width(f, "[") + Theme.width(f, "]");
        return w;
    }

    @Override public int width(Font f) { return Math.max(textWidth(f, "Sprinting", "key held"), textWidth(f, "Sneaking", "toggled")) + 20; }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() { return Tweaks.movementState() != null; }

    @Override public void draw(Gfx g, Font f, boolean p) {
        String s = p ? "Sprinting (toggled)" : Tweaks.movementState();
        if (s == null) return;
        String[] parts = split(s);
        int w = Math.max(width(f), textWidth(f, parts[0], parts[1]) + 20);
        panel(g, w, 14, false);
        String mode = parts[1] == null ? "" : parts[1];
        int dot = mode.contains("toggled") ? highlight() : mode.contains("held") ? Theme.WARN : Theme.LABEL;
        Theme.dot(g, 7, 7, 2, dot);
        int x = 13, tint = Theme.mix(dot, 0xFFFFFFFF, 0.35f);
        if (brackets.on()) { text(g, f, "[", x, 3, 0xFFFFFFFF); x += Theme.width(f, "["); }
        text(g, f, parts[0], x, 3, 0xFFFFFFFF);
        x += Theme.width(f, parts[0]);
        if (parts[1] != null) {
            x += Theme.width(f, " ");
            text(g, f, cap(mode), x, 3, tint);
            x += Theme.width(f, cap(mode));
        }
        if (brackets.on()) text(g, f, "]", x, 3, parts[1] != null ? tint : 0xFFFFFFFF);
    }
}
