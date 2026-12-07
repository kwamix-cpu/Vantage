package vantage.replay;


import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/** Held items and armour for the 3D replay: saved as item ids, turned back into item stacks on playback. */
public final class ReplayItems {
    /** Gear slots saved at the start of a fight, in this order. */
    public static final EquipmentSlot[] GEAR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private static final Map<String, ItemStack> CACHE = new HashMap<>();
    private static Method lookup;
    private static boolean lookupSearched;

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

    /** An item stack for a saved id, or EMPTY. Looked up by reflection so a renamed registry method cannot break the build. */
    public static ItemStack stack(String id) {
        if (id == null || id.isEmpty()) return ItemStack.EMPTY;
        ItemStack cached = CACHE.get(id);
        if (cached != null) return cached.copy();
        ItemStack made = ItemStack.EMPTY;
        try {
            Method m = lookup();
            if (m != null) {
                Object o = m.invoke(BuiltInRegistries.ITEM, Identifier.parse(id));
                if (o instanceof java.util.Optional<?> opt) o = opt.orElse(null);
                if (o != null && !(o instanceof Item)) o = o.getClass().getMethod("value").invoke(o); // a Holder
                if (o instanceof Item item) made = new ItemStack(item);
            }
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("replay item lookup failed for {}", id, t);
        }
        CACHE.put(id, made);
        return made.copy();
    }

    private static Method lookup() {
        if (lookupSearched) return lookup;
        lookupSearched = true;
        for (String name : new String[]{"getValue", "get"}) {
            for (Method m : BuiltInRegistries.ITEM.getClass().getMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 1 && m.getParameterTypes()[0].isAssignableFrom(Identifier.class)) {
                    lookup = m;
                    return m;
                }
            }
        }
        return null;
    }
}
