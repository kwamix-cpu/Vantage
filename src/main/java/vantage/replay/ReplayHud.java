package vantage.replay;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.HashMap;
import java.util.Map;

/**
 * What your HUD showed during a fight (1.3.5-beta.14 on), so "Your view" in the 3D replay shows the same
 * hotbar, hunger, XP and armour you saw. Saved only when it changes, as one line of text:
 * slot|food|absorption|xp level|xp progress (per mille)|9 hotbar items|off-hand|head|chest|legs|feet,
 * each item as id[*count][!][#potion] (! = enchanted).
 */
public final class ReplayHud {
    public static final EquipmentSlot[] WORN = {EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public int slot;
    public int food = 20;
    public float absorption;
    public int xpLevel;
    public float xpProgress;
    public final ItemStack[] hotbar = new ItemStack[9];
    /** Off-hand, head, chest, legs, feet (as {@link #WORN}). */
    public final ItemStack[] worn = new ItemStack[WORN.length];

    private ReplayHud() {}

    // ------------------------------------------------------------------ recording

    /** Your HUD right now, as a line. */
    public static String of(Player p) {
        StringBuilder b = new StringBuilder(160);
        var inv = p.getInventory();
        b.append(inv.getSelectedSlot()).append('|')
                .append(p.getFoodData().getFoodLevel()).append('|')
                .append(Math.round(p.getAbsorptionAmount())).append('|')
                .append(p.experienceLevel).append('|')
                .append(Math.round(p.experienceProgress * 1000));
        for (int i = 0; i < 9; i++) b.append('|').append(item(inv.getItem(i)));
        for (EquipmentSlot s : WORN) b.append('|').append(item(p.getItemBySlot(s)));
        return b.toString();
    }

    private static String item(ItemStack s) {
        String id = ReplayItems.id(s);
        if (id == null) return "";
        StringBuilder b = new StringBuilder(id);
        if (s.getCount() > 1) b.append('*').append(s.getCount());
        try {
            if (s.hasFoil()) b.append('!');
            PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
            if (pc != null) pc.potion().flatMap(Holder::unwrapKey).ifPresent(k -> b.append('#').append(k.identifier()));
        } catch (Throwable ignored) {
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ playback

    private static final Map<String, ReplayHud> CACHE = new HashMap<>();

    /** The HUD for a saved line (cached, so the same line gives the same item stacks), or null. */
    public static ReplayHud parse(String line) {
        if (line == null || line.isEmpty()) return null;
        ReplayHud h = CACHE.get(line);
        if (h != null) return h;
        try {
            String[] f = line.split("\\|", -1);
            if (f.length < 5 + 9 + WORN.length) return null;
            h = new ReplayHud();
            h.slot = Math.max(0, Math.min(8, Integer.parseInt(f[0])));
            h.food = Integer.parseInt(f[1]);
            h.absorption = Float.parseFloat(f[2]);
            h.xpLevel = Integer.parseInt(f[3]);
            h.xpProgress = Integer.parseInt(f[4]) / 1000f;
            for (int i = 0; i < 9; i++) h.hotbar[i] = stack(f[5 + i]);
            for (int i = 0; i < WORN.length; i++) h.worn[i] = stack(f[14 + i]);
        } catch (Exception e) {
            return null;
        }
        if (CACHE.size() > 2000) CACHE.clear();
        CACHE.put(line, h);
        return h;
    }

    private static ItemStack stack(String s) {
        if (s == null || s.isEmpty()) return ItemStack.EMPTY;
        String potion = null;
        int hash = s.indexOf('#');
        if (hash >= 0) {
            potion = s.substring(hash + 1);
            s = s.substring(0, hash);
        }
        boolean foil = s.endsWith("!");
        if (foil) s = s.substring(0, s.length() - 1);
        int count = 1;
        int star = s.indexOf('*');
        if (star >= 0) {
            try {
                count = Integer.parseInt(s.substring(star + 1));
            } catch (NumberFormatException ignored) {
            }
            s = s.substring(0, star);
        }
        ItemStack st = ReplayItems.stack(s);
        if (st.isEmpty()) return st;
        st.setCount(Math.max(1, Math.min(st.getMaxStackSize(), count)));
        try {
            if (foil) st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            if (potion != null) {
                Holder<Potion> h = BuiltInRegistries.POTION.get(Identifier.parse(potion)).orElse(null);
                if (h != null) st.set(DataComponents.POTION_CONTENTS, new PotionContents(h));
            }
        } catch (Throwable ignored) {
        }
        return st;
    }
}
