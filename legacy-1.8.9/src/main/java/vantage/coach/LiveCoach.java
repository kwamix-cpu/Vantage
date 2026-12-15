package vantage.coach;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import vantage.combat.FightTracker;
import vantage.config.Config;
import vantage.data.FightRecord;

/**
 * Reads the fight as it happens and picks one short tip for the coach panel, tuned to the Hypixel mode you're in.
 * A tip stays up for at least 1.5 s so it can be read; an urgent one (edge behind you, low health) can cut in.
 */
public final class LiveCoach {
    private static String tip = "";
    private static int tipColour = 0xFFE9EEF6;
    private static long tipAt;
    private static int priority;

    private LiveCoach() {}

    public static String tip() { return tip; }

    public static int colour() { return tipColour; }

    public static boolean showing() { return !tip.isEmpty() && System.currentTimeMillis() - tipAt < 4000; }

    public static void tick(Minecraft mc) {
        Config c = Config.get();
        if (!c.coachOn || !c.coachLive) { tip = ""; return; }
        EntityPlayerSP me = mc.thePlayer;
        EntityPlayer opp = FightTracker.opponent();
        FightRecord f = FightTracker.current();
        if (me == null || opp == null || f == null) return;
        GameMode mode = ModeDetect.current();
        double dist = me.getDistanceToEntity(opp);
        float hp = me.getHealth(), max = me.getMaxHealth();

        // urgent first
        if (mode.voidMode() && edgeBehind(mc, me, opp)) { say("Edge behind you: strafe sideways, don't back up", 3, 0xFFFF5A5F); return; }
        if (mode == GameMode.NODEBUFF && hp <= 8 && dist > 4) { say("Pot now: you have space", 3, 0xFFFF5A5F); return; }
        if (mode == GameMode.NODEBUFF && hp <= 6 && FightTracker.liveTheirCombo >= 2) { say("Low and comboed: pearl out, then pot", 3, 0xFFFF5A5F); return; }
        if (mode.grades(Skill.HEALS) && hp <= max * 0.35 && dist > 6 && hasGapple(me)) { say("Space to heal: eat now", 3, 0xFFFFC53D); return; }
        if (mode.grades(Skill.HEALS) && hp <= max * 0.35 && dist <= 6) { say("Low: back off before you eat", 2, 0xFFFFC53D); return; }

        int theirs = FightTracker.liveTheirCombo, mine = FightTracker.liveCombo;
        if (theirs >= 3) {
            switch (mode) {
                case SUMO: say("Comboed: jump reset and strafe hard to one side", 2, 0xFFFFC53D); return;
                case BOXING: case COMBO: say("Comboed: strafe out and jump reset, then hit select", 2, 0xFFFFC53D); return;
                case CLASSIC: case OP: case UHC: case SKYWARS_DUEL: case SKYWARS:
                    say(holding(me, Items.fishing_rod) || hasRod(me) ? "Comboed: rod them to break it" : "Comboed: block-hit and strafe out", 2, 0xFFFFC53D); return;
                case NODEBUFF: say("Comboed: block-hit, strafe out, pot when clear", 2, 0xFFFFC53D); return;
                default: say("Comboed: block-hit and strafe out to the side", 2, 0xFFFFC53D); return;
            }
        }
        if (mine >= 3) { say(mine >= 6 ? "Combo " + mine + ": keep W-tapping, aim up with them" : "Combo going: W-tap every hit", 1, 0xFF3DDC84); return; }
        if (mode == GameMode.BOW) { say(dist < 8 ? "Too close: back off and strafe while drawing" : "Strafe while drawing; lead your shot", 1, 0xFF22D3EE); return; }
        if (mode.usesRod() && dist > 3.5 && dist < 7 && hasRod(me) && !holding(me, Items.fishing_rod)) { say("Rod range: rod them, then sprint-hit", 1, 0xFF22D3EE); return; }
        if (mode.usesBow() && dist > 15 && hasBow(me)) { say("Far: bow them while they come in", 1, 0xFF22D3EE); return; }
        if (f.landed + f.taken >= 8 && f.accuracy() < 0.4 && f.attacksInRange + f.missedSwings > 10) { say("Missing a lot: slow your clicks, aim at their chest", 1, 0xFFFFC53D); return; }
        if (f.landed >= 6 && f.wTapHits < f.landed * 0.4 && mode.grades(Skill.W_TAPS)) { say("Few sprint hits: W-tap between hits", 1, 0xFFFFC53D); return; }
        if (dist > 6) { say("Out of range: strafe back in, not straight at them", 0, 0xFFAEB8C8); return; }
        if (dist > 3.6) { say("Closing in: be first into reach", 0, 0xFFAEB8C8); return; }
        if (dist < 2.0 && mode != GameMode.BOXING && mode != GameMode.COMBO) { say("Too close: S-tap back to about 3 blocks", 0, 0xFFAEB8C8); return; }
        say(mode == GameMode.SUMO ? "Hold the middle; hit as they step in" : "Edge of reach: let them step into your hit", 0, 0xFFAEB8C8);
    }

    private static void say(String s, int prio, int colour) {
        long now = System.currentTimeMillis();
        if (s.equals(tip)) { tipAt = now; return; }
        if (now - tipAt < 1500 && prio <= priority && showing()) return;
        tip = s;
        tipColour = colour;
        tipAt = now;
        priority = prio;
    }

    /** True when there's a drop within two blocks behind you (away from the opponent). */
    static boolean edgeBehind(Minecraft mc, EntityPlayerSP me, EntityPlayer opp) {
        double dx = me.posX - opp.posX, dz = me.posZ - opp.posZ;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 0.01) return false;
        dx /= len;
        dz /= len;
        int y = MathHelper.floor_double(me.posY) - 1;
        for (double step = 1.0; step <= 2.0; step += 0.5) {
            BlockPos pos = new BlockPos(me.posX + dx * step, y, me.posZ + dz * step);
            boolean air = true;
            for (int down = 0; down < 4; down++) {
                if (mc.theWorld.getBlockState(pos.down(down)).getBlock().getMaterial() != Material.air) { air = false; break; }
            }
            if (air) return true;
        }
        return false;
    }

    private static boolean holding(EntityPlayerSP me, Object item) {
        ItemStack s = me.getHeldItem();
        return s != null && s.getItem() == item;
    }

    private static boolean has(EntityPlayerSP me, Object item) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = me.inventory.mainInventory[i];
            if (s != null && s.getItem() == item) return true;
        }
        return false;
    }

    private static boolean hasRod(EntityPlayerSP me) { return has(me, Items.fishing_rod); }

    private static boolean hasBow(EntityPlayerSP me) { return has(me, Items.bow); }

    private static boolean hasGapple(EntityPlayerSP me) { return has(me, Items.golden_apple) || has(me, Items.skull); }

    /** One line of advice for after a fight, aimed at the weakest skill of that fight. */
    public static String afterFight(FightRecord f) {
        String worst = null;
        int lo = 101;
        for (java.util.Map.Entry<String, Integer> e : f.skills.entrySet()) if (e.getValue() < lo) { lo = e.getValue(); worst = e.getKey(); }
        if (worst == null) return "";
        Skill s;
        try { s = Skill.valueOf(worst); } catch (IllegalArgumentException ex) { return ""; }
        return s.label + ": " + Advice.forSkill(s, GameMode.byName(f.mode));
    }
}
