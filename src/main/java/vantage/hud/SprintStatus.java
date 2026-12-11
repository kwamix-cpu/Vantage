package vantage.hud;

import net.minecraft.client.gui.Font;
import vantage.config.BoolOption;
import vantage.compat.Gfx;
import vantage.tweaks.Tweaks;
import vantage.ui.Theme;

/** "[Sprinting (toggled)]" and friends: what toggle sprint / sneak is doing. Idea from PolySprint; written for Vantage. */
public final class SprintStatus extends HudModule {
    final BoolOption brackets = own(new BoolOption("hud.sprint.brackets", "Brackets", "Show it as [Sprinting (toggled)]", false));

    SprintStatus() {
        super("sprint", "Sprint status", "Whether you're sprinting or sneaking, and if it's toggled or held", false, 7, 0, -62, false, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.MOVE; }

    private String wrap(String s) { return brackets.on() ? "[" + s + "]" : s; }

    @Override public int width(Font f) { return Theme.width(f, wrap("Sprinting (key held)")) + 10; }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() { return Tweaks.movementState() != null; }

    @Override public void draw(Gfx g, Font f, boolean p) {
        String s = p ? "Sprinting (toggled)" : Tweaks.movementState();
        if (s == null) return;
        s = wrap(s);
        int w = width(f);
        panel(g, w, 14, false);
        centered(g, f, s, w / 2, 3, highlight());
    }
}
