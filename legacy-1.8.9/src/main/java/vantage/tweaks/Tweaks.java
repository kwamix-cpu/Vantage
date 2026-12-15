package vantage.tweaks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;
import vantage.coach.GameMode;
import vantage.coach.ModeDetect;
import vantage.coach.Profile;
import vantage.config.Config;

/** Small quality-of-life tweaks: auto sprint, fullbright, and your own nametag with your skill tier. */
public final class Tweaks {
    private static float savedGamma = -1;

    private Tweaks() {}

    public static void tick(Minecraft mc) {
        Config c = Config.get();
        EntityPlayerSP me = mc.thePlayer;
        if (me == null) return;
        if (c.toggleSprint && mc.currentScreen == null && !me.isSneaking() && me.movementInput.moveForward > 0
                && !me.isCollidedHorizontally && me.getFoodStats().getFoodLevel() > 6 && !me.isUsingItem()) {
            me.setSprinting(true);
        }
        if (c.fullbright) {
            if (savedGamma < 0) savedGamma = mc.gameSettings.gammaSetting;
            mc.gameSettings.gammaSetting = 100f;
        } else if (savedGamma >= 0) {
            mc.gameSettings.gammaSetting = savedGamma;
            savedGamma = -1;
        }
    }

    /** Puts your gamma back before the game saves options, so fullbright never sticks in options.txt. */
    public static void restoreGamma(Minecraft mc) {
        if (savedGamma >= 0) mc.gameSettings.gammaSetting = savedGamma;
    }

    /**
     * Draws a tag above a player's head: your own name in third person (vanilla hides it) and your skill tier
     * for the mode you're in.
     */
    public static void nametag(EntityPlayer p, double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        Config c = Config.get();
        if (p != mc.thePlayer || mc.gameSettings.thirdPersonView == 0 || p.isInvisible() || !c.ownNametag) return;
        GameMode m = ModeDetect.current();
        String tier = Profile.of(m).tier();
        boolean showTier = c.tierTag && !"Unranked".equals(tier);
        String name = p.getDisplayName().getFormattedText();
        String tag = showTier ? tier + " §7| §r" + name : name;
        int tierColour = Profile.tierColour(tier);
        RenderManager rm = mc.getRenderManager();
        FontRenderer fr = mc.fontRendererObj;
        float scale = 0.016666668F * 1.6F;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y + p.height + 0.5F, (float) z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-rm.playerViewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(rm.playerViewX * (mc.gameSettings.thirdPersonView == 2 ? -1 : 1), 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-scale, -scale, scale);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        int half = fr.getStringWidth(tag) / 2;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        GlStateManager.disableTexture2D();
        wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
        wr.pos(-half - 1, -1, 0).color(0f, 0f, 0f, 0.25f).endVertex();
        wr.pos(-half - 1, 8, 0).color(0f, 0f, 0f, 0.25f).endVertex();
        wr.pos(half + 1, 8, 0).color(0f, 0f, 0f, 0.25f).endVertex();
        wr.pos(half + 1, -1, 0).color(0f, 0f, 0f, 0.25f).endVertex();
        t.draw();
        GlStateManager.enableTexture2D();
        if (showTier) {
            fr.drawString(tier, -half, 0, tierColour);
            fr.drawString(tag.substring(tier.length()), -half + fr.getStringWidth(tier), 0, 0xFFFFFFFF);
        } else {
            fr.drawString(tag, -half, 0, 0xFFFFFFFF);
        }
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }
}
