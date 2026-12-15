package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import vantage.combat.FightTracker;
import vantage.config.Config;
import vantage.ui.Draw;

import java.util.Locale;

/** Your opponent in the current fight: name, health, distance, and hits each way. */
final class OpponentModule extends HudModule {
    OpponentModule() { super("opponent", "Opponent", 0.62, 0.70, true); }

    @Override
    public boolean visible() { return FightTracker.opponent() != null; }

    @Override
    public int[] draw(boolean editor) {
        EntityPlayer o = FightTracker.opponent();
        Minecraft mc = Minecraft.getMinecraft();
        String name = o == null ? "Opponent" : o.getName();
        float hp = o == null ? 14 : o.getHealth(), max = o == null ? 20 : o.getMaxHealth();
        double dist = o == null ? 3.1 : mc.thePlayer.getDistanceToEntity(o);
        int w = 120, h = 40;
        if (Config.get().hudBackground) Draw.round(0, 0, w, h, 0x90000000);
        Draw.shadow(name, 5, 4, Draw.TEXT);
        Draw.right(String.format(Locale.ROOT, "%.1fm", dist), w - 5, 4, Draw.LABEL);
        int pct = max <= 0 ? 0 : (int) (100 * hp / max);
        Draw.bar(5, 16, w - 10, 4, pct, Draw.scoreColour(pct));
        Draw.text(String.format(Locale.ROOT, "%.1f ❤", hp / 2f), 5, 25, Draw.LABEL);
        Draw.right("Hits " + FightTracker.liveLanded + " / " + FightTracker.liveTaken, w - 5, 25, Draw.LABEL);
        return new int[]{w, h};
    }
}
