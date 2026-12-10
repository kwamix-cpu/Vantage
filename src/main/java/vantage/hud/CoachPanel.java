package vantage.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.world.entity.player.Player;
import vantage.coach.Coach;
import vantage.coach.CoachMode;
import vantage.combat.FightTracker;
import vantage.compat.Gfx;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.config.Prefs;
import vantage.ui.Theme;

import java.util.ArrayList;
import java.util.List;

/**
 * Live coaching, in its own panel: prompts about what you've just seen (heals, pearls, totem pops, mace
 * drops), warnings (edges, void, third players, when to back off), and what each side has used.
 */
public final class CoachPanel extends HudModule {
    final IntOption widthOpt = own(new IntOption("hud.coach.width", "Width", "How wide the panel is", 200, 150, 320, 2, v -> v + " px"));
    final BoolOption idle = own(new BoolOption("hud.coach.idle", "Show between fights",
            "Keep the panel up with your mode and tally when no one is near", false));

    private record Line(String text, int color, float alpha, boolean prompt, boolean first) {}

    CoachPanel() {
        super("coach", "Coach", "Live advice during fights: what to do right now, and why you lost", true, 5, -6, 0, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.BOLT; }

    /** Only advice: the panel shows while there's something to tell you (tracking stays behind the scenes). */
    @Override public boolean active() { return idle.on() || !Coach.prompts().isEmpty(); }

    @Override public int width(Font f) { return widthOpt.i(); }

    private List<Line> lines(Font f, boolean p) {
        List<Line> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        int textW = width(f) - 16;
        List<Coach.Prompt> prompts = p ? Coach.demoPrompts() : Coach.prompts();
        for (Coach.Prompt pr : prompts) {
            float a = p ? 1 : pr.alpha(now);
            if (a <= 0.02f) continue;
            List<String> wrapped = Theme.wrap(f, pr.text(), textW);
            for (int i = 0; i < wrapped.size() && i < 4; i++) out.add(new Line(wrapped.get(i), pr.color(), a, true, i == 0));
        }
        if (out.isEmpty() && idle.on()) {
            String tally = Coach.focusTally();
            if (tally != null) out.add(new Line("Session|" + tally, Theme.accent(), 1, false, false));
        }
        return out;
    }

    /** In the editor and menu the panel shows sample lines, so it's measured with them there. */
    @Override public int height(Font f) {
        var screen = vantage.compat.Mc.screen();
        boolean p = screen instanceof HudEditorScreen || screen instanceof vantage.ui.MenuScreen;
        return height(f, p);
    }

    /** The editor previews with sample lines, so give it room for them. */
    private int height(Font f, boolean p) {
        return 19 + Math.max(1, lines(f, p).size()) * 10 + 3;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        List<Line> ls = lines(f, p);
        int w = width(f), h = height(f, p);
        panel(g, w, h, true);
        text(g, f, "Coach", 6, 5, Theme.TEXT);
        String mode = Coach.mode().label;
        if (Prefs.Coach.FOCUS.i() != 0) mode += " · " + Coach.focusName();
        right(g, f, Theme.fit(f, mode, w - 50), w - 6, 5, Theme.DIM);
        g.fill(1, 16, w - 1, 17, Theme.LINE);
        int y = 20;
        if (ls.isEmpty()) {
            text(g, f, Theme.fit(f, Coach.mode().summary, w - 12), 6, y, Theme.DIM);
            return;
        }
        for (Line l : ls) {
            int pipe = l.text().indexOf('|');
            if (!l.prompt() && pipe >= 0) {
                String label = l.text().substring(0, pipe), value = l.text().substring(pipe + 1);
                text(g, f, label, 6, y, Theme.LABEL);
                right(g, f, Theme.fit(f, value, w - 18 - f.width(label)), w - 6, y, l.color());
            } else {
                g.fill(4, y - 1, 6, y + 9, Theme.fade(l.color(), l.alpha()));
                text(g, f, l.text(), 10, y, Theme.fade(l.first() ? l.color() : Theme.mix(l.color(), Theme.TEXT, 0.5f), l.alpha()));
            }
            y += 10;
        }
    }
}
