package vantage.replay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * Watching a replay through a player's eyes ("Your view" and "Their view" in the 3D replay, "Their view"
 * in a session replay) looks like playing: the camera is that player, so the game draws the world from
 * their eyes without their body, and the game's own HUD and first-person hand are pointed at them
 * instead of at you (see the PovHand and PovHud mixins): their hotbar, hearts, hunger, armour, XP bar
 * and held item, with the hand swinging, swapping items and lagging behind the look like yours does.
 */
public final class PovView {
    private PovView() {}

    /** Set every frame by the 3D replay and the session camera: whose eyes the camera is in, or null. */
    private static AbstractClientPlayer replay, session;

    public static void setReplay(AbstractClientPlayer p) { replay = p; }

    public static void setSession(AbstractClientPlayer p) { session = p; }

    /** The player being watched in first person right now, or null when that isn't happening. */
    public static AbstractClientPlayer player() {
        AbstractClientPlayer p = replay != null ? replay : session;
        if (p == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || p == mc.player || p.isRemoved() || mc.getCameraEntity() != p) return null;
        if (!mc.options.getCameraType().isFirstPerson()) return null;
        return p;
    }

    /**
     * Their armour points, from what they wear. A copy in the replay never gets its armour from the server
     * (the game works it out on the server side only), so it is added up here from the items themselves.
     */
    public static int armor(AbstractClientPlayer p) {
        double[] sum = {0};
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            try {
                p.getItemBySlot(slot).forEachModifier(slot, (attr, mod) -> {
                    if (attr.value() == Attributes.ARMOR.value() && mod.operation() == AttributeModifier.Operation.ADD_VALUE) sum[0] += mod.amount();
                });
            } catch (Throwable ignored) {
            }
        }
        return Math.max(0, Math.min(30, (int) Math.floor(sum[0])));
    }

    // ------------------------------------------------------------------ the hand, as the game does it for you

    /** The items the hand shows (they lag a swap by a few ticks, like yours), and how far each hand is raised. */
    public static ItemStack mainItem = ItemStack.EMPTY, offItem = ItemStack.EMPTY;
    public static float mainH = 1, oMainH = 1, offH = 1, oOffH = 1;
    /** The hand trails the look a little (xBob/yBob on your own player). */
    public static float xBob, xBobO, yBob, yBobO;
    private static AbstractClientPlayer handsOf;
    /** Ticks since their last swing or item change (the game's attack and item-swap timers, kept here for them). */
    private static int sinceSwing = 1000;
    private static boolean lastSwinging;
    private static int lastSwingTime;
    private static ItemStack lastMain = ItemStack.EMPTY;

    /** Once a client tick, like the game's own hand for you. */
    public static void tick() {
        AbstractClientPlayer p = player();
        if (p == null) {
            handsOf = null;
            return;
        }
        ItemStack nm = p.getMainHandItem(), no = p.getOffhandItem();
        float xr = p.getViewXRot(1), yr = p.getViewYRot(1);
        if (p != handsOf) {
            handsOf = p;
            mainItem = nm;
            offItem = no;
            mainH = oMainH = offH = oOffH = 1;
            xBob = xBobO = xr;
            yBob = yBobO = yr;
            sinceSwing = 1000;
            lastSwinging = vantage.compat.Mc.swinging(p);
            lastSwingTime = vantage.compat.Mc.swingTime(p);
            lastMain = nm.copy();
            return;
        }
        // Every swing (hit or miss) and every switch to another item restarts the attack cooldown, and while
        // it recharges the held item dips and comes back up, as it does in your own hand
        boolean newSwing = vantage.compat.Mc.swinging(p) && (!lastSwinging || vantage.compat.Mc.swingTime(p) < lastSwingTime);
        lastSwinging = vantage.compat.Mc.swinging(p);
        lastSwingTime = vantage.compat.Mc.swingTime(p);
        if (newSwing || !ItemStack.isSameItem(lastMain, nm)) sinceSwing = 0;
        lastMain = nm.copy();
        float charge = Mth.clamp((sinceSwing + 1f) / cooldownTicks(nm), 0, 1);
        if (sinceSwing < 1000) sinceSwing++;
        oMainH = mainH;
        oOffH = offH;
        if (ItemStack.matches(mainItem, nm)) mainItem = nm;
        if (ItemStack.matches(offItem, no)) offItem = no;
        float mainTarget = mainItem != nm ? 0 : charge * charge * charge, offTarget = offItem != no ? 0 : 1;
        mainH += Mth.clamp(mainTarget - mainH, -0.4f, 0.4f);
        offH += Mth.clamp(offTarget - offH, -0.4f, 0.4f);
        if (mainH < 0.1f) mainItem = nm;
        if (offH < 0.1f) offItem = no;
        xBobO = xBob;
        yBobO = yBob;
        xBob += (xr - xBob) * 0.5f;
        yBob += Mth.wrapDegrees(yr - yBob) * 0.5f;
    }

    /**
     * The attack cooldown for a held item, in ticks: 20 / attack speed, from the item itself (a copy in the
     * replay never gets the item's attack speed from the server; the game works it out on the server side).
     */
    static float cooldownTicks(ItemStack held) {
        double[] speed = {4}; // a player's base attack speed
        try {
            held.forEachModifier(EquipmentSlot.MAINHAND, (attr, mod) -> {
                if (attr.value() == Attributes.ATTACK_SPEED.value() && mod.operation() == AttributeModifier.Operation.ADD_VALUE) speed[0] += mod.amount();
            });
        } catch (Throwable ignored) {
        }
        return (float) (20.0 / Math.max(0.1, speed[0]));
    }

    /** How far the hand trails the look this frame (degrees), for the hand's sway. */
    public static float swayX(AbstractClientPlayer p, float pt) {
        return p.getViewXRot(pt) - Mth.lerp(pt, xBobO, xBob);
    }

    public static float swayY(AbstractClientPlayer p, float pt) {
        return Mth.wrapDegrees(p.getViewYRot(pt) - (yBobO + Mth.wrapDegrees(yBob - yBobO) * pt));
    }

    /** 0 (lowered) to 1 (raised) for a hand this frame. */
    public static float height(boolean main, float pt) {
        return main ? Mth.lerp(pt, oMainH, mainH) : Mth.lerp(pt, oOffH, offH);
    }
}
