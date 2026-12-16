package vantage.ui;

import net.minecraft.client.gui.Font;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.config.ColorOption;
import vantage.config.IntOption;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.config.TextOption;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import vantage.compat.Gfx;

/** The standard menu widgets. Every row is the same height family so pages line up. */
public final class Widgets {
    public static final int ROW = 30, SLIDER = 34, PAD = 8, COMPACT = 22;

    private Widgets() {}

    // ------------------------------------------------------------------ small controls (draw only)

    public static void switchKnob(Gfx g, int x, int y, float anim, boolean enabled) {
        int track = Theme.mix(Theme.OFF, Theme.accent(), anim);
        if (!enabled) track = Theme.CONTROL;
        if (anim > 0.02f) Theme.pill(g, x - 1, y - 1, 26, 14, Theme.alpha(Theme.accent(), Math.round(50 * anim)));  // a soft glow when on
        Theme.pill(g, x, y, 24, 12, track);
        if (anim < 0.98f) Theme.pill(g, x, y, 24, 12, Theme.alpha(0xFFFFFF, Math.round(14 * (1 - anim))));
        int kx = x + 2 + Math.round(anim * 12);
        Theme.pill(g, kx, y + 2, 8, 8, enabled ? (anim > 0.5f ? 0xFFFFFFFF : Theme.LABEL) : Theme.DIM);
    }

    static void button(Gfx g, Font f, int x, int y, int w, int h, String text, Theme.Icon icon,
                       boolean primary, boolean hot, boolean enabled) {
        if (enabled && primary) {
            // the accent fading into its violet partner, like the mockup's highlighted buttons
            int a = hot ? Theme.lighten(Theme.accent()) : Theme.accent(), b = hot ? Theme.lighten(Theme.accent2()) : Theme.accent2();
            Theme.gradientBox(g, x, y, w, h, a, Theme.mix(a, b, 0.55f));
            Theme.gloss(g, x, y, w, h);
        } else {
            Theme.card(g, x, y, w, h, enabled && hot ? Theme.ROW_HOVER : Theme.CONTROL, enabled && hot);
        }
        int tw = Theme.width(f, text) + (icon != null ? 11 : 0);
        int tx = x + (w - tw) / 2;
        int col = enabled ? Theme.TEXT : Theme.DIM;
        if (icon != null) {
            Theme.icon(g, icon, tx, y + (h - 8) / 2, col);
            tx += 11;
        }
        Theme.text(g, f, text, tx, y + (h - 8) / 2, col);
    }

    private static final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<String> HEX = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();

    /** "#RRGGBB" for a colour, remembered: colour rows show the same few every frame. */
    static String hex(int argb) {
        int rgb = argb & 0xFFFFFF;
        String s = HEX.get(rgb);
        if (s == null) {
            if (HEX.size() > 256) HEX.clear();   // dragging in the picker makes many
            s = String.format("#%06X", rgb);
            HEX.put(rgb, s);
        }
        return s;
    }

    /** Live text on menu pages is re-read this often instead of every frame (5 times a second). */
    static final long REFRESH_MS = 200;

    // ------------------------------------------------------------------ option rows

    /**
     * A shorter row for any option, for pages with several columns: the description moves into a tooltip
     * on the row instead of being written under the label.
     */
    public static Widget compact(Option<?> o) {
        Widget w = option(o);
        if (w instanceof LabelRow r) r.compact = true;
        return w;
    }

    /** A row for any option: label, description, its control, and a reset button when changed. */
    public static Widget option(Option<?> o) {
        // 1.3.4-beta.12: every setting row is the short kind; what it does shows when you point at it
        Widget w = row(o);
        if (w instanceof LabelRow r) r.compact = true;
        return w;
    }

    private static Widget row(Option<?> o) {
        // locked for everyone by the Vantage team (client.json): show what it's locked to instead of a control
        if (o.locked()) {
            InfoRow r = new InfoRow(o.label, o.description + " Locked by the Vantage team for now"
                    + (o.lockNote() != null ? ": " + o.lockNote() : "."),
                    () -> "Locked: " + shown(o), () -> Theme.DIM);
            r.editKey = "opt:" + o.id;
            return r;
        }
        if (o instanceof BoolOption b) return new BoolRow(b);
        if (o instanceof IntOption i) return new SliderRow(i);
        if (o instanceof ChoiceOption ch) return new ChoiceRow(ch);
        if (o instanceof ColorOption co) return new ColorRow(co);
        if (o instanceof TextOption t) return new InfoRow(t.label, t.description, () -> t.get().isBlank() ? "Automatic" : t.get());
        throw new IllegalArgumentException("No row for " + o.getClass());
    }

    /** An option's value as text, for locked rows and the Staff page. */
    public static String shown(Option<?> o) {
        if (o instanceof BoolOption b) return b.on() ? "On" : "Off";
        if (o instanceof IntOption i) return i.text();
        if (o instanceof ChoiceOption ch) return ch.text();
        if (o instanceof ColorOption co) return co.get() == ColorOption.ACCENT ? "Accent" : String.format("#%06X", co.get() & 0xFFFFFF);
        return String.valueOf(o.get());
    }

    /** Shared drawing for label + description rows, with room on the right for a control. */
    abstract static class LabelRow extends Widget {
        final String label, desc;
        final Option<?> option;      // for the reset button, may be null
        /** What the owner's menu edit mode offers for this row's label: "opt:id" to set it for everyone. */
        String editKey;
        int controlW;

        LabelRow(String label, String desc, Option<?> option, int h) {
            super(h);
            this.label = label;
            this.desc = desc == null ? "" : desc;
            this.option = option;
            this.editKey = option != null ? "opt:" + option.id : null;
        }

        java.util.List<String> lines = java.util.List.of();
        /** Description as a tooltip, not under the label: a shorter row (see {@link #compact}). */
        boolean compact;

        /** Width of the control on the right, known once the font is. */
        void sizeControl(Font f) {}

        int textW() { return w - PAD * 2 - controlW - 22; }

        @Override public void measure(Font f) {
            sizeControl(f);
            if (compact) {
                lines = java.util.List.of();
                h = COMPACT;
                return;
            }
            lines = Theme.wrap(f, desc, textW());
            h = Math.max(ROW, lines.isEmpty() ? ROW : 17 + lines.size() * 10 + 4);
        }

        int resetX() { return x + w - PAD - controlW - 16; }

        boolean overReset(Ctx c) {
            return option != null && !option.isDefault() && Theme.inside(c.mx, c.my, resetX(), y + (h - 12) / 2, 12, 12);
        }

        void drawFrame(Ctx c) {
            Theme.card(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER), hover > 0.5f);
            MenuEdits.key(editKey);
            Theme.text(c.g, c.font, Theme.fit(c.font, label, textW()), x + PAD, y + (lines.isEmpty() ? (h - 8) / 2 : 6), Theme.TEXT);
            MenuEdits.key(null);
            for (int i = 0; i < lines.size(); i++) Theme.text(c.g, c.font, lines.get(i), x + PAD, y + 17 + i * 10, Theme.DIM);
            if (option != null && !option.isDefault()) {
                Theme.icon(c.g, Theme.Icon.RESET, resetX() + 2, y + (h - 8) / 2, overReset(c) ? Theme.TEXT : Theme.DIM);
            }
        }

        boolean handleReset(Ctx c) {
            if (!overReset(c)) return false;
            option.reset();
            clickSound();
            return true;
        }

        @Override public String tooltip(Ctx c) {
            if (overReset(c)) return "Reset to default";
            return compact && !desc.isEmpty() ? desc : null;
        }
    }

    static final class BoolRow extends LabelRow {
        final BoolOption o;
        float anim;

        BoolRow(BoolOption o) {
            super(o.label, o.description, o, ROW);
            this.o = o;
            this.controlW = 24;
            this.anim = o.on() ? 1 : 0;
        }

        @Override public void render(Ctx c) {
            drawFrame(c);
            float target = o.on() ? 1 : 0;
            anim = Prefs.Appearance.ANIMATIONS.on() ? anim + (target - anim) * Math.min(1f, c.dt * 16f) : target;
            switchKnob(c.g, x + w - PAD - 24, y + (h - 12) / 2, anim, true);
        }

        @Override public boolean click(Ctx c, int button) {
            if (button != 0) return false;
            if (handleReset(c)) return true;
            o.toggle();
            clickSound();
            return true;
        }
    }

    static final class SliderRow extends LabelRow {
        final IntOption o;
        boolean dragging;

        SliderRow(IntOption o) {
            super(o.label, o.description, o, SLIDER);
            this.o = o;
            this.controlW = 0;
        }

        @Override public void measure(Font f) {
            lines = compact ? java.util.List.of() : Theme.wrap(f, desc, w - PAD * 2 - 60);
            h = trackY0() + (compact ? 9 : 12);
        }

        int trackY0() { return compact ? 18 : 17 + lines.size() * 10 + (lines.isEmpty() ? 5 : 6); }

        int trackX() { return x + PAD; }
        int trackW() { return w - PAD * 2; }

        @Override int resetX() { return x + w - PAD - 12 - 6 - lastValueW; }
        int lastValueW;

        @Override boolean overReset(Ctx c) {
            return !o.isDefault() && Theme.inside(c.mx, c.my, resetX(), y + 4, 12, 12);
        }

        @Override public void render(Ctx c) {
            Theme.card(c.g, x, y, w, h, hoverColor(c, Theme.ROW, Theme.ROW_HOVER), hover > 0.5f || dragging);
            String v = o.text();
            lastValueW = Theme.width(c.font, v);
            Theme.text(c.g, c.font, label, x + PAD, y + 6, Theme.TEXT);
            for (int i = 0; i < lines.size(); i++) Theme.text(c.g, c.font, lines.get(i), x + PAD, y + 17 + i * 10, Theme.DIM);
            Theme.right(c.g, c.font, v, x + w - PAD, y + 6, Theme.TEXT);
            if (!o.isDefault()) Theme.icon(c.g, Theme.Icon.RESET, resetX() + 2, y + 6, overReset(c) ? Theme.TEXT : Theme.DIM);
            int ty = y + trackY0();
            Theme.pill(c.g, trackX(), ty, trackW(), 4, Theme.OFF);
            float f = (o.i() - o.min) / (float) Math.max(1, o.max - o.min);
            int fill = Math.round(f * trackW());
            // the filled part runs from the accent into violet, ending in a white knob with an accent ring
            if (fill > 0) Theme.gradientPill(c.g, trackX(), ty, Math.max(4, fill), 4, Theme.accent(), Theme.mix(Theme.accent(), Theme.accent2(), f));
            int kx = trackX() + fill;
            boolean hot = dragging || over(c);
            if (hot) Theme.pill(c.g, kx - 6, ty - 4, 12, 12, Theme.alpha(Theme.accent(), 60));
            Theme.pill(c.g, kx - 4, ty - 2, 8, 8, Theme.mix(Theme.accent(), Theme.accent2(), f));
            Theme.pill(c.g, kx - 3, ty - 1, 6, 6, hot ? 0xFFFFFFFF : 0xFFE6ECF5);
        }

        @Override public boolean click(Ctx c, int button) {
            if (button != 0) return false;
            if (handleReset(c)) return true;
            if (c.my < y + trackY0() - 6) return true;
            dragging = true;
            drag(c);
            return true;
        }

        @Override public void drag(Ctx c) {
            if (!dragging) return;
            double f = Math.max(0, Math.min(1, (c.mx - trackX()) / (double) trackW()));
            int v = (int) Math.round((o.min + f * (o.max - o.min)) / (double) o.step) * o.step;
            o.set(v);
        }

        @Override public void release(Ctx c) { dragging = false; }

        @Override public String tooltip(Ctx c) {
            if (overReset(c)) return "Reset to default";
            return compact && !dragging && !desc.isEmpty() ? desc : null;
        }
    }

    static final class ChoiceRow extends LabelRow {
        final ChoiceOption o;

        ChoiceRow(ChoiceOption o) {
            super(o.label, o.description, o, ROW);
            this.o = o;
        }

        @Override void sizeControl(Font f) {
            int longest = 0;
            for (String n : o.names) longest = Math.max(longest, Theme.width(f, n));
            controlW = Math.min(w / 2, longest + 30);
        }

        @Override public void render(Ctx c) {
            drawFrame(c);
            int bx = x + w - PAD - controlW, by = y + (h - 16) / 2;
            boolean hot = Theme.inside(c.mx, c.my, bx, by, controlW, 16);
            Theme.card(c.g, bx, by, controlW, 16, hot ? Theme.ROW_HOVER : Theme.CONTROL, hot);
            Theme.text(c.g, c.font, "‹", bx + 5, by + 4, hot ? Theme.LABEL : Theme.DIM);
            Theme.text(c.g, c.font, "›", bx + controlW - 9, by + 4, hot ? Theme.LABEL : Theme.DIM);
            Theme.centered(c.g, c.font, Theme.fit(c.font, o.text(), controlW - 24), bx + controlW / 2, by + 4, Theme.TEXT);
        }

        @Override public boolean click(Ctx c, int button) {
            if (handleReset(c)) return true;
            int bx = x + w - PAD - controlW;
            boolean back = button == 1 || (button == 0 && c.mx < bx + controlW / 3.0 && c.mx >= bx);
            if (button != 0 && button != 1) return false;
            if (back) o.previous(); else o.next();
            clickSound();
            return true;
        }
    }

    static final class ColorRow extends LabelRow {
        final ColorOption o;

        ColorRow(ColorOption o) {
            super(o.label, o.description, o, ROW);
            this.o = o;
            this.controlW = 62;
        }

        @Override public void render(Ctx c) {
            drawFrame(c);
            int bx = x + w - PAD - controlW, by = y + (h - 16) / 2;
            boolean hot = Theme.inside(c.mx, c.my, bx, by, controlW, 16);
            Theme.card(c.g, bx, by, controlW, 16, hot ? Theme.ROW_HOVER : Theme.CONTROL, hot);
            Theme.box(c.g, bx + 3, by + 3, 10, 10, o.argb());
            String name = o.get() == ColorOption.ACCENT ? "Accent" : hex(o.argb());
            Theme.text(c.g, c.font, name, bx + 17, by + 4, Theme.LABEL);
        }

        @Override public boolean click(Ctx c, int button) {
            if (button != 0) return false;
            if (handleReset(c)) return true;
            int bx = x + w - PAD - controlW, by = y + (h - 16) / 2;
            c.screen.openPopover(new ColorPopover(o, bx + controlW, c.screen.screenY(by + 18)));
            clickSound();
            return true;
        }
    }

    /**
     * Colour picker that opens under a colour row: a grid of quick swatches, then a saturation and
     * brightness square and a hue bar for any colour. Swatches pick and close; drag in the square or the
     * bar to fine-tune, and the colour changes live.
     */
    public static final class ColorPopover extends Widget {
        final ColorOption o;
        static final int CELL = 14, COLS = 8, SV_H = 52, HUE_H = 8;
        /** The picker's own hue, saturation and brightness, so the hue survives greys. */
        float hue, sat, val;
        /** 0 nothing, 1 dragging in the square, 2 dragging the hue bar. */
        int dragging;

        public ColorPopover(ColorOption o, int rightX, int topY) {
            super(0);
            this.o = o;
            int n = Theme.PALETTE.length;
            this.w = COLS * (CELL + 3) + 9;
            this.h = ((n + COLS - 1) / COLS) * (CELL + 3) + 9 + (o.allowAccent ? 18 : 0) + SV_H + HUE_H + 22;
            this.x = rightX - w;
            this.y = topY;
            float[] hsv = toHsv(o.argb());
            hue = hsv[0];
            sat = hsv[1];
            val = hsv[2];
        }

        int gridTop() { return y + 5 + (o.allowAccent ? 18 : 0); }

        int svTop() { return gridTop() + ((Theme.PALETTE.length + COLS - 1) / COLS) * (CELL + 3) + 2; }

        int hueTop() { return svTop() + SV_H + 4; }

        int innerX() { return x + 5; }

        int innerW() { return w - 10; }

        @Override public void render(Ctx c) {
            Theme.frame(c.g, x, y, w, h, Theme.POPUP, Theme.LINE);
            int yy = y + 5;
            if (o.allowAccent) {
                boolean sel = o.get() == ColorOption.ACCENT;
                boolean hot = Theme.inside(c.mx, c.my, x + 5, yy, w - 10, 14);
                Theme.box(c.g, x + 5, yy, w - 10, 14, sel ? Theme.accent() : hot ? Theme.ROW_HOVER : Theme.ROW);
                Theme.centered(c.g, c.font, "Follow accent colour", x + w / 2, yy + 3, Theme.TEXT);
                yy += 18;
            }
            for (int i = 0; i < Theme.PALETTE.length; i++) {
                int cx = x + 5 + (i % COLS) * (CELL + 3), cy = yy + (i / COLS) * (CELL + 3);
                boolean sel = o.get() != ColorOption.ACCENT && (o.get() | 0xFF000000) == Theme.PALETTE[i];
                boolean hot = Theme.inside(c.mx, c.my, cx, cy, CELL, CELL);
                if (sel || hot) Theme.box(c.g, cx - 1, cy - 1, CELL + 2, CELL + 2, sel ? Theme.TEXT : Theme.LABEL);
                Theme.box(c.g, cx, cy, CELL, CELL, Theme.PALETTE[i]);
            }

            // saturation (left to right) and brightness (top to bottom) for the current hue
            int sx = innerX(), sy = svTop(), sw = innerW();
            for (int i = 0; i < sw; i++) {
                int top = fromHsv(hue, i / (float) (sw - 1), 1f);
                c.g.fillGradient(sx + i, sy, sx + i + 1, sy + SV_H, top, 0xFF000000);
            }
            int px = sx + Math.round(sat * (sw - 1)), py = sy + Math.round((1f - val) * (SV_H - 1));
            c.g.outline(px - 2, py - 2, 5, 5, val > 0.5f ? 0xFF000000 : 0xFFFFFFFF);

            // hue bar
            int hy = hueTop();
            for (int i = 0; i < sw; i++) c.g.fill(sx + i, hy, sx + i + 1, hy + HUE_H, fromHsv(i / (float) sw, 1f, 1f));
            int hx = sx + Math.round(hue * (sw - 1));
            c.g.fill(hx - 1, hy - 1, hx + 2, hy + HUE_H + 1, 0xFFFFFFFF);
            c.g.fill(hx, hy, hx + 1, hy + HUE_H, 0xFF000000);

            // the picked colour and its hex code
            int by = hy + HUE_H + 4;
            Theme.box(c.g, sx, by, 12, 12, o.argb());
            Theme.text(c.g, c.font, hex(o.argb()), sx + 16, by + 2, Theme.LABEL);
        }

        @Override public boolean click(Ctx c, int button) {
            int yy = y + 5;
            if (o.allowAccent) {
                if (Theme.inside(c.mx, c.my, x + 5, yy, w - 10, 14)) { o.set(ColorOption.ACCENT); c.screen.closePopover(); clickSound(); return true; }
                yy += 18;
            }
            for (int i = 0; i < Theme.PALETTE.length; i++) {
                int cx = x + 5 + (i % COLS) * (CELL + 3), cy = yy + (i / COLS) * (CELL + 3);
                if (Theme.inside(c.mx, c.my, cx, cy, CELL, CELL)) {
                    o.set(Theme.PALETTE[i]);
                    c.screen.closePopover();
                    clickSound();
                    return true;
                }
            }
            if (Theme.inside(c.mx, c.my, innerX(), svTop(), innerW(), SV_H)) dragging = 1;
            else if (Theme.inside(c.mx, c.my, innerX(), hueTop() - 2, innerW(), HUE_H + 4)) dragging = 2;
            drag(c);
            return true;
        }

        @Override public void drag(Ctx c) {
            if (dragging == 0) return;
            float fx = Math.max(0f, Math.min(1f, (c.mx - innerX()) / (float) (innerW() - 1)));
            if (dragging == 1) {
                sat = fx;
                val = 1f - Math.max(0f, Math.min(1f, (c.my - svTop()) / (float) (SV_H - 1)));
            } else {
                hue = Math.min(fx, 0.999f);
            }
            o.set(fromHsv(hue, sat, val));
        }

        @Override public void release(Ctx c) { dragging = 0; }

        /** ARGB (opaque) from hue, saturation and brightness, each 0..1. */
        static int fromHsv(float h, float s, float v) {
            float hh = (h - (float) Math.floor(h)) * 6f;
            int i = (int) hh;
            float f = hh - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
            float r, g, b;
            switch (i) {
                case 0 -> { r = v; g = t; b = p; }
                case 1 -> { r = q; g = v; b = p; }
                case 2 -> { r = p; g = v; b = t; }
                case 3 -> { r = p; g = q; b = v; }
                case 4 -> { r = t; g = p; b = v; }
                default -> { r = v; g = p; b = q; }
            }
            return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
        }

        /** Hue, saturation and brightness (0..1) of an ARGB colour. */
        static float[] toHsv(int argb) {
            float r = ((argb >> 16) & 255) / 255f, g = ((argb >> 8) & 255) / 255f, b = (argb & 255) / 255f;
            float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
            float h = 0f;
            if (d > 0) {
                if (max == r) h = ((g - b) / d) % 6f;
                else if (max == g) h = (b - r) / d + 2f;
                else h = (r - g) / d + 4f;
                h /= 6f;
                if (h < 0) h += 1f;
            }
            return new float[]{h, max == 0 ? 0f : d / max, max};
        }
    }

    // ------------------------------------------------------------------ other rows

    /** Label, description, and a value on the right. */
    public static final class InfoRow extends LabelRow {
        final Supplier<String> value;
        final Supplier<Integer> color;

        public InfoRow(String label, String desc, Supplier<String> value) { this(label, desc, value, () -> Theme.LABEL); }

        public InfoRow(String label, String desc, Supplier<String> value, Supplier<Integer> color) {
            super(label, desc, null, ROW);
            this.value = value;
            this.color = color;
        }

        @Override void sizeControl(Font f) {
            controlW = Math.min(w / 2, Math.max(60, Theme.width(f, value.get()) + 4));
        }

        @Override public void render(Ctx c) {
            drawFrame(c);
            Theme.right(c.g, c.font, Theme.fit(c.font, value.get(), controlW + 16), x + w - PAD, y + (h - 8) / 2, color.get());
        }
    }

    /** Label, description and a button. */
    public static final class ActionRow extends LabelRow {
        final String button;
        final Runnable action;
        final boolean primary;

        public ActionRow(String label, String desc, String button, boolean primary, Runnable action) {
            super(label, desc, null, ROW);
            this.button = button;
            this.action = action;
            this.primary = primary;
        }

        int bw(Font f) { return Math.max(56, Theme.width(f, button) + 16); }

        @Override void sizeControl(Font f) { controlW = bw(f); }

        @Override public void render(Ctx c) {
            drawFrame(c);
            int bx = x + w - PAD - controlW, by = y + (h - 16) / 2;
            button(c.g, c.font, bx, by, controlW, 16, button, null, primary, Theme.inside(c.mx, c.my, bx, by, controlW, 16), true);
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0) return false;
            int bx = x + w - PAD - bw(c.font), by = y + (h - 16) / 2;
            if (!Theme.inside(c.mx, c.my, bx, by, bw(c.font), 16)) return false;
            clickSound();
            action.run();
            return true;
        }
    }

    /** A plain button. */
    public static final class Button extends Widget {
        final Supplier<String> text;
        final Theme.Icon icon;
        final boolean primary;
        final BooleanSupplier enabled;
        final Runnable action;

        public Button(String text, Theme.Icon icon, boolean primary, Runnable action) {
            this(() -> text, icon, primary, () -> true, action);
        }

        public Button(Supplier<String> text, Theme.Icon icon, boolean primary, BooleanSupplier enabled, Runnable action) {
            super(18);
            this.text = text;
            this.icon = icon;
            this.primary = primary;
            this.enabled = enabled;
            this.action = action;
        }

        @Override public void render(Ctx c) {
            button(c.g, c.font, x, y, w, h, text.get(), icon, primary, over(c), enabled.getAsBoolean());
        }

        @Override public boolean click(Ctx c, int b) {
            if (b != 0 || !enabled.getAsBoolean()) return false;
            clickSound();
            action.run();
            return true;
        }
    }

    /** Small heading text inside a card. */
    public static final class Heading extends Widget {
        final String text;
        final String right;

        public Heading(String text, String right) {
            super(18);
            this.text = text;
            this.right = right;
        }

        @Override public void render(Ctx c) {
            // the title in capitals, like the replay viewer's panels, with a short accent underline
            String t = MenuEdits.upper(text);
            int tw = Theme.width(c.font, t);
            if (right != null) {
                String r = Theme.fit(c.font, right, Math.max(0, w - tw - 16));
                if (!r.isEmpty()) Theme.small(c.g, c.font, r, x + w - 2 - Math.round(Theme.width(c.font, r) * Theme.smallScale(c.g)), y + 5, Theme.DIM);
            }
            MenuEdits.key(MenuEdits.page == null ? null : "card:" + MenuEdits.page + "/" + text);
            Theme.text(c.g, c.font, t, x + 1, y + 4, Theme.TEXT);
            MenuEdits.key(null);
            Theme.gradientBox(c.g, x + 1, y + 14, Math.min(tw, 24), 1, Theme.accent(), Theme.alpha(Theme.accent2(), 0));
        }
    }

    /** A line of dim text. */
    public static final class Note extends Widget {
        final Supplier<String> text;

        public Note(Supplier<String> text) {
            super(12);
            this.text = text;
        }

        @Override public void measure(Font f) {
            h = Math.max(1, Theme.wrap(f, text.get(), w - 4).size()) * 10 + 4;
        }

        /** The text, asked for again at most every REFRESH_MS: some notes are worked out from every saved fight. */
        private String shown;
        private long shownAt;

        @Override public void render(Ctx c) {
            long now = System.currentTimeMillis();
            if (shown == null || now - shownAt >= REFRESH_MS || now < shownAt) {
                shown = text.get();
                shownAt = now;
            }
            java.util.List<String> lines = Theme.wrap(c.font, shown, w - 4);
            for (int i = 0; i < lines.size() && i * 10 < h; i++) Theme.text(c.g, c.font, lines.get(i), x + 2, y + 2 + i * 10, Theme.DIM);
        }
    }

    /** The background of a card; drawn behind the widgets that follow it. */
    public static final class CardBg extends Widget {
        public CardBg() { super(0); }

        @Override public void render(Ctx c) {
            // each section is a card on the page, like the cards in the replay viewer's panels
            Theme.frame(c.g, x, y, w, h, CARD_FILL, CARD_BORDER);
        }

        static final int CARD_FILL = 0x5A141C28, CARD_BORDER = 0x229FB8D0;
    }

    /** A 3 x 2 grid of label / value cells with a title, like the fight summary. */
    public static final class StatGrid extends Widget {
        final String title;
        final Supplier<String[]> cells;   // label, value, label, value, ...
        final int[] colors;
        private int cols = 3;
        /** The cells, asked for again at most every REFRESH_MS: some grids add up every saved fight. */
        private String[] shown;
        private long shownAt;

        /** Cells per row (3 unless set): wide pages use more so long grids take fewer rows. */
        public StatGrid cols(int n) { cols = Math.max(1, n); return this; }

        public StatGrid(String title, Supplier<String[]> cells, int... colors) {
            super(70);
            this.title = title;
            this.cells = cells;
            this.colors = colors;
        }

        /** Tall enough for every row of cells: 3 per row, 22 high, under the title. */
        @Override public void measure(Font f) {
            String[] cl = cells.get();
            int rows = Math.max(1, (cl.length / 2 + cols - 1) / cols);
            h = 25 + rows * 22 + 2;
        }

        @Override public void render(Ctx c) {
            Theme.card(c.g, x, y, w, h, Theme.ROW, false);
            Theme.text(c.g, c.font, MenuEdits.upper(title), x + PAD, y + 7, Theme.TEXT);
            Theme.hline(c.g, x + 1, x + w - 1, y + 19, Theme.LINE);
            long now = System.currentTimeMillis();
            if (shown == null || now - shownAt >= REFRESH_MS || now < shownAt) {
                shown = cells.get();
                shownAt = now;
            }
            String[] cl = shown;
            int colW = (w - 8) / cols;
            for (int i = 0; i * 2 + 1 < cl.length; i++) {
                int col = i % cols, row = i / cols;
                int cx0 = x + 4 + col * colW, yy = y + 25 + row * 22;
                Theme.text(c.g, c.font, Theme.fit(c.font, cl[i * 2], colW - 8), cx0 + 4, yy, Theme.DIM);
                int color = i < colors.length && colors[i] != 0 ? colors[i] : Theme.TEXT;
                Theme.text(c.g, c.font, Theme.fit(c.font, cl[i * 2 + 1], colW - 8), cx0 + 4, yy + 10, color);
            }
        }
    }

    /** Selectable chips (filters, segments). */
    public static final class Chips extends Widget {
        final String[] names;
        final java.util.function.IntSupplier selected;
        final java.util.function.IntConsumer choose;

        public Chips(String[] names, java.util.function.IntSupplier selected, java.util.function.IntConsumer choose) {
            super(16);
            this.names = names;
            this.selected = selected;
            this.choose = choose;
        }

        int chipX(Font f, int i) {
            int xx = x + 2;
            for (int k = 0; k < i; k++) xx += Theme.width(f, names[k]) + 14;
            return xx;
        }

        @Override public void render(Ctx c) {
            // a tab group like the replay viewer's: one dark pill holding every tab, the open one accent-edged
            int all = chipX(c.font, names.length) - x;
            Theme.frame(c.g, x, y, all, h, 0xC0101722, 0x2E9FB8D0);
            for (int i = 0; i < names.length; i++) {
                int cx = chipX(c.font, i), cw = Theme.width(c.font, names[i]) + 12;
                boolean sel = selected.getAsInt() == i, hot = Theme.inside(c.mx, c.my, cx, y + 2, cw, h - 4);
                if (sel) Theme.frame(c.g, cx, y + 2, cw, h - 4, Theme.mix(0xFF101722, Theme.accent(), 0.35f), Theme.alpha(Theme.accent(), 0x90));
                else if (hot) Theme.box(c.g, cx, y + 2, cw, h - 4, 0x18FFFFFF);
                Theme.text(c.g, c.font, names[i], cx + 6, y + 5, sel ? 0xFFFFFFFF : hot ? Theme.TEXT : Theme.LABEL);
            }
        }

        @Override public boolean click(Ctx c, int b) {
            for (int i = 0; i < names.length; i++) {
                int cx = chipX(c.font, i), cw = Theme.width(c.font, names[i]) + 12;
                if (Theme.inside(c.mx, c.my, cx, y, cw, h)) {
                    choose.accept(i);
                    clickSound();
                    return true;
                }
            }
            return false;
        }
    }

    /** A one-line text box (a search field). Click to type; Esc or a click elsewhere stops typing. */
    public static final class TextBox extends Widget {
        /** The id of the text box being typed in, or null. Kept across rebuilds. */
        public static String focused;
        final String id, placeholder;
        final java.util.function.Supplier<String> get;
        final java.util.function.Consumer<String> set;
        final int max;
        final Theme.Icon icon;

        public TextBox(String id, String placeholder, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
            this(id, placeholder, get, set, 24, Theme.Icon.SEARCH);
        }

        /** A text box for up to max characters, with an icon in front (null for none). */
        public TextBox(String id, String placeholder, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set,
                       int max, Theme.Icon icon) {
            super(18);
            this.id = id;
            this.placeholder = placeholder;
            this.get = get;
            this.set = set;
            this.max = max;
            this.icon = icon;
        }

        boolean on() { return id.equals(focused); }

        @Override public void render(Ctx c) {
            boolean on = on();
            int fill = on ? Theme.ROW_HOVER : hoverColor(c, Theme.ROW, Theme.ROW_HOVER);
            Theme.frame(c.g, x, y, w, h, fill, on ? Theme.alpha(Theme.accent(), 0xB0) : hover > 0.5f ? Theme.BORDER_HOT : Theme.BORDER);
            String t = get.get();
            if (icon != null) Theme.icon(c.g, icon, x + 6, y + (h - 8) / 2, on ? Theme.accentSoft() : Theme.LABEL);
            int ty = y + (h - 8) / 2, tx = icon != null ? x + 18 : x + 6;
            if (t.isEmpty() && !on) {
                Theme.text(c.g, c.font, Theme.fit(c.font, placeholder, w - 24), tx, ty, Theme.DIM);
            } else {
                String shown = Theme.fitLeft(c.font, t, w - 28);
                Theme.text(c.g, c.font, shown, tx, ty, Theme.TEXT);
                if (on && (System.currentTimeMillis() / 500) % 2 == 0)
                    c.g.fill(tx + Theme.width(c.font, shown) + 1, ty - 1, tx + Theme.width(c.font, shown) + 2, ty + 9, Theme.TEXT);
            }
            if (!t.isEmpty()) Theme.text(c.g, c.font, "\u00d7", x + w - 10, ty, Theme.LABEL);
        }

        @Override public boolean click(Ctx c, int b) {
            if (b == 0 && !get.get().isEmpty() && c.mx >= x + w - 14) { set.accept(""); clickSound(); return true; }
            focused = id;
            return true;
        }

        @Override public boolean typed(Ctx c, int cp) {
            if (!on() || cp < 32 || cp == 127) return false;
            String t = get.get();
            if (t.length() < max) set.accept(t + new String(Character.toChars(cp)));
            return true;
        }

        @Override public boolean key(Ctx c, int key) {
            if (!on()) return false;
            if (key == 259) { String t = get.get(); if (!t.isEmpty()) set.accept(t.substring(0, t.length() - 1)); return true; }  // Backspace
            if (key == 256 || key == 257 || key == 335) { focused = null; return true; }  // Esc, Enter
            return key >= 32 && key <= 96;   // letters and numbers type here, not as keybinds
        }

        @Override public String tooltip(Ctx c) { return on() ? null : icon == Theme.Icon.SEARCH ? "Click to search" : "Click to type"; }
    }
}
