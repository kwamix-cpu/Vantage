package vantage.replay;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import vantage.compat.Mc;

import java.util.HashMap;
import java.util.Map;

/** Held items and armour for the 3D replay: saved as item ids, turned back into item stacks on playback. */
public final class ReplayItems {
    /** Gear slots saved at the start of a fight, in this order. */
    public static final EquipmentSlot[] GEAR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private static final Map<String, ItemStack> CACHE = new HashMap<>();

    private ReplayItems() {}

    public static String id(ItemStack s) {
        try {
            if (s == null || s.isEmpty()) return null;
            return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public static String mainHandId(Player p) {
        return id(p.getItemBySlot(EquipmentSlot.MAINHAND));
    }

    public static String[] gearIds(Player p) {
        String[] out = new String[GEAR.length];
        for (int i = 0; i < GEAR.length; i++) out[i] = id(p.getItemBySlot(GEAR[i]));
        return out;
    }

    /** Exact copies (enchantment glint, dye colours) for replays watched in the same session. */
    public static Object[] gearStacks(Player p) {
        Object[] out = new Object[GEAR.length + 1];
        for (int i = 0; i < GEAR.length; i++) out[i] = p.getItemBySlot(GEAR[i]).copy();
        out[GEAR.length] = p.getItemBySlot(EquipmentSlot.MAINHAND).copy();
        return out;
    }

    /** An item stack for a saved id, or EMPTY. */
    public static ItemStack stack(String id) {
        if (id == null || id.isEmpty()) return ItemStack.EMPTY;
        ItemStack cached = CACHE.get(id);
        if (cached != null) return cached.copy();
        ItemStack made = ItemStack.EMPTY;
        try {
            // direct call: on 1.21.11 the game's names are obfuscated at runtime, so lookups by method name would fail
            Item item = BuiltInRegistries.ITEM.getOptional((net.minecraft.resources.Identifier) Mc.parseId(id)).orElse(null);
            if (item != null) made = new ItemStack(item);
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("replay item lookup failed for {}", id, t);
        }
        CACHE.put(id, made);
        return made.copy();
    }
}
