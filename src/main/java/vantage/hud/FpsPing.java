package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import vantage.config.ChoiceOption;
import vantage.ui.Theme;
import vantage.compat.Gfx;
import vantage.compat.Mc;

/** Frames per second and your ping to the server, coloured by how good they are. */
public final class FpsPing extends HudModule {
    final ChoiceOption show = own(new ChoiceOption("hud.fps.show", "Show", "Which numbers to show", 0, "FPS and ping", "FPS only", "Ping only"));

    FpsPing() {
        super("fps", "FPS and ping", "Frames per second and your ping to the server", false, 0, 6, 158, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.SIGNAL; }

    private String text;
    private long at;

    private static int ping() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player == null || mc.getConnection() == null || mc.hasSingleplayerServer()) return -1;
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            return info == null ? -1 : info.getLatency();
        } catch (Throwable t) {
            return -1;
        }
    }

    /** What was drawn last, so the panel fits the numbers instead of their longest possible width. */
    private String last = "FPS 240 \u00b7 32 ms";

    @Override public int width(Font f) { return Theme.width(f, last) + 10; }

    @Override public int height(Font f) { return 14; }

    @Override public boolean active() { return true; }

    @Override public void draw(Gfx g, Font f, boolean p) {
        int fps = p ? 240 : Mc.fps(), ping = p ? 32 : ping();
        int fpsCol = fps >= 120 ? Theme.GOOD : fps >= 60 ? highlight() : fps >= 30 ? Theme.WARN : Theme.BAD;
        int pingCol = ping < 0 ? Theme.LABEL : ping < 80 ? Theme.GOOD : ping < 150 ? Theme.WARN : Theme.BAD;
        String fpsText = String.valueOf(fps), pingText = ping < 0 ? "local" : ping + " ms";
        String[] parts = switch (show.i()) {
            case 1 -> new String[]{"FPS ", fpsText};
            case 2 -> new String[]{"Ping ", pingText};
            default -> new String[]{"FPS ", fpsText, " \u00b7 ", pingText};
        };
        int[] cols = show.i() == 2 ? new int[]{Theme.LABEL, pingCol} : new int[]{Theme.LABEL, fpsCol, Theme.DIM, pingCol};
        last = String.join("", parts);
        int w = width(f);
        panel(g, w, 14, false);
        int x = 5;
        for (int i = 0; i < parts.length; i++) {
            text(g, f, parts[i], x, 3, cols[i]);
            x += Theme.width(f, parts[i]);
        }
    }
}
