package vantage.crosshair;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MovingObjectPosition;
import vantage.config.Config;
import vantage.ui.Draw;

/** A custom crosshair that replaces the vanilla one, with a colour change when you're aimed at a player. */
public final class Crosshair {
    public static final String[] SHAPES = {"Cross", "Dot", "Circle", "T", "X", "Square", "Arrow"};

    private Crosshair() {}

    /** True when the vanilla crosshair should be hidden (ours is drawn instead). */
    public static boolean replaces() {
        Minecraft mc = Minecraft.getMinecraft();
        Config c = Config.get();
        return c.crosshairOn && (mc.gameSettings.thirdPersonView == 0 || c.crosshairThirdPerson);
    }

    public static void render() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!replaces() || mc.gameSettings.showDebugInfo) return;
        ScaledResolution sr = new ScaledResolution(mc);
        float cx = sr.getScaledWidth() / 2f, cy = sr.getScaledHeight() / 2f;
        draw(cx, cy, colour(mc));
    }

    static int colour(Minecraft mc) {
        Config c = Config.get();
        MovingObjectPosition m = mc.objectMouseOver;
        boolean onTarget = m != null && m.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY && m.entityHit instanceof EntityLivingBase;
        return c.crosshairTargetColour && onTarget ? c.crosshairTarget : c.crosshairColour;
    }

    /** Draws the configured crosshair centred on cx, cy (also used by the menu preview). */
    public static void draw(float cx, float cy, int colour) {
        Config c = Config.get();
        int size = c.crosshairSize, gap = c.crosshairGap, t = Math.max(1, c.crosshairThickness);
        int outline = c.crosshairOutline ? 0xFF000000 : 0;
        GlStateManager.pushMatrix();
        GlStateManager.translate((int) cx, (int) cy, 0);
        switch (c.crosshairShape) {
            case 1: // dot
                if (outline != 0) Draw.circle(0.5, 0.5, size / 2.0 + 1, 0, outline);
                Draw.circle(0.5, 0.5, size / 2.0, 0, colour);
                break;
            case 2: // circle
                if (outline != 0) Draw.circle(0.5, 0.5, size + gap + 1, Math.max(0, size + gap - t - 1), outline);
                Draw.circle(0.5, 0.5, size + gap, Math.max(0, size + gap - t), colour);
                break;
            case 3: // T
                arms(size, gap, t, colour, outline, false);
                break;
            case 4: // X
                GlStateManager.rotate(45, 0, 0, 1);
                arms(size, gap, t, colour, outline, true);
                break;
            case 5: // square
                int r = gap + size;
                if (outline != 0) Draw.outline(-r - 1, -r - 1, r * 2 + 3, r * 2 + 3, outline);
                Draw.outline(-r, -r, r * 2 + 1, r * 2 + 1, colour);
                break;
            case 6: // arrow (chevron)
                for (int i = 0; i < size; i++) {
                    Draw.rect(-i, i + gap, t, t, colour);
                    Draw.rect(i, i + gap, t, t, colour);
                }
                break;
            default:
                arms(size, gap, t, colour, outline, true);
        }
        if (c.crosshairDot && c.crosshairShape != 1) {
            if (outline != 0) Draw.rect(-1, -1, t + 2, t + 2, outline);
            Draw.rect(0, 0, t, t, colour);
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1, 1, 1, 1);
    }

    private static void arms(int size, int gap, int t, int colour, int outline, boolean top) {
        int half = t / 2;
        int[][] r = {
                {-gap - size, -half, size, t},        // left
                {gap + 1, -half, size, t},            // right
                {-half, gap + 1, t, size},            // bottom
                {-half, -gap - size, t, size},        // top
        };
        int n = top ? 4 : 3;
        if (outline != 0) for (int i = 0; i < n; i++) Draw.rect(r[i][0] - 1, r[i][1] - 1, r[i][2] + 2, r[i][3] + 2, outline);
        for (int i = 0; i < n; i++) Draw.rect(r[i][0], r[i][1], r[i][2], r[i][3], colour);
    }
}
