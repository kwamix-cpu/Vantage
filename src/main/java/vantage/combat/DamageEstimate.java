package vantage.combat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * How much damage one of your melee hits does, worked out on your side the way the game does it: your attack damage
 * (weapon and Strength) and Sharpness, scaled by attack charge, crits, mace fall damage, then their armour, armour
 * toughness and Protection. The client never hears the exact number, so this is an estimate: it can't see Resistance
 * on them, and a hit inside their hurt cooldown counts in full.
 *
 * <p>The idea of tracking damage dealt and taken per fight (and counting absorption in damage taken) comes from
 * Lounmala's Damage Statistics mod; the formulas here are written fresh from vanilla's combat rules.
 */
public final class DamageEstimate {
    private DamageEstimate() {}

    /** The damage this hit should do, in half-hearts, or -1 if it can't be worked out. */
    public static double hit(Player me, LivingEntity target, float charge, boolean crit) {
        try {
            ItemStack hand = me.getMainHandItem();
            double base = me.getAttributeValue(Attributes.ATTACK_DAMAGE);
            int sharp = level(hand, Enchantments.SHARPNESS);
            double ench = sharp > 0 ? 0.5 * sharp + 0.5 : 0;

            double dmg = base * (0.2 + charge * charge * 0.8);
            ench *= charge;
            if (crit) dmg *= 1.5;
            if ("minecraft:mace".equals(String.valueOf(BuiltInRegistries.ITEM.getKey(hand.getItem()))) && me.fallDistance > 1.5) {
                double f = me.fallDistance;
                dmg += f <= 3 ? 4 * f : f <= 8 ? 12 + 2 * (f - 3) : 22 + (f - 8);
            }
            dmg += ench;

            // armour and toughness
            double armour = target.getAttributeValue(Attributes.ARMOR);
            double tough = target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            double cut = Math.max(armour * 0.2, Math.min(20, armour - dmg / (2 + tough / 4)));
            dmg *= 1 - cut / 25;

            // Protection on their armour: 1 point a level, capped at 20 (80%)
            int prot = 0;
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                prot += level(target.getItemBySlot(slot), Enchantments.PROTECTION);
            }
            dmg *= 1 - Math.min(20, prot) / 25.0;
            return Math.max(0, dmg);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Whether you're holding a sword (sweep hits need one). */
    public static boolean holdingSword(Player me) {
        try {
            return String.valueOf(BuiltInRegistries.ITEM.getKey(me.getMainHandItem().getItem())).endsWith("_sword");
        } catch (Throwable t) {
            return false;
        }
    }

    private static int level(ItemStack st, ResourceKey<Enchantment> key) {
        if (st == null || st.isEmpty()) return 0;
        try {
            for (var e : st.getEnchantments().entrySet()) if (e.getKey().is(key)) return e.getIntValue();
        } catch (Throwable ignored) {
        }
        return 0;
    }
}
