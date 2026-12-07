package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.Store;
import vantage.ui.pages.Pages;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Vantage's menu: a sidebar of pages on the left, the open page on the right. Pages scroll and are
 * clipped to their area; sub-pages (a module's settings) open with a back button.
 */
public class MenuScreen extends Screen {
    private static final int SIDE_W = 112, HEAD_H = 40, FOOT_H = 18;
    private static Page lastPage;

    private final List<Page> pages = Pages.main();
    private Page root;                          // the sidebar page that's open
    private final Deque<Page> stack = new ArrayDeque<>(); // sub-pages on top of it
    private final List<Widget> widgets = new ArrayList<>();
    private final Widget.Ctx ctx = new Widget.Ctx();
    private Widget pressed;
    private Widget popover;
    private int wx, wy, ww, wh, cx, cy, cw, ch;  // window and content area
    private double scroll, scrollTarget;
    private int contentH;
    private long lastNanos = System.nanoTime();
    private boolean rebuildRequested;
    private String toast;
    private long toastAt;

    public MenuScreen() { this(null); }

    public MenuScreen(Page open) {
        super(Component.literal("Vantage"));
        root = open != null ? open : lastPage != null ? lastPage : pages.get(0);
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
            lastPage = p;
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
        if (w.y + w.h > height - 4) w.y = Math.max(4, w.y - w.h - 22);
        w.x = Math.max(4, Math.min(width - w.w - 4, w.x));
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

    @Override
    protected void init() {
        super.init();
        ww = Math.min(580, width - 12);
        wh = Math.min(350, height - 12);
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        cx = wx + SIDE_W + 12;
        cw = ww - SIDE_W - 24;
        cy = wy + HEAD_H;
        ch = wh - HEAD_H - FOOT_H;
        rebuild();
    }

    private void rebuild() {
        rebuildRequested = false;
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
        super.onClose();
    }

    @Override
    public void removed() {
        Settings.saveIfDirty();
        Store.saveIfDirty();
        super.removed();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (Prefs.Appearance.BLUR.on() || Minecraft.getInstance().level == null) {
            super.extractBackground(g, mx, my, delta);
        }
        int dim = Math.round(Prefs.Appearance.DIM.i() * 2.55f);
        if (dim > 0) g.fill(0, 0, width, height, Theme.alpha(0, dim));
    }

    private void setCtx(GuiGraphicsExtractor g, int mx, int my, float dt) {
        ctx.g = g;
        ctx.font = font;
        ctx.mx = mx;
        ctx.my = my;
        ctx.dt = dt;
        ctx.screen = this;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        super.extractRenderState(g, mx, my, delta);
        if (rebuildRequested) rebuild();

        scroll += (scrollTarget - scroll) * (Prefs.Appearance.ANIMATIONS.on() ? Math.min(1, dt * 18) : 1);
        if (Math.abs(scrollTarget - scroll) < 0.5) scroll = scrollTarget;

        // window
        Theme.glass(g, wx, wy, ww, wh, Theme.BG);
        g.fill(wx, wy, wx + SIDE_W, wy + wh, Theme.SIDEBAR);
        g.fill(wx + 1, wy, wx + ww - 1, wy + 2, Theme.accent());
        drawSidebar(g, mx, my);
        drawHeader(g, mx, my);

        // page, clipped to its area and scrolled
        int off = (int) Math.round(scroll);
        g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
        g.pose().pushMatrix();
        g.pose().translate(0, -off);
        boolean inContent = Theme.inside(mx, my, cx - 2, cy, cw + 4, ch) && popover == null;
        setCtx(g, mx, inContent ? my + off : -10000, dt);
        for (Widget w : widgets) {
            if (w.y + w.h < cy + off - 2 || w.y > cy + off + ch + 2) continue;
            w.render(ctx);
        }
        String tip = null;
        if (inContent) for (Widget w : widgets) if (w.over(ctx)) { String t = w.tooltip(ctx); if (t != null) tip = t; }
        g.pose().popMatrix();
        g.disableScissor();

        // scrollbar
        if (maxScroll() > 0) {
            int barH = Math.max(18, (int) (ch * (ch / (double) contentH)));
            int barY = cy + (int) ((ch - barH) * (scroll / maxScroll()));
            g.fill(cx + cw - 2, cy, cx + cw, cy + ch, Theme.LINE);
            Theme.box(g, cx + cw - 2, barY, 2, barH, Theme.accent());
        }

        // footer
        String hint = "Insert or /vantage";
        Theme.right(g, font, hint, wx + ww - 10, wy + wh - 13, Theme.DIM);
        if (toast != null && System.currentTimeMillis() - toastAt < 5000) {
            String t = Theme.fit(font, toast, ww - SIDE_W - 120);
            Theme.box(g, cx - 2, wy + wh - 16, font.width(t) + 10, 13, Theme.ROW);
            Theme.text(g, font, t, cx + 3, wy + wh - 13, Theme.WARN);
        }

        // popover and tooltip on top
        if (popover != null) {
            setCtx(g, mx, my, dt);
            popover.render(ctx);
        }
        if (tip != null && popover == null) drawTooltip(g, tip, mx, my);
    }

    private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
        Theme.text(g, font, "VANTAGE", wx + 12, wy + 12, Theme.TEXT);
        Theme.text(g, font, "by KwamiX", wx + 12, wy + 23, Theme.DIM);
        int y = wy + 42;
        for (Page p : pages) {
            boolean sel = p == root;
            boolean hot = Theme.inside(mx, my, wx + 6, y, SIDE_W - 12, 18);
            if (sel || hot) Theme.box(g, wx + 6, y, SIDE_W - 12, 18, sel ? Theme.ROW_HOVER : Theme.ROW);
            if (sel) g.fill(wx + 6, y + 4, wx + 8, y + 14, Theme.accent());
            Theme.icon(g, p.icon(), wx + 14, y + 5, sel ? Theme.accentSoft() : Theme.DIM);
            Theme.text(g, font, p.title(), wx + 27, y + 5, sel ? Theme.TEXT : Theme.LABEL);
            y += 20;
        }
        Theme.text(g, font, vantage.Vantage.VERSION + " · 26.2", wx + 12, wy + wh - 13, Theme.DIM);
    }

    private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
        Page p = current();
        int x = cx;
        if (!stack.isEmpty()) {
            boolean hot = Theme.inside(mx, my, cx, wy + 11, 16, 16);
            Theme.box(g, cx, wy + 11, 16, 16, hot ? Theme.ROW_HOVER : Theme.ROW);
            Theme.icon(g, Theme.Icon.BACK, cx + 4, wy + 15, Theme.TEXT);
            x += 22;
        }
        String sub = p.subtitle();
        Theme.text(g, font, p.title(), x, wy + (sub == null ? 15 : 10), Theme.TEXT);
        if (sub != null) Theme.text(g, font, Theme.fit(font, sub, cw - 40), x, wy + 22, Theme.DIM);
        boolean xHot = Theme.inside(mx, my, wx + ww - 22, wy + 10, 14, 14);
        Theme.box(g, wx + ww - 22, wy + 10, 14, 14, xHot ? Theme.BAD : Theme.ROW);
        Theme.centered(g, font, "×", wx + ww - 15, wy + 13, Theme.TEXT);
        Theme.hline(g, cx, cx + cw, cy - 4, Theme.LINE);
    }

    private void drawTooltip(GuiGraphicsExtractor g, String tip, int mx, int my) {
        int w = Math.min(220, font.width(tip) + 10);
        List<String> lines = wrap(tip, w - 10);
        int h = lines.size() * 10 + 6;
        int x = Math.min(mx + 10, width - w - 4), y = Math.min(my + 12, height - h - 4);
        Theme.frame(g, x, y, w, h, Theme.CARD, Theme.LINE);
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
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        if (popover != null) {
            setCtx(null, (int) mx, (int) my, 0);
            if (popover.over(ctx)) popover.click(ctx, button);
            else popover = null;
            return true;
        }
        if (button == 0) {
            if (Theme.inside(mx, my, wx + ww - 22, wy + 10, 14, 14)) { onClose(); return true; }
            if (!stack.isEmpty() && Theme.inside(mx, my, cx, wy + 11, 16, 16)) { Widget.clickSound(); back(); return true; }
            int y = wy + 42;
            for (Page p : pages) {
                if (Theme.inside(mx, my, wx + 6, y, SIDE_W - 12, 18)) {
                    if (p != root || !stack.isEmpty()) { Widget.clickSound(); open(p); }
                    return true;
                }
                y += 20;
            }
        }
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
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double dx, double dy) {
        if (pressed != null) {
            pageCtx(click.x(), click.y());
            pressed.drag(ctx);
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (pressed != null) {
            pageCtx(click.x(), click.y());
            pressed.release(ctx);
            pressed = null;
        }
        Settings.saveIfDirty();
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (popover != null) return true;
        if (maxScroll() > 0 && Theme.inside(mx, my, cx - 2, cy, cw + 4, ch)) {
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - scrollY * 28));
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) { // Esc: close popover, then go back, then close
            if (popover != null) { popover = null; return true; }
            if (!stack.isEmpty()) { back(); return true; }
        }
        return super.keyPressed(event);
    }

    public static void openMenu() {
        Minecraft.getInstance().gui.setScreen(new MenuScreen());
    }
}
