package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import vantage.coach.GameMode;
import vantage.coach.LiveCoach;
import vantage.coach.ModeDetect;
import vantage.coach.Profile;
import vantage.combat.Cps;
import vantage.combat.FightTracker;
import vantage.config.Config;
import vantage.ui.Draw;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** The HUD modules and how they're drawn. Positions are fractions of the screen so they survive resizes. */
public final class Hud {
    public static final List<HudModule> MODULES = new ArrayList<HudModule>();

    private Hud() {}

    static {
        MODULES.add(new TextModule("fps", "FPS", 0.005, 0.01, true) {
            String text() { return Minecraft.getDebugFPS() + " FPS"; }
        });
        MODULES.add(new TextModule("cps", "CPS", 0.005, 0.06, true) {
            String text() { return Cps.left() + " | " + Cps.right() + " CPS"; }
        });
        MODULES.add(new TextModule("ping", "Ping", 0.005, 0.11, true) {
            String text() {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc.isSingleplayer() || mc.getNetHandler() == null) return "0 ms";
                NetworkPlayerInfo i = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
                return (i == null ? 0 : i.getResponseTime()) + " ms";
            }
        });
        MODULES.add(new TextModule("coords", "Coordinates", 0.005, 0.21, false) {
            String text() {
                Minecraft mc = Minecraft.getMinecraft();
                return String.format(Locale.ROOT, "%d, %d, %d", (int) Math.floor(mc.thePlayer.posX), (int) Math.floor(mc.thePlayer.posY), (int) Math.floor(mc.thePlayer.posZ));
            }
        });
        MODULES.add(new TextModule("combo", "Combo", 0.42, 0.62, true) {
            String text() { return "Combo: " + FightTracker.liveCombo; }
            public boolean visible() { return FightTracker.active(); }
        });
        MODULES.add(new TextModule("reach", "Reach", 0.52, 0.62, true) {
            String text() { return String.format(Locale.ROOT, "%.2f blocks", FightTracker.lastReach); }
            public boolean visible() { return System.currentTimeMillis() - FightTracker.lastReachAt < 2500; }
        });
        MODULES.add(new TextModule("mode", "Mode and tier", 0.005, 0.16, true) {
            String text() {
                GameMode m = ModeDetect.current();
                return m.label + "  " + Profile.of(m).tier();
            }
        });
        MODULES.add(new Keystrokes());
        MODULES.add(new HudModule("armour", "Armour", 0.005, 0.70, true) {
            public int[] draw(boolean editor) {
                Minecraft mc = Minecraft.getMinecraft();
                int y = 0, w = 0;
                for (int i = 3; i >= 0; i--) {
                    ItemStack s = mc.thePlayer.inventory.armorInventory[i];
                    if (s == null) continue;
                    item(s, 0, y);
                    String d = s.isItemStackDamageable() ? String.valueOf(s.getMaxDamage() - s.getItemDamage()) : "";
                    Draw.shadow(d, 18, y + 4, Draw.TEXT);
                    w = Math.max(w, 18 + Draw.width(d));
                    y += 16;
                }
                if (y == 0 && editor) { Draw.shadow("Armour", 0, 0, Draw.DIM); return new int[]{40, 10}; }
                return new int[]{Math.max(w, 16), Math.max(y, 10)};
            }
        });
        MODULES.add(new HudModule("potions", "Potion effects", 0.80, 0.30, true) {
            public int[] draw(boolean editor) {
                Minecraft mc = Minecraft.getMinecraft();
                @SuppressWarnings("unchecked")
                Collection<PotionEffect> fx = mc.thePlayer.getActivePotionEffects();
                int y = 0, w = 0;
                for (PotionEffect e : fx) {
                    Potion p = Potion.potionTypes[e.getPotionID()];
                    String s = I18n.format(p.getName()) + (e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "") + "  " + Potion.getDurationString(e);
                    Draw.shadow(s, 0, y, p.getLiquidColor() | 0xFF000000);
                    w = Math.max(w, Draw.width(s));
                    y += 10;
                }
                if (y == 0 && editor) { Draw.shadow("Speed II 1:30", 0, 0, Draw.DIM); return new int[]{Draw.width("Speed II 1:30"), 10}; }
                return new int[]{Math.max(w, 10), Math.max(y, 10)};
            }
        });
        MODULES.add(new OpponentModule());
        MODULES.add(new CoachPanel());
        MODULES.add(new FightSummary());
    }

    public static HudModule byId(String id) {
        for (HudModule m : MODULES) if (m.id.equals(id)) return m;
        return null;
    }

    /** Draws every module that's on; called after the vanilla HUD. */
    public static void render(boolean editor) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        if (!editor && (mc.gameSettings.showDebugInfo || mc.gameSettings.hideGUI)) return;
        ScaledResolution sr = new ScaledResolution(mc);
        float scale = Config.get().hudScale;
        for (HudModule m : MODULES) {
            if (!m.on() || !editor && !m.visible()) continue;
            int px = (int) Math.round(m.x() * sr.getScaledWidth());
            int py = (int) Math.round(m.y() * sr.getScaledHeight());
            GlStateManager.pushMatrix();
            GlStateManager.translate(px, py, 0);
            GlStateManager.scale(scale, scale, 1);
            int[] size = m.draw(editor);
            m.w = size[0];
            m.h = size[1];
            GlStateManager.popMatrix();
        }
        GlStateManager.color(1, 1, 1, 1);
    }

    static void item(ItemStack s, int x, int y) {
        Minecraft mc = Minecraft.getMinecraft();
        GlStateManager.enableRescaleNormal();
        net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(s, x, y);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.enableBlend();
    }

    /** A module that's one line of text on an optional dark pill. */
    abstract static class TextModule extends HudModule {
        TextModule(String id, String name, double x, double y, boolean on) { super(id, name, x, y, on); }

        abstract String text();

        public int[] draw(boolean editor) {
            String t = text();
            int w = Draw.width(t) + 8;
            if (Config.get().hudBackground) Draw.round(0, 0, w, 14, 0x90000000);
            Draw.shadow(t, 4, 3, Draw.TEXT);
            return new int[]{w, 14};
        }
    }
}
