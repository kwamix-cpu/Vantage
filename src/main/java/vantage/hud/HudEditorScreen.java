package vantage.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import vantage.config.Settings;
import vantage.ui.MenuScreen;
import vantage.ui.Theme;
import vantage.ui.Widget;
import vantage.ui.Widgets;
import vantage.ui.pages.ModulePage;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;

/**
 * Drag-and-drop HUD layout over the live game, every module showing sample data.
 * Drag to move (snaps to the centre lines and to other modules), drag the corner or scroll to resize,
 * double-click for a module's settings, right-click to hide, arrows nudge, Shift+R resets.
 */
public class HudEditorScreen extends VScreen {
    private static final int SNAP = 4, HANDLE = 6;

    private final Screen parent;
    private HudModule selected, dragging;
    private boolean resizing;
    private int offX, offY, resizeX0, resizeY0;
    private long lastClickAt;
    private HudModule lastClicked;
    private int guideX = -1, guideY = -1;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("Edit HUD"));
        this.parent = parent;
    }

    @Override
    public void onClose() {
        Settings.save();
        Mc.setScreen(parent);
    }

    // Keep the world visible; from the title screen there is no world, so draw the normal backdrop
    @Override
    protected void drawBackground(Gfx g, int mx, int my, float delta) {
        if (Minecraft.getInstance().level == null) drawVanillaBackground(g, mx, my, delta);
    }

    private HudModule.Box box(HudModule m) { return m.bounds(font, width, height); }

    private boolean onHandle(HudModule m, double mx, double my) {
        HudModule.Box b = box(m);
        return mx >= b.x() + b.w() - HANDLE && mx < b.x() + b.w() + 3 && my >= b.y() + b.h() - HANDLE && my < b.y() + b.h() + 3;
    }

    /** The owner's buttons (Edit text, then Save and Stop while editing) push the row left. */
    private int shift() { return !vantage.ui.MenuEdits.allowed() ? 0 : vantage.ui.MenuEdits.editing() ? 64 : 32; }
    private int doneX() { return width / 2 - 92 - shift(); }
    private int resetX() { return width / 2 - 28 - shift(); }
    private int menuX() { return width / 2 + 36 - shift(); }
    private int editX() { return width / 2 + 100 - shift(); }
    private int stopX() { return width / 2 + 164 - shift(); }

    // ------------------------------------------------------------------ owner: HUD text for everyone (1.3.7-beta.4)

    private vantage.ui.RenamePopover pop;
    private final Widget.Ctx ctx = new Widget.Ctx();

    private Widget.Ctx ctx(Gfx g, double mx, double my) {
        ctx.g = g;
        ctx.font = font;
        ctx.mx = (int) mx;
        ctx.my = (int) my;
        ctx.dt = 0.016f;
        return ctx;
    }
    private int btnY() { return height - 26; }

    @Override
    protected void draw(Gfx g, int mx, int my, float delta) {
        drawVanilla(g, mx, my, delta);
        boolean texts = vantage.ui.MenuEdits.editing();
        vantage.ui.MenuEdits.frame(mx, my);
        // faint thirds grid: modules snap to the nearest screen point when dropped
        for (int i = 1; i < 3; i++) {
            g.fill(width * i / 3, 0, width * i / 3 + 1, height, 0x10FFFFFF);
            g.fill(0, height * i / 3, width, height * i / 3 + 1, 0x10FFFFFF);
        }
        if (dragging != null && !resizing) {
            if (guideX >= 0) g.fill(guideX, 0, guideX + 1, height, Theme.fade(Theme.accent(), 0.7f));
            if (guideY >= 0) g.fill(0, guideY, width, guideY + 1, Theme.fade(Theme.accent(), 0.7f));
        }

        Hud.stack(font, width, height, true);
        HudModule hover = moduleAt(mx, my);
        for (HudModule m : Hud.MODULES) {
            if (!m.listed()) continue;
            HudModule.Box b = box(m);
            boolean on = m.enabled.on();
            vantage.ui.MenuEdits.probing(texts && pop == null);
            if (on) m.render(g, font, width, height, true);
            else Theme.box(g, b.x(), b.y(), b.w(), b.h(), 0x22FFFFFF);
            vantage.ui.MenuEdits.probing(false);
            boolean active = m == selected || m == dragging || m == hover;
            g.outline(b.x() - 2, b.y() - 2, b.w() + 4, b.h() + 4, active ? Theme.accent() : on ? 0x66FFFFFF : 0x33FFFFFF);
            if (active) {
                int hx = b.x() + b.w() - HANDLE + 1, hy = b.y() + b.h() - HANDLE + 1;
                g.fill(hx, hy, hx + HANDLE, hy + HANDLE, Theme.accent());
                g.fill(hx + 2, hy + 2, hx + HANDLE - 1, hy + HANDLE - 1, Theme.TEXT);
            }
            String tag = m.displayName() + "  " + m.scale.i() + "%" + (on ? "" : "  (hidden)");
            int ty = b.y() - 12 < 26 ? b.y() + b.h() + 4 : b.y() - 12;
            Theme.text(g, font, tag, b.x(), ty, on ? (active ? Theme.TEXT : Theme.LABEL) : Theme.DIM);
        }

        String hov = texts && pop == null ? vantage.ui.MenuEdits.hovered() : null;
        if (hov != null) {
            float[] hb = vantage.ui.MenuEdits.hoveredBox();
            int x1 = (int) Math.floor(hb[0]) - 2, y1 = (int) Math.floor(hb[1]) - 2, x2 = (int) Math.ceil(hb[2]) + 2, y2 = (int) Math.ceil(hb[3]) + 2;
            g.outline(x1, y1, x2 - x1, y2 - y1, Theme.WARN);
        }
        String help = texts ? "Editing HUD text for everyone: click any word on an element to rename it, then Save"
                : "Drag to move · corner or scroll: size · double-click: settings · right-click: hide · Shift+R: reset";
        int hw = Theme.width(font, help) + 16;
        Theme.frame(g, width / 2 - hw / 2, 6, hw, 16, Theme.overlayFill(), Theme.BORDER);
        Theme.centered(g, font, help, width / 2, 10, Theme.TEXT);
        if (selected != null) {
            String sel = selected.displayName() + " · " + selected.scale.i() + "% · " + HudModule.ANCHORS[selected.anchor.i()]
                    + " · arrows nudge, + / - size, 0 = 100%";
            int sw = Theme.width(font, sel) + 16;
            Theme.frame(g, width / 2 - sw / 2, btnY() - 22, sw, 16, Theme.overlayFill(), Theme.BORDER);
            Theme.centered(g, font, sel, width / 2, btnY() - 18, Theme.accentSoft());
        }
        button(g, doneX(), "Done", true, mx, my);
        button(g, resetX(), "Reset all", false, mx, my);
        button(g, menuX(), "Settings", false, mx, my);
        if (vantage.ui.MenuEdits.allowed()) {
            if (!texts) button(g, editX(), "Edit text", false, mx, my);
            else {
                button(g, editX(), vantage.ui.MenuEdits.saving() ? "Saving" : "Save", vantage.ui.MenuEdits.dirty(), mx, my);
                button(g, stopX(), "Stop", false, mx, my);
            }
        }
        String msg = vantage.ui.MenuEdits.message;
        if (msg != null && System.currentTimeMillis() - vantage.ui.MenuEdits.messageAt < 6000) {
            int mw = Theme.width(font, msg) + 16;
            Theme.frame(g, width / 2 - mw / 2, btnY() - 44, mw, 16, Theme.overlayFill(), Theme.alpha(Theme.WARN, 0x80));
            Theme.centered(g, font, msg, width / 2, btnY() - 40, Theme.WARN);
        }
        if (pop != null) pop.render(ctx(g, mx, my));
    }

    private void button(Gfx g, int x, String text, boolean primary, int mx, int my) {
        boolean hot = Theme.inside(mx, my, x, btnY(), 60, 18);
        if (primary) {
            int a = hot ? Theme.lighten(Theme.accent()) : Theme.accent();
            Theme.gradientBox(g, x, btnY(), 60, 18, a, Theme.mix(a, Theme.accent2(), 0.55f));
        } else {
            Theme.card(g, x, btnY(), 60, 18, hot ? Theme.BUTTON_HOVER : Theme.overlayFill(), hot);
        }
        Theme.centered(g, font, text, x + 30, btnY() + 5, Theme.TEXT);
    }

    private HudModule moduleAt(double mx, double my) {
        for (int i = Hud.MODULES.size() - 1; i >= 0; i--) {
            HudModule m = Hud.MODULES.get(i);
            if (!m.listed()) continue;
            if (box(m).contains(mx, my) || (m == selected && onHandle(m, mx, my))) return m;
        }
        return null;
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean onClick(double evX, double evY, int evB, boolean doubled) {
        double mx = evX, my = evY;
        if (pop != null) {
            if (pop.over(ctx(null, mx, my))) pop.click(ctx, evB);
            else { pop = null; Widgets.TextBox.focused = null; }
            return true;
        }
        if (evB == 0 && vantage.ui.MenuEdits.allowed()) {
            if (Theme.inside(mx, my, editX(), btnY(), 60, 18)) {
                Widget.clickSound();
                if (!vantage.ui.MenuEdits.editing()) vantage.ui.MenuEdits.start();
                else if (vantage.ui.MenuEdits.dirty()) vantage.ui.MenuEdits.save();
                return true;
            }
            if (vantage.ui.MenuEdits.editing() && Theme.inside(mx, my, stopX(), btnY(), 60, 18)) {
                Widget.clickSound();
                vantage.ui.MenuEdits.stop();
                return true;
            }
        }
        if (vantage.ui.MenuEdits.editing() && (evB == 0 || evB == 1) && vantage.ui.MenuEdits.hovered() != null
                && !Theme.inside(mx, my, doneX(), btnY(), stopX() + 60 - doneX(), 18)) {
            pop = new vantage.ui.RenamePopover(vantage.ui.MenuEdits.hovered(), null, (int) mx + 4, (int) my + 4, true,
                    () -> pop = null);
            pop.x = Math.max(4, Math.min(width - pop.w - 4, pop.x));
            pop.y = Math.max(4, Math.min(height - pop.h - 4, pop.y));
            return true;
        }
        if (evB == 0) {
            if (Theme.inside(mx, my, doneX(), btnY(), 60, 18)) { Widget.clickSound(); onClose(); return true; }
            if (Theme.inside(mx, my, resetX(), btnY(), 60, 18)) { Widget.clickSound(); Hud.resetAllLayouts(); return true; }
            if (Theme.inside(mx, my, menuX(), btnY(), 60, 18)) {
                Widget.clickSound();
                Settings.save();
                Mc.setScreen(new MenuScreen(vantage.ui.pages.Pages.HUD));
                return true;
            }
            if (selected != null && onHandle(selected, mx, my)) { startResize(selected); return true; }
        }
        HudModule m = moduleAt(mx, my);
        if (m == null) {
            selected = null;
            return false;
        }
        if (evB == 1) { m.enabled.toggle(); Settings.save(); return true; }
        if (evB == 0) {
            long now = System.currentTimeMillis();
            if (m == lastClicked && now - lastClickAt < 350) {
                Settings.save();
                Mc.setScreen(new MenuScreen(new ModulePage(m)));
                return true;
            }
            lastClicked = m;
            lastClickAt = now;
            selected = m;
            if (onHandle(m, mx, my)) {
                startResize(m);
            } else {
                HudModule.Box b = box(m);
                dragging = m;
                resizing = false;
                offX = (int) mx - b.x();
                offY = (int) my - b.y();
            }
            return true;
        }
        return false;
    }

    private void startResize(HudModule m) {
        HudModule.Box b = box(m);
        dragging = m;
        resizing = true;
        resizeX0 = b.x();
        resizeY0 = b.y();
    }

    @Override
    protected boolean onDrag(double evX, double evY, int evB, double dx, double dy) {
        if (dragging == null) return false;
        if (resizing) {
            int bw = dragging.width(font), bh = dragging.height(font);
            double s = Math.max((evX - resizeX0) / Math.max(1, bw), (evY - resizeY0) / Math.max(1, bh));
            dragging.scale.set((int) Math.round(s * 20) * 5);
            HudModule.Box now = box(dragging);
            dragging.moveTo(Math.min(resizeX0, width - now.w()), Math.min(resizeY0, height - now.h()), font, width, height);
            return true;
        }
        HudModule.Box b = box(dragging);
        int x = (int) evX - offX, y = (int) evY - offY;
        x = Math.max(0, Math.min(width - b.w(), x));
        y = Math.max(0, Math.min(height - b.h(), y));
        guideX = guideY = -1;
        // snap: screen centre lines, then the edges of other modules
        if (Math.abs(x + b.w() / 2 - width / 2) < SNAP) { x = width / 2 - b.w() / 2; guideX = width / 2; }
        if (Math.abs(y + b.h() / 2 - height / 2) < SNAP) { y = height / 2 - b.h() / 2; guideY = height / 2; }
        for (HudModule o : Hud.MODULES) {
            if (o == dragging || !o.enabled.on()) continue;
            HudModule.Box ob = box(o);
            if (guideX < 0) {
                if (Math.abs(x - ob.x()) < SNAP) { x = ob.x(); guideX = x; }
                else if (Math.abs(x + b.w() - (ob.x() + ob.w())) < SNAP) { x = ob.x() + ob.w() - b.w(); guideX = ob.x() + ob.w(); }
            }
            if (guideY < 0) {
                if (Math.abs(y - (ob.y() + ob.h() + 2)) < SNAP) { y = ob.y() + ob.h() + 2; guideY = y; }
                else if (Math.abs(y + b.h() + 2 - ob.y()) < SNAP) { y = ob.y() - b.h() - 2; guideY = ob.y(); }
            }
        }
        dragging.moveTo(x, y, font, width, height);
        return true;
    }

    @Override
    protected boolean onRelease(double evX, double evY, int evB) {
        if (dragging != null) {
            dragging = null;
            resizing = false;
            guideX = guideY = -1;
            Settings.save();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        HudModule m = moduleAt(mx, my);
        if (m == null) m = selected;
        if (m == null || scrollY == 0) return super.mouseScrolled(mx, my, scrollX, scrollY);
        selected = m;
        m.resize(m.scale.i() + (scrollY > 0 ? 5 : -5), font, width, height);
        Settings.save();
        return true;
    }

    @Override
    protected boolean onKey(int key) {
        if (pop != null) { if (key == 256) { pop = null; Widgets.TextBox.focused = null; return true; } return pop.key(ctx, key); }
        // Shift+R resets every layout (1.3.6-beta.16: R alone did, so one stray key press lost your whole layout)
        if (key == 82 && (vantage.replay.Replay3DScreen.phys(340) || vantage.replay.Replay3DScreen.phys(344))) { Hud.resetAllLayouts(); return true; }
        if (selected != null) {
            HudModule.Box b = box(selected);
            int nx = b.x(), ny = b.y();
            switch (key) {
                case 262 -> nx++;
                case 263 -> nx--;
                case 264 -> ny++;
                case 265 -> ny--;
                case 61, 334 -> { selected.resize(selected.scale.i() + 5, font, width, height); Settings.save(); return true; }
                case 45, 333 -> { selected.resize(selected.scale.i() - 5, font, width, height); Settings.save(); return true; }
                case 48, 320 -> { selected.resize(100, font, width, height); Settings.save(); return true; }
                case 259, 261 -> { selected.enabled.toggle(); Settings.save(); return true; }
                default -> { return false; }
            }
            selected.moveTo(Math.max(0, Math.min(width - b.w(), nx)), Math.max(0, Math.min(height - b.h(), ny)), font, width, height);
            Settings.save();
            return true;
        }
        return false;
    }

    @Override
    protected boolean onChar(int codepoint) { return pop != null && pop.typed(ctx, codepoint); }
}
