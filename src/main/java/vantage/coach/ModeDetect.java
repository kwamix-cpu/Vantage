package vantage.coach;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import vantage.compat.Mc;
import vantage.config.Prefs;
import vantage.replay.ReplayItems;

/**
 * Works out which gamemode you're playing from your kit (armour, weapons, heals, crystals...) plus the
 * sidebar title on UHC servers, and switches the Coach and Profile to it. Never
 * switches mid-fight. Picking a mode by hand keeps it until your kit changes to a different mode.
 */
public final class ModeDetect {
    private static final int READ_EVERY = 10;   // ticks between kit reads
    private static final int STABLE_READS = 3;  // same answer this many reads in a row before switching

    private static int tick;
    private static CoachMode candidate;
    private static int candidateReads;
    private static CoachMode detected;          // last stable detection (null: nothing recognisable)
    private static CoachMode pinned;            // detection at the time of a manual pick
    private static boolean pinActive;
    private static int switches;                // bumps on every auto switch (Profile follows it)

    private ModeDetect() {}

    /** The mode your kit looks like right now, or null. */
    public static CoachMode detected() { return detected; }

    /** Counts automatic switches, so pages can follow the newest one. */
    public static int switches() { return switches; }

    public static boolean on() { return Prefs.Coach.AUTO_MODE.on(); }

    /**
     * The kit you're playing right now: what your kit looks like when auto-detect is on (unless you picked a mode
     * yourself and your kit hasn't changed since), else the Coach's mode. Fights are ranked under this, and the
     * Profile HUD shows it, so the two always agree (the mode itself doesn't switch during a fight).
     */
    public static CoachMode playing() {
        CoachMode d = detected;
        if (!on() || d == null || (pinActive && d == pinned)) return CoachMode.current();
        return d;
    }

    /** You picked a mode yourself: keep it until your kit says something else. */
    public static void manualPick(int ordinal) {
        Prefs.Coach.MODE.set(ordinal);
        pinned = detected;
        pinActive = true;
        switches++; // the Profile follows a manual pick too
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            candidate = null;
            candidateReads = 0;
            return;
        }
        if (++tick % READ_EVERY != 0) return;
        if (vantage.session.SessionPlayer.active() != null) return;
        CoachMode now;
        try {
            now = detect(mc, mc.player);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("gamemode detect failed", t);
            return;
        }
        if (now != candidate) {
            candidate = now;
            candidateReads = 1;
            return;
        }
        if (++candidateReads < STABLE_READS || now == null) return;
        detected = now;
        if (!on() || vantage.combat.FightTracker.active()) return;
        if (pinActive) {
            if (now == pinned) return;
            pinActive = false;
        }
        if (CoachMode.current() == now) return;
        Prefs.Coach.MODE.set(now.ordinal());
        switches++;
        if (Prefs.Coach.CHAT.on()) Mc.chat(Component.literal("§5[Vantage Coach] §7Playing §f" + now.label
                + "§7: Coach and Tier Ranking switched. Change it on the Coach page."));
    }

    // ------------------------------------------------------------------ the guess

    private static CoachMode detect(Minecraft mc, Player me) {
        CoachMode hint = sidebarHint(mc);
        if (hint != null) return hint;

        int crystal = 0, mace = 0, spear = 0, wind = 0, splash = 0, totem = 0, shield = 0, axe = 0, sword = 0;
        int gap = 0, pearl = 0, bucket = 0, ranged = 0, rod = 0, head = 0, wool = 0, bed = 0;
        var inv = me.getInventory();
        int size = inv.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack st = inv.getItem(i);
            String id = ReplayItems.id(st);
            if (id == null) continue;
            int n = st.getCount();
            String p = id.startsWith("minecraft:") ? id.substring(10) : id;
            if (p.equals("end_crystal") || p.equals("respawn_anchor")) crystal += n;
            else if (p.equals("mace")) mace += n;
            else if (p.endsWith("spear")) spear += n;
            else if (p.equals("wind_charge")) wind += n;
            else if (p.equals("splash_potion")) splash += n;
            else if (p.equals("totem_of_undying")) totem += n;
            else if (p.equals("shield")) shield += n;
            else if (p.endsWith("_axe")) axe += n;
            else if (p.endsWith("_sword")) sword += n;
            else if (p.equals("golden_apple") || p.equals("enchanted_golden_apple")) gap += n;
            else if (p.equals("ender_pearl")) pearl += n;
            else if (p.equals("lava_bucket") || p.equals("water_bucket")) bucket += n;
            else if (p.equals("bow") || p.equals("crossbow")) ranged += n;
            else if (p.equals("fishing_rod")) rod += n;
            else if (p.equals("player_head") || p.contains("golden_head")) head += n;
            else if (p.endsWith("_wool")) wool += n;
            else if (p.endsWith("_bed")) bed += n;
        }
        int neth = 0, dia = 0, armour = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            String id = ReplayItems.id(me.getItemBySlot(slot));
            if (id == null) continue;
            armour++;
            if (id.contains("netherite_")) neth++;
            else if (id.contains("diamond_")) dia++;
        }
        boolean netherite = neth >= 2 && neth >= dia;

        if (crystal > 0) return CoachMode.CRYSTAL;
        if (mace > 0) return spear > 0 ? CoachMode.SPEAR_MACE : CoachMode.MACE;
        if (spear > 0 && wind > 0) return CoachMode.SPEAR_MACE;
        if (wool + bed > 0 && splash == 0 && totem == 0) return null;   // Bedwars / Skywars: no kit for it (1.3.5)
        if (bucket > 0 && gap > 0 && (ranged > 0 || rod > 0 || head > 0) && splash == 0 && totem == 0) return CoachMode.UHC;
        if (armour < 2) return null; // lobby, spawn or a menu kit: keep what you have
        if (splash >= 4) {
            if (shield > 0) return netherite ? CoachMode.SMP : CoachMode.DIA_SMP;
            return netherite ? CoachMode.NETH_POT : CoachMode.DIA_POT;
        }
        if (shield > 0) {
            if (totem > 0 || gap > 0 || pearl > 0) return netherite ? CoachMode.SMP : CoachMode.DIA_SMP;
            if (axe > 0) return CoachMode.AXE;
            return null;
        }
        if (totem > 0 && (gap > 0 || pearl > 0)) return netherite ? CoachMode.SMP : CoachMode.DIA_SMP;
        if (sword > 0 && gap == 0 && pearl == 0 && splash == 0 && totem == 0 && bucket == 0 && wool + bed == 0) return CoachMode.SWORD;
        return null;
    }

    /** UHC servers name the game in the sidebar title. */
    private static CoachMode sidebarHint(Minecraft mc) {
        try {
            var board = mc.level.getScoreboard();
            var obj = board.getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
            if (obj == null) return null;
            String t = obj.getDisplayName().getString().toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z]", "");
            if (t.contains("BEDWARS") || t.contains("SKYWARS") || t.contains("EGGWARS")) return null;
            if (t.contains("UHC")) return CoachMode.UHC;
        } catch (Throwable ignored) {
            // a server's own scoreboard shapes shouldn't break detection
        }
        return null;
    }
}
