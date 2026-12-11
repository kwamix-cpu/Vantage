package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.BlockPos;
import vantage.compat.Gfx;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.ui.Theme;

/** Where you are: X Y Z, the way you face, and the biome. Idea from EvergreenHUD; written for Vantage. */
public final class Coordinates extends HudModule {
    final ChoiceOption decimals = own(new ChoiceOption("hud.coords.decimals", "Decimals", "How exact the numbers are", 0, "Whole blocks", "1 decimal", "2 decimals"));
    final BoolOption facing = own(new BoolOption("hud.coords.facing", "Facing", "The direction you look, like \"North (-Z)\"", true));
    final BoolOption biome = own(new BoolOption("hud.coords.biome", "Biome", "The biome you stand in", false));

    Coordinates() {
        super("coords", "Coordinates", "Your X, Y and Z, the way you're facing and the biome", false, 2, -6, 6, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.MAP; }

    private int lines() { return 3 + (facing.on() ? 1 : 0) + (biome.on() ? 1 : 0); }

    @Override public int width(Font f) {
        String num = "-30000000" + (decimals.i() == 0 ? "" : decimals.i() == 1 ? ".0" : ".00");
        int w = Theme.width(f, "X  " + num);
        if (facing.on()) w = Math.max(w, Theme.width(f, "North (-Z)"));
        if (biome.on()) w = Math.max(w, Theme.width(f, "Windswept Gravelly Hills"));
        return w + 10;
    }

    @Override public int height(Font f) { return lines() * 10 + 4; }

    @Override public boolean active() { return true; }

    private String num(double v) {
        return switch (decimals.i()) {
            case 1 -> String.format("%.1f", v);
            case 2 -> String.format("%.2f", v);
            default -> String.valueOf((int) Math.floor(v));
        };
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        Minecraft mc = Minecraft.getInstance();
        var pl = mc.player;
        double x = p || pl == null ? 128.5 : pl.getX(), y = p || pl == null ? 64 : pl.getY(), z = p || pl == null ? -342.3 : pl.getZ();
        int w = width(f);
        panel(g, w, height(f), false);
        int ty = 3;
        String[] axis = {"X", "Y", "Z"};
        double[] val = {x, y, z};
        for (int i = 0; i < 3; i++) {
            text(g, f, axis[i], 5, ty, Theme.LABEL);
            text(g, f, num(val[i]), 5 + Theme.width(f, "X  "), ty, highlight());
            ty += 10;
        }
        if (facing.on()) {
            text(g, f, p || pl == null ? "North (-Z)" : facing(pl.getYRot()), 5, ty, Theme.TEXT);
            ty += 10;
        }
        if (biome.on()) {
            String b = "Plains";
            if (!p && pl != null && mc.level != null) b = biomeName(mc, pl.blockPosition());
            text(g, f, Theme.fit(f, b, w - 10), 5, ty, Theme.TEXT);
        }
    }

    static String facing(float yaw) {
        int d = Math.floorMod(Math.round(yaw / 90f), 4);
        return switch (d) {
            case 0 -> "South (+Z)";
            case 1 -> "West (-X)";
            case 2 -> "North (-Z)";
            default -> "East (+X)";
        };
    }

    private static String biomeName(Minecraft mc, BlockPos pos) {
        try {
            return mc.level.getBiome(pos).unwrapKey().map(k -> pretty(k.identifier().getPath())).orElse("?");
        } catch (Throwable t) {
            return "?";
        }
    }

    /** "windswept_gravelly_hills" as "Windswept Gravelly Hills". */
    static String pretty(String id) {
        StringBuilder sb = new StringBuilder();
        for (String part : id.split("_")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }
}
