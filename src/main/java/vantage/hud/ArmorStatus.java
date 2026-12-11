package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import vantage.config.BoolOption;
import vantage.config.IntOption;
import vantage.ui.Theme;
import vantage.compat.Gfx;

/** Your armour (and held item) with how much durability each piece has left, red below a warning level. */
public final class ArmorStatus extends HudModule {
    final IntOption warn = own(new IntOption("hud.armor.warn", "Damage warning", "Below this much durability a piece turns red and pulses", 25, 5, 60, 5, v -> v + "%"));
    final BoolOption held = own(new BoolOption("hud.armor.held", "Held item", "Also show the item in your main hand when it can break", true));
    final BoolOption percent = own(new BoolOption("hud.armor.percent", "Show percent", "Write the durability left as a percentage (off: the number of uses)", true));

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    static final int ROW = 18, W = 92;
    private ItemStack[] sample;

    ArmorStatus() {
        super("armor", "Armour status", "Your armour's durability, so you know when a piece is about to break", false, 5, -6, 0, true, 0);
    }

    @Override public Theme.Icon icon() { return Theme.Icon.SHIELD; }

    @Override public int width(Font f) { return W; }

    @Override public int height(Font f) { return 6 + ROW * 5; }

    @Override public boolean active() {
        var pl = Minecraft.getInstance().player;
        if (pl == null) return false;
        for (EquipmentSlot s : SLOTS) if (!pl.getItemBySlot(s).isEmpty()) return true;
        return held.on() && pl.getMainHandItem().isDamageableItem();
    }

    private ItemStack[] samples() {
        if (sample == null) {
            ItemStack[] s = {new ItemStack(Items.DIAMOND_HELMET), new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.DIAMOND_LEGGINGS),
                    new ItemStack(Items.DIAMOND_BOOTS), new ItemStack(Items.DIAMOND_SWORD)};
            float[] left = {0.92f, 0.71f, 0.18f, 0.55f, 0.84f};
            for (int i = 0; i < s.length; i++) s[i].setDamageValue(Math.round(s[i].getMaxDamage() * (1 - left[i])));
            sample = s;
        }
        return sample;
    }

    @Override public void draw(Gfx g, Font f, boolean p) {
        ItemStack[] items = new ItemStack[5];
        var pl = Minecraft.getInstance().player;
        if (p || pl == null) items = samples();
        else {
            for (int i = 0; i < 4; i++) items[i] = pl.getItemBySlot(SLOTS[i]);
            items[4] = held.on() && pl.getMainHandItem().isDamageableItem() ? pl.getMainHandItem() : ItemStack.EMPTY;
        }
        int rows = 0;
        for (ItemStack s : items) if (s != null && !s.isEmpty()) rows++;
        int h = 6 + ROW * Math.max(1, rows);
        panel(g, W, h, false);
        int y = 3;
        boolean pulse = (System.currentTimeMillis() / 400) % 2 == 0;
        for (ItemStack s : items) {
            if (s == null || s.isEmpty()) continue;
            g.item(s, 4, y + 1);
            int bx = 24, bw = W - bx - 6;
            if (s.isDamageableItem() && s.getMaxDamage() > 0) {
                int max = s.getMaxDamage(), left = max - s.getDamageValue();
                float frac = left / (float) max;
                boolean low = frac * 100 < warn.i();
                int col = low ? Theme.BAD : frac < 0.5f ? Theme.WARN : highlight();
                String t = percent.on() ? Math.round(frac * 100) + "%" : String.valueOf(left);
                text(g, f, t, bx, y + 1, low && pulse ? Theme.BAD : Theme.TEXT);
                Theme.pill(g, bx, y + 11, bw, 3, 0x40FFFFFF);
                int fw = Math.max(3, Math.round(bw * frac));
                if (low) Theme.pill(g, bx, y + 11, fw, 3, col);
                else Theme.gradientPill(g, bx, y + 11, fw, 3, col, Theme.mix(col, Theme.ACCENT2, 0.6f));
            } else {
                text(g, f, "∞", bx, y + 5, Theme.LABEL);
            }
            y += ROW;
        }
    }
}
