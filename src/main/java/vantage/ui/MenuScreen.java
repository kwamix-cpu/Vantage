package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.Store;
import vantage.ui.pages.Pages;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;

/**
 * Vantage's menu: a sidebar of pages on the left, the open page on the right. Pages scroll and are
 * clipped to their area; sub-pages (a module's settings) open with a back button.
 */
public class MenuScreen extends VScreen {
    private static final int SIDE_W = 140, HEAD_H = 40, FOOT_H = 18;
    /** Sidebar layout: where the first entry starts, a section label's height, and an entry's height and step. */
    private static final int NAV_TOP = 40, LABEL_H = 14, ITEM_H = 18, ITEM_STEP = 20;

    private final List<Page> pages = Pages.main();
    private Page root;                          // the sidebar page that's open
    private final Deque<Page> stack = new ArrayDeque<>(); // sub-pages on top of it
    private final List<Widget> widgets = new ArrayList<>();
    private final Widget.Ctx ctx = new Widget.Ctx();
    private Widget pressed;
    private Widget popover;
    /** The mouse went down inside the popover, so drags and the release go to it. */
    private boolean popoverPressed;
    private int wx, wy, ww, wh, cx, cy, cw, ch;  // window and content area
    /** Menu scale: everything is drawn k times the game's GUI size, in a vw x vh space. */
    private float k = 1;
    private int vw, vh;
    /** The smallest space the menu is laid out in; a scale that would leave less is lowered. */
    private static final int MIN_W = 440, MIN_H = 280;
    private double scroll, scrollTarget;
    private int contentH;
    private long lastNanos = System.nanoTime();
    private boolean rebuildRequested;
    private int builtFightsRev = Integer.MIN_VALUE;
    private String toast;
    private long toastAt;

    /** The screen to go back to when the menu closes (Mod Menu's list), or null to close to the game. */
    private Screen parent;

    public MenuScreen() { this((Page) null); }

    /** Opens the menu from another screen, such as Mod Menu; closing it goes back there. */
    public MenuScreen(Screen parent) {
        this((Page) null);
        this.parent = parent;
    }

    /** Bumps each time the menu opens, so pages can reset what they're viewing (the kit tabs) to what you play. */
    public static int opens;

    public MenuScreen(Page open) {
        super(Component.literal("Vantage"));
        opens++;
        // opening the menu always starts on Overview, with the sidebar at the top; only a page asked for opens elsewhere
        root = open != null ? open : pages.get(0);
        if (!pages.contains(root)) {
            stack.push(root);
            root = pages.get(0);
        }
    }

    public Page current() { return stack.isEmpty() ? root : stack.peek(); }

    // ------------------------------------------------------------------ navigation

    public void open(Page p) {
        if (pages.contains(p)) {
            root = p;
            stack.clear();
        } else {
            stack.push(p);
        }
        scroll = scrollTarget = 0;
        popover = null;
        rebuild();
    }

    public void back() {
        if (!stack.isEmpty()) stack.pop();
        scroll = scrollTarget = 0;
        rebuild();
    }

    /** Rebuild the page after the current event (lists that changed, etc.). */
    public void requestRebuild() { rebuildRequested = true; }

    /** Opens a popover (given in screen coordinates), kept inside the screen. */
    public void openPopover(Widget w) {
        if (w.y + w.h > vh - 4) w.y = Math.max(4, w.y - w.h - 22);
        w.x = Math.max(4, Math.min(vw - w.w - 4, w.x));
        popover = w;
    }

    /** Converts a y position on the page to the screen (pages scroll). */
    public int screenY(int pageY) { return pageY - (int) Math.round(scroll); }

    public void closePopover() { popover = null; }

    /** A short message at the bottom of the window. */
    public void toast(String text) {
        toast = text;
        toastAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ layout

    /**
     * How much bigger than the game's GUI the menu draws: 1 for Auto, else the chosen scale over the game's.
     * A chosen scale that would leave less than MIN_W x MIN_H is lowered, like Minecraft's own GUI scale.
     */
    private float menuScale() {
        int choice = Prefs.Appearance.MENU_SCALE.i();
        if (choice <= 0) return 1;
        Minecraft mc = Minecraft.getInstance();
        double game = mc.getWindow().getGuiScale();
        int fbW = mc.getWindow().getWidth(), fbH = mc.getWindow().getHeight();
        int scale = choice;
        while (scale > 1 && (fbW / scale < MIN_W || fbH / scale < MIN_H)) scale--;
        return game <= 0 ? 1 : (float) (scale / game);
    }

    @Override
    protected void init() {
        super.init();
        layout();
        ctx.screen = this;
    }

    private void layout() {
        k = menuScale();
        vw = Math.round(width / k);
        vh = Math.round(height / k);
        rebuild();
    }

    /** Sizes the window (the same for every page), fitted to the screen. */
    private void fitWindow() {
        Page p = current();
        ww = Math.min(p.preferredWidth(), vw - 12);
        // tall enough for every sidebar entry above the layout buttons, when the screen has the room
        wh = Math.min(Math.max(p.preferredHeight(), NAV_TOP + navNeed(ITEM_STEP, LABEL_H) + NAV_FOOT), vh - 12);
        wx = (vw - ww) / 2;
        wy = (vh - wh) / 2;
        cx = wx + SIDE_W + 12;
        cw = ww - SIDE_W - 24;
        cy = wy + HEAD_H;
        ch = wh - HEAD_H - FOOT_H;
    }

    private void rebuild() {
        rebuildRequested = false;
        builtFightsRev = vantage.data.Store.fightsRevision();
        fitWindow();
        widgets.clear();
        pressed = null;
        Layout l = new Layout(widgets, font, cx, cy + 2, cw - 6);
        current().build(this, l);
        l.end();
        contentH = l.y() - cy;
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
    }

    private double maxScroll() { return Math.max(0, contentH - ch); }

    @Override
    public void onClose() {
        Settings.saveIfDirty();
        Store.saveIfDirty();
        if (parent != null) Mc.setScreen(parent);
        else super.onClose();
    }

    @Override
    public void removed() {
        Settings.saveIfDirty();
        Store.saveIfDirty();
        super.removed();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void drawBackground(Gfx g, int mx, int my, float delta) {
        if (Prefs.Appearance.BLUR.on() || Minecraft.getInstance().level == null) {
            drawVanillaBackground(g, mx, my, delta);
        }
        int dim = Math.round(Prefs.Appearance.DIM.i() * 2.55f);
        if (dim > 0) g.fill(0, 0, width, height, Theme.alpha(0, dim));
    }

    private void setCtx(Gfx g, int mx, int my, float dt) {
        ctx.g = g;
        ctx.font = font;
        ctx.mx = mx;
        ctx.my = my;
        ctx.dt = dt;
        ctx.screen = this;
    }

    @Override
    protected void draw(Gfx g, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        drawVanilla(g, mx, my, delta);
        if (Math.abs(menuScale() - k) > 0.001f) { popover = null; layout(); }
        if (current().showsFights() && builtFightsRev != vantage.data.Store.fightsRevision() && popover == null) rebuildRequested = true;
        if (rebuildRequested) rebuild();
        g.push();
        g.scale(k, k);
        try {
            drawMenu(g, Math.round(mx / k), Math.round(my / k), dt);
        } finally {
            g.pop();
        }
    }

    private void drawMenu(Gfx g, int mx, int my, float dt) {
        scroll += (scrollTarget - scroll) * (Prefs.Appearance.ANIMATIONS.on() ? Math.min(1, dt * 18) : 1);
        if (Math.abs(scrollTarget - scroll) < 0.5) scroll = scrollTarget;

        // window
        Theme.glass(g, wx, wy, ww, wh, Theme.BG);
        Theme.boxPart(g, wx, wy, ww, wh, Theme.SIDEBAR, wx, wy, wx + SIDE_W, wy + wh);
        g.fill(wx + SIDE_W, wy, wx + SIDE_W + 1, wy + wh, Theme.LINE);
        drawSidebar(g, mx, my);
        drawHeader(g, mx, my);

        // page, clipped to its area and scrolled
        int off = (int) Math.round(scroll);
        g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
        g.push();
        g.translate(0, -off);
        boolean inContent = Theme.inside(mx, my, cx - 2, cy, cw + 4, ch) && popover == null;
        setCtx(g, mx, inContent ? my + off : -10000, dt);
        for (Widget w : widgets) {
            if (w.y + w.h < cy + off - 2 || w.y > cy + off + ch + 2) continue;
            w.render(ctx);
        }
        String tip = null;
        if (inContent) for (Widget w : widgets) if (w.over(ctx)) { String t = w.tooltip(ctx); if (t != null) tip = t; }
        g.pop();
        g.disableScissor();

        // scrollbar
        if (maxScroll() > 0) {
            int barH = Math.max(18, (int) (ch * (ch / (double) contentH)));
            int barY = cy + (int) ((ch - barH) * (scroll / maxScroll()));
            Theme.pill(g, cx + cw - 3, cy, 3, ch, Theme.LINE);
            Theme.pill(g, cx + cw - 3, barY, 3, barH, Theme.accent());
        }

        // footer
        String hint = "Insert or /vantage";
        Theme.right(g, font, hint, wx + ww - 12, wy + wh - 13, Theme.DIM);
        if (toast != null && System.currentTimeMillis() - toastAt < 5000) {
            String t = Theme.fit(font, toast, ww - SIDE_W - 120);
            Theme.box(g, cx - 2, wy + wh - 16, Theme.width(font, t) + 10, 13, Theme.ROW);
            Theme.text(g, font, t, cx + 3, wy + wh - 13, Theme.WARN);
        }

        // popover and tooltip on top
        if (popover != null) {
            setCtx(g, mx, my, dt);
            popover.render(ctx);
        }
        if (tip != null && popover == null) drawTooltip(g, tip, mx, my);
    }

    /** Room kept under the sidebar entries for the Edit layout and Reset layout buttons. */
    private static final int NAV_FOOT = 50;

    private int navNeed(int step, int label) {
        int labels = 0;
        for (Page p : pages) if (Pages.groupLabel(p) != null) labels++;
        return pages.size() * step + labels * label;
    }

    /** How far the sidebar is scrolled, when its entries don't all fit above the layout buttons. */
    private int navScroll;

    private int navTop() { return wy + NAV_TOP - 4; }

    private int navBottom() { return wy + wh - NAV_FOOT + 2; }

    private int navMaxScroll() { return Math.max(0, NAV_TOP + navNeed(ITEM_STEP, LABEL_H) - (wh - NAV_FOOT)); }

    private int[] navYs = new int[0];

    /** The y of each sidebar entry, in page order, with room for the section labels. */
    private int[] navYs() {
        navScroll = Math.max(0, Math.min(navMaxScroll(), navScroll));
        int[] ys = navYs.length == pages.size() ? navYs : (navYs = new int[pages.size()]);
        int y = wy + NAV_TOP - navScroll;
        for (int i = 0; i < pages.size(); i++) {
            if (Pages.groupLabel(pages.get(i)) != null) y += LABEL_H;
            ys[i] = y;
            y += ITEM_STEP;
        }
        return ys;
    }

    /** Is this sidebar entry at least partly in the visible part of the list? */
    private boolean navVisible(int y) { return y + ITEM_H > navTop() && y < navBottom(); }

    private int navX() { return wx + 10; }

    private int navW() { return SIDE_W - 20; }

    private void drawSidebar(Gfx g, int mx, int my) {
        // brand: a rounded accent badge and the name
        Theme.box(g, navX(), wy + 12, 16, 16, Theme.accent());
        Theme.gloss(g, navX(), wy + 12, 16, 16);
        Theme.centered(g, font, "V", navX() + 8, wy + 16, 0xFFFFFFFF);
        Theme.text(g, font, "Vantage", navX() + 22, wy + 13, Theme.TEXT);
        Theme.small(g, font, "by KwamiX", navX() + 22, wy + 23, Theme.DIM);

        int[] ys = navYs();
        boolean scrolls = navMaxScroll() > 0;
        if (scrolls) g.enableScissor(wx, navTop(), wx + SIDE_W, navBottom());
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            int y = ys[i];
            String label = Pages.groupLabel(p);
            if (label != null) Theme.small(g, font, label, navX() + 4, y - 9, Theme.DIM);
            boolean sel = p == root;
            int ih = ITEM_H, ty = y + 5;
            boolean hot = navVisible(y) && Theme.inside(mx, my, navX(), y, navW(), ih) && my >= navTop() && my < navBottom();
            if (sel) {
                Theme.pill(g, navX(), y, navW(), ih, Theme.accent());
                Theme.gloss(g, navX(), y, navW(), ih);
            } else if (hot) {
                Theme.pill(g, navX(), y, navW(), ih, Theme.ROW_HOVER);
            }
            Theme.icon(g, p.icon(), navX() + 8, ty, sel ? 0xFFFFFFFF : hot ? Theme.LABEL : Theme.DIM);
            Theme.text(g, font, Theme.fit(font, p.title(), navW() - 27), navX() + 21, ty, sel ? 0xFFFFFFFF : hot ? Theme.TEXT : Theme.LABEL);
        }
        if (scrolls) {
            g.disableScissor();
            // a thin bar on the sidebar's edge: where you are in the list
            int top = navTop(), h = navBottom() - top, total = h + navMaxScroll();
            int barH = Math.max(12, h * h / total), barY = top + (h - barH) * navScroll / Math.max(1, navMaxScroll());
            g.fill(wx + SIDE_W - 6, barY, wx + SIDE_W - 4, barY + barH, Theme.fade(0xFFFFFFFF, 0.25f));
        }

        // HUD layout, at the bottom: always one click away, whatever page is open
        Widgets.button(g, font, navX(), editLayoutY(), navW(), 16, "Edit layout", Theme.Icon.MOVE, true,
                Theme.inside(mx, my, navX(), editLayoutY(), navW(), 16), true);
        Widgets.button(g, font, navX(), resetLayoutY(), navW(), 16, "Reset layout", Theme.Icon.RESET, false,
                Theme.inside(mx, my, navX(), resetLayoutY(), navW(), 16), true);
    }

    private int editLayoutY() { return wy + wh - 44; }

    private int resetLayoutY() { return wy + wh - 25; }

    private static String playerName() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player != null) return mc.player.getName().getString();
            return mc.getUser().getName();
        } catch (Throwable t) {
            return "";
        }
    }

    private void drawHeader(Gfx g, int mx, int my) {
        Page p = current();
        int x = cx;
        if (!stack.isEmpty()) {
            boolean hot = Theme.inside(mx, my, cx, wy + 11, 18, 18);
            Theme.pill(g, cx, wy + 11, 18, 18, hot ? Theme.ROW_HOVER : Theme.ROW);
            Theme.icon(g, Theme.Icon.BACK, cx + 5, wy + 16, Theme.TEXT);
            x += 24;
        }
        String sub = p.subtitle();
        Theme.text(g, font, p.title(), x, wy + (sub == null ? 16 : 11), Theme.TEXT);
        if (sub != null) Theme.text(g, font, Theme.fit(font, sub, cw - 50), x, wy + 23, Theme.DIM);
        boolean xHot = Theme.inside(mx, my, wx + ww - 28, wy + 11, 18, 18);
        Theme.pill(g, wx + ww - 28, wy + 11, 18, 18, xHot ? Theme.BAD : Theme.ROW);
        Theme.centered(g, font, "×", wx + ww - 19, wy + 16, Theme.TEXT);
    }

    /** The last tooltip's lines: the same tooltip stays up for many frames, so it's wrapped once. */
    private String tipText;
    private int tipW;
    private List<String> tipLines;

    private void drawTooltip(Gfx g, String tip, int mx, int my) {
        int w = Math.min(220, Theme.width(font, tip) + 10);
        if (!tip.equals(tipText) || w != tipW) {
            tipText = tip;
            tipW = w;
            tipLines = wrap(tip, w - 10);
        }
        List<String> lines = tipLines;
        int h = lines.size() * 10 + 6;
        int x = Math.min(mx + 10, vw - w - 4), y = Math.min(my + 12, vh - h - 4);
        Theme.frame(g, x, y, w, h, Theme.POPUP, Theme.LINE);
        for (int i = 0; i < lines.size(); i++) Theme.text(g, font, lines.get(i), x + 5, y + 4 + i * 10, Theme.LABEL);
    }

    private List<String> wrap(String s, int w) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            if (line.length() > 0 && font.width(line + " " + word) > w) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    // ------------------------------------------------------------------ input

    private void pageCtx(double mx, double my) {
        setCtx(null, (int) mx, (int) (my + Math.round(scroll)), 0);
    }

    @Override
    protected boolean onClick(double evX, double evY, int evB, boolean doubled) {
        double mx = evX / k, my = evY / k;
        int button = evB;
        if (popover != null) {
            setCtx(null, (int) mx, (int) my, 0);
            if (popover.over(ctx)) popoverPressed = popover.click(ctx, button);
            else popover = null;
            return true;
        }
        if (button == 0) {
            if (Theme.inside(mx, my, wx + ww - 28, wy + 11, 18, 18)) { onClose(); return true; }
            if (!stack.isEmpty() && Theme.inside(mx, my, cx, wy + 11, 18, 18)) { Widget.clickSound(); back(); return true; }
            if (Theme.inside(mx, my, navX(), editLayoutY(), navW(), 16)) {
                Widget.clickSound();
                Mc.setScreen(new vantage.hud.HudEditorScreen(this));
                return true;
            }
            if (Theme.inside(mx, my, navX(), resetLayoutY(), navW(), 16)) {
                Widget.clickSound();
                vantage.hud.Hud.resetAllLayouts();
                toast("Every module is back in its starting place.");
                return true;
            }
            int[] ys = navYs();
            for (int i = 0; i < pages.size(); i++) {
                Page p = pages.get(i);
                if (navVisible(ys[i]) && my >= navTop() && my < navBottom() && Theme.inside(mx, my, navX(), ys[i], navW(), ITEM_H)) {
                    if (p != root || !stack.isEmpty()) { Widget.clickSound(); open(p); }
                    return true;
                }
            }
        }
        Widgets.TextBox.focused = null;   // clicking anywhere else stops typing; a text box's own click takes it back
        if (Theme.inside(mx, my, cx - 2, cy, cw + 4, ch)) {
            pageCtx(mx, my);
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.over(ctx) && w.click(ctx, button)) {
                    pressed = w;
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected boolean onDrag(double evX, double evY, int evB, double dx, double dy) {
        if (popoverPressed && popover != null) {
            setCtx(null, (int) (evX / k), (int) (evY / k), 0);
            popover.drag(ctx);
            return true;
        }
        if (pressed != null) {
            pageCtx(evX / k, evY / k);
            pressed.drag(ctx);
            return true;
        }
        return false;
    }

    @Override
    protected boolean onRelease(double evX, double evY, int evB) {
        if (popoverPressed) {
            popoverPressed = false;
            if (popover != null) {
                setCtx(null, (int) (evX / k), (int) (evY / k), 0);
                popover.release(ctx);
            }
        }
        if (pressed != null) {
            pageCtx(evX / k, evY / k);
            pressed.release(ctx);
            pressed = null;
        }
        Settings.saveIfDirty();
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (popover != null) return true;
        if (navMaxScroll() > 0 && Theme.inside(mx / k, my / k, wx, navTop(), SIDE_W, navBottom() - navTop())) {
            navScroll = Math.max(0, Math.min(navMaxScroll(), navScroll - (int) Math.round(scrollY * 20)));
            return true;
        }
        if (maxScroll() > 0 && Theme.inside(mx / k, my / k, cx - 2, cy, cw + 4, ch)) {
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - scrollY * 28));
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    protected boolean onKey(int key) {
        // a focused text box takes the key first (Backspace, Esc to stop typing, and letters that are keybinds)
        for (Widget w : widgets) if (w.key(ctx, key)) { if (rebuildRequested) rebuild(); return true; }
        if (key == 256) { // Esc: close popover, then go back, then close
            if (popover != null) { popover = null; return true; }
            if (!stack.isEmpty()) { back(); return true; }
        }
        return false;
    }

    @Override
    protected boolean onChar(int codepoint) {
        for (Widget w : widgets) if (w.typed(ctx, codepoint)) { if (rebuildRequested) rebuild(); return true; }
        return false;
    }

    public static void openMenu() {
        Mc.setScreen(new MenuScreen());
    }
}
