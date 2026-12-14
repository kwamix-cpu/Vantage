package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import vantage.coach.CoachMode;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.Store;
import vantage.ui.pages.ModsPage;
import vantage.ui.pages.Pages;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;

/**
 * Vantage's menu (1.3.4-beta.11), laid out like KwamiX's mod menu mockup: one glass window with a sidebar
 * on the left (the logo, how many mods are on, your profile, every page with its count, and the gamemode
 * picker at the bottom), a top bar (search, settings, Keybinds, Reset HUD and your player card), tabs or the
 * page title under it, then the page. The Mods page adds a config panel fixed on the right. Pages scroll
 * and are clipped to their area; sub-pages (a module's settings) open with a back button.
 */
public class MenuScreen extends VScreen {
    /** Sidebar width, top bar height and the tabs/title row under it. */
    private static final int SIDE_W = 148, TOP_H = 32, HEAD_H = 24, NAV_H = 18;

    private final List<Page> pages = Pages.main();
    private Page root;                          // the sidebar page that's open
    private final Deque<Page> stack = new ArrayDeque<>(); // sub-pages on top of it
    private final List<Widget> widgets = new ArrayList<>();
    private final List<Widget> side = new ArrayList<>();
    private final Widget.Ctx ctx = new Widget.Ctx();
    private Widget pressed;
    private boolean pressedSide;
    private Widget popover;
    /** The mouse went down inside the popover, so drags and the release go to it. */
    private boolean popoverPressed;
    /** Set while the fixed side panel handles a click, so popovers it opens aren't moved by the page's scroll. */
    private boolean inSide;
    private int wx, wy, ww, wh, cx, cy, cw, ch;  // window and page area
    private int sx, sy, sw, sh;                  // side panel, sw = 0 when the page has none
    /** Menu scale: everything is drawn k times the game's GUI size, in a vw x vh space. */
    private float k = 1;
    private int vw, vh;
    /** The smallest space the menu is laid out in; a scale that would leave less is lowered. */
    private static final int MIN_W = 440, MIN_H = 280;
    private double scroll, scrollTarget, sideScroll;
    private int contentH, sideH;
    private long lastNanos = System.nanoTime();
    private boolean rebuildRequested;
    private int builtFightsRev = Integer.MIN_VALUE;
    private String toast;
    private long toastAt;

    /** What's typed in the search box. While it isn't empty, the page shows every matching setting instead. */
    private String query = "";
    private final Widgets.TextBox search = new Widgets.TextBox("menu.search", "Search mods, settings...", () -> query, q -> {
        query = q;
        scroll = scrollTarget = 0;
        requestRebuild();
    });

    /** The screen to go back to when the menu closes (Mod Menu's list, the main menu), or null to close to the game. */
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
        // opening the menu starts on the Mods page; only a page asked for opens elsewhere
        root = open != null ? open : pages.get(0);
        if (!pages.contains(root)) {
            stack.push(root);
            root = pages.get(0);
        }
    }

    /** Closing the menu goes back to {@code parent} (the main menu) instead of the game. */
    public MenuScreen from(Screen parent) {
        this.parent = parent;
        return this;
    }

    public Page current() { return stack.isEmpty() ? root : stack.peek(); }

    /** The page being drawn: the search results while something is typed in the search box, else the open page. */
    private Page shown() { return query.isBlank() ? current() : new SearchPage(query); }

    private Page shownPage;

    /** Types into the search box (used by tests). */
    public void devSearch(String q) {
        query = q;
        requestRebuild();
    }

    // ------------------------------------------------------------------ navigation

    public void open(Page p) {
        query = "";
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

    /** Converts a y position on the page to the screen (pages scroll; the side panel doesn't). */
    public int screenY(int pageY) { return inSide ? pageY - (int) Math.round(sideScroll) : pageY - (int) Math.round(scroll); }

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
        Page p = shownPage != null ? shownPage : current();
        ww = Math.min(p.preferredWidth(), vw - 12);
        wh = Math.min(p.preferredHeight() + 40, vh - 12);
        wx = (vw - ww) / 2;
        wy = (vh - wh) / 2;
        int px = wx + SIDE_W + 10, pw = wx + ww - 10 - px;
        int sideW = query.isBlank() ? p.sideWidth() : 0;
        if (sideW > 0 && pw - sideW - 10 < 240) sideW = 0;   // too narrow: no side panel
        sw = sideW;
        cx = px;
        cw = sideW > 0 ? pw - sideW - 10 : pw;
        cy = wy + TOP_H + HEAD_H + 6;
        ch = wy + wh - 8 - cy;
        sx = cx + cw + 10;
        sy = wy + TOP_H + 8;
        sh = wy + wh - 8 - sy;
    }

    private void rebuild() {
        rebuildRequested = false;
        builtFightsRev = vantage.data.Store.fightsRevision();
        shownPage = shown();
        fitWindow();
        widgets.clear();
        side.clear();
        pressed = null;
        Layout l = new Layout(widgets, font, cx, cy + 2, cw - 6);
        shownPage.build(this, l);
        l.end();
        contentH = l.y() - cy;
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll = Math.max(0, Math.min(maxScroll(), scroll));
        if (sw > 0) {
            Layout s = new Layout(side, font, sx + 8, sy + 6, sw - 16);
            shownPage.buildSide(this, s);
            s.end();
            sideH = s.y() - sy;
            sideScroll = Math.max(0, Math.min(maxSideScroll(), sideScroll));
        }
    }

    private double maxScroll() { return Math.max(0, contentH - ch); }

    private double maxSideScroll() { return Math.max(0, sideH + 4 - sh); }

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

    /** The glass of the window: dark navy, see-through by the menu opacity, never below 70%. */
    private static int windowFill() {
        return Theme.alpha(0x0C1219, Math.round(255 * Math.max(0.72f, Math.min(0.95f, Prefs.Appearance.OPACITY.i() / 100f))));
    }

    private static final int PANEL_BORDER = 0x339FB8D0;

    private void drawMenu(Gfx g, int mx, int my, float dt) {
        scroll += (scrollTarget - scroll) * (Prefs.Appearance.ANIMATIONS.on() ? Math.min(1, dt * 18) : 1);
        if (Math.abs(scrollTarget - scroll) < 0.5) scroll = scrollTarget;

        // the window, its sidebar, the line under the top bar
        Theme.glass(g, wx, wy, ww, wh, 0);
        Theme.frame(g, wx, wy, ww, wh, windowFill(), PANEL_BORDER);
        Theme.boxPart(g, wx, wy, ww, wh, 0x22000000, wx + 1, wy + 1, wx + SIDE_W, wy + wh - 1);
        g.fill(wx + SIDE_W, wy + 1, wx + SIDE_W + 1, wy + wh - 1, Theme.LINE);
        g.fill(wx + SIDE_W + 1, wy + TOP_H, wx + ww - 1, wy + TOP_H + 1, Theme.LINE);
        if (sw > 0) {
            g.fill(sx - 5, wy + TOP_H + 1, sx - 4, wy + wh - 1, Theme.LINE);
            Theme.boxPart(g, wx, wy, ww, wh, 0x18000000, sx - 4, wy + TOP_H + 1, wx + ww - 1, wy + wh - 1);
        }
        boolean free = popover == null && !modeOpen;
        drawSidebar(g, free ? mx : -10000, my);
        drawTopBar(g, free ? mx : -10000, my);
        drawHead(g, free ? mx : -10000, my);

        // page, clipped to its area and scrolled
        int off = (int) Math.round(scroll);
        g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
        g.push();
        g.translate(0, -off);
        boolean inContent = Theme.inside(mx, my, cx - 2, cy, cw + 4, ch) && free;
        setCtx(g, mx, inContent ? my + off : -10000, dt);
        for (Widget w : widgets) {
            if (w.y + w.h < cy + off - 2 || w.y > cy + off + ch + 2) continue;
            w.render(ctx);
        }
        String tip = null;
        if (inContent) for (Widget w : widgets) if (w.over(ctx)) { String t = w.tooltip(ctx); if (t != null) tip = t; }
        g.pop();
        g.disableScissor();

        if (maxScroll() > 0) {
            int barH = Math.max(18, (int) (ch * (ch / (double) contentH)));
            int barY = cy + (int) ((ch - barH) * (scroll / maxScroll()));
            Theme.pill(g, cx + cw - 3, cy, 3, ch, Theme.LINE);
            Theme.pill(g, cx + cw - 3, barY, 3, barH, Theme.accent());
        }

        // the fixed side panel
        if (sw > 0) {
            int soff = (int) Math.round(sideScroll);
            g.enableScissor(sx, sy, sx + sw, sy + sh);
            g.push();
            g.translate(0, -soff);
            boolean inSidePanel = Theme.inside(mx, my, sx, sy, sw, sh) && free;
            setCtx(g, mx, inSidePanel ? my + soff : -10000, dt);
            for (Widget w : side) w.render(ctx);
            if (inSidePanel) for (Widget w : side) if (w.over(ctx)) { String t = w.tooltip(ctx); if (t != null) tip = t; }
            g.pop();
            g.disableScissor();
        }

        // toast at the bottom of the page
        if (toast != null && System.currentTimeMillis() - toastAt < 5000) {
            String t = Theme.fit(font, toast, cw - 20);
            int tw = Theme.width(font, t) + 16, tx = cx + (cw - tw) / 2, ty = wy + wh - 26;
            Theme.frame(g, tx, ty, tw, 16, Theme.POPUP, Theme.alpha(Theme.WARN, 0x80));
            Theme.text(g, font, t, tx + 8, ty + 4, Theme.WARN);
        }

        if (modeOpen) drawModeList(g, mx, my);
        if (popover != null) {
            setCtx(g, mx, my, dt);
            popover.render(ctx);
        }
        if (tip == null) tip = chromeTip;
        if (tip != null && popover == null && !modeOpen) drawTooltip(g, tip, mx, my);
    }

    // ------------------------------------------------------------------ sidebar

    private String chromeTip;
    private int[] navY = new int[0];

    private int profileY() { return wy + 52; }

    private int modeBoxY() { return wy + wh - 26; }

    private void drawSidebar(Gfx g, int mx, int my) {
        int x = wx + 10, y = wy + 10;
        // brand: the logo, VANTAGE // MODS and the version
        Logo.draw(g, x, y, 20, 1f);
        int bx = x + Logo.widthFor(20) + 6;
        Theme.text(g, font, "VANTAGE", bx, y + 1, Theme.TEXT);
        Theme.text(g, font, "// MODS", bx + Theme.width(font, "VANTAGE "), y + 1, Theme.accentSoft());
        Theme.small(g, font, versionLabel(), bx, y + 12, Theme.DIM);

        // how many mods are on, and your profile
        int ay = y + 28;
        Theme.icon(g, Theme.Icon.LIST, x, ay, Theme.accentSoft());
        Theme.small(g, font, "Active: " + ModsPage.enabledCount() + " / " + ModsPage.total() + " mods", x + 11, ay + 1, Theme.LABEL);
        int py = profileY(), pw = SIDE_W - 20;
        boolean pHot = Theme.inside(mx, my, x, py, pw, 15);
        Theme.frame(g, x, py, pw, 15, pHot ? Theme.ROW_HOVER : Theme.ROW, pHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.icon(g, Theme.Icon.PEOPLE, x + 4, py + 4, Theme.LABEL);
        Theme.small(g, font, Theme.fit(font, "Profile: " + You.badge(), Math.round((pw - 18) / Theme.smallScale(g))), x + 15, py + 5, Theme.TEXT);
        if (pHot) chromeTip = "Your tier in the gamemode you play. Click for your Tier Ranking";
        g.fill(wx + 8, py + 22, wx + SIDE_W - 8, py + 23, Theme.LINE);

        // every page, in its group
        int ny = py + 28;
        if (navY.length != pages.size()) navY = new int[pages.size()];
        String tip = pHot ? chromeTip : null;
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            String group = Pages.groupLabel(p);
            if (group != null && i > 0) ny += 4;
            if (group != null && ny + NAV_H * 2 < modeBoxY()) {
                Theme.small(g, font, group, x + 2, ny + 1, Theme.DIM);
                ny += 10;
            }
            navY[i] = ny;
            boolean sel = p == root && query.isBlank(), hot = Theme.inside(mx, my, wx + 6, ny, SIDE_W - 12, NAV_H);
            if (sel) {
                Theme.frame(g, wx + 6, ny, SIDE_W - 12, NAV_H, Theme.alpha(Theme.accent(), 0x26), Theme.alpha(Theme.accent(), 0x70));
                Theme.boxPart(g, wx + 6, ny, SIDE_W - 12, NAV_H, Theme.accent(), wx + 7, ny + 4, wx + 9, ny + NAV_H - 4);
            } else if (hot) {
                Theme.box(g, wx + 6, ny, SIDE_W - 12, NAV_H, Theme.ROW_HOVER);
            }
            Theme.icon(g, p.icon(), x + 4, ny + 5, sel ? Theme.accentSoft() : hot ? Theme.TEXT : Theme.LABEL);
            Theme.text(g, font, railName(p), x + 17, ny + 5, sel ? 0xFFFFFFFF : hot ? Theme.TEXT : Theme.LABEL);
            String b = p.badge();
            if (b != null) {
                int bw = Theme.width(font, b) + 8;
                Theme.pill(g, wx + SIDE_W - 10 - bw, ny + 3, bw, 12, sel ? Theme.alpha(Theme.accent(), 0x55) : 0x30FFFFFF);
                Theme.centered(g, font, b, wx + SIDE_W - 10 - bw / 2, ny + 5, sel ? 0xFFFFFFFF : Theme.LABEL);
            }
            ny += NAV_H + 1;
        }

        // the gamemode picker at the bottom: the coach and tier ranking follow it
        int my0 = modeBoxY(), mw = SIDE_W - 20;
        boolean mHot = Theme.inside(mx, my, x, my0, mw, 16) || modeOpen;
        Theme.frame(g, x, my0, mw, 16, mHot ? Theme.ROW_HOVER : Theme.CONTROL, mHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.text(g, font, Theme.fit(font, CoachMode.current().label, mw - 20), x + 6, my0 + 4, Theme.TEXT);
        TitleMenuScreen.chevron(g, x + mw - 11, my0 + 7, modeOpen, Theme.LABEL);
        if (Theme.inside(mx, my, x, my0, mw, 16)) tip = "The gamemode you play: the coach and tier ranking follow it";
        chromeTip = tip;
    }

    /** The name in the sidebar: the page title, shortened where it's long. */
    private static String railName(Page p) {
        String t = p.title();
        return switch (t) {
            case "Replay Settings" -> "Replays";
            default -> t;
        };
    }

    private boolean modeOpen;

    private void drawModeList(Gfx g, int mx, int my) {
        String[] labels = CoachMode.labels();
        int rowH = 13, x = wx + 10, w = SIDE_W - 20, h = labels.length * rowH + 6, y = modeBoxY() - 2 - h;
        Theme.frame(g, x, y, w, h, Theme.POPUP, Theme.BORDER_HOT);
        int cur = Prefs.Coach.MODE.i();
        for (int i = 0; i < labels.length; i++) {
            int ry = y + 3 + i * rowH;
            boolean hot = Theme.inside(mx, my, x + 2, ry, w - 4, rowH);
            if (hot) Theme.box(g, x + 2, ry, w - 4, rowH, Theme.ROW_HOVER);
            if (i == cur) g.fill(x + 3, ry + 3, x + 4, ry + rowH - 3, Theme.accent());
            Theme.text(g, font, labels[i], x + 8, ry + 3, i == cur ? Theme.accentSoft() : Theme.TEXT);
        }
    }

    private int modeAt(double mx, double my) {
        String[] labels = CoachMode.labels();
        int rowH = 13, x = wx + 10, w = SIDE_W - 20, h = labels.length * rowH + 6, y = modeBoxY() - 2 - h;
        for (int i = 0; i < labels.length; i++) if (Theme.inside(mx, my, x + 2, y + 3 + i * rowH, w - 4, rowH)) return i;
        return -1;
    }

    // ------------------------------------------------------------------ top bar

    /** "v1.3.3-beta.20", without the Minecraft version the jar's version carries after the +. */
    private static String versionLabel() {
        String v = vantage.Vantage.VERSION;
        int plus = v.indexOf('+');
        return "v" + (plus > 0 ? v.substring(0, plus) : v);
    }

    private static final int BAR_H = 18;

    private int barY() { return wy + (TOP_H - BAR_H) / 2; }

    private int closeX() { return wx + ww - 10 - BAR_H; }

    private int cardW() { return Math.max(96, Math.min(130, Theme.width(font, You.name()) + 52)); }

    private int cardX() { return closeX() - 6 - cardW(); }

    private int resetW() { return Theme.width(font, "Reset HUD") + 22; }

    private int resetX() { return cardX() - 8 - resetW(); }

    private int keysW() { return Theme.width(font, "Keybinds") + 22; }

    private int keysX() { return resetX() - 4 - keysW(); }

    private int cogX() { return keysX() - 4 - BAR_H; }

    private int searchX() { return wx + SIDE_W + 10; }

    private int searchW() { return Math.max(90, Math.min(260, cogX() - 10 - searchX())); }

    private void drawTopBar(Gfx g, int mx, int my) {
        int y = barY();
        search.x = searchX();
        search.y = y;
        search.w = searchW();
        search.h = BAR_H;
        setCtx(g, mx, my, 0);
        search.render(ctx);

        // settings cog, Keybinds and Reset HUD
        boolean cogHot = Theme.inside(mx, my, cogX(), y, BAR_H, BAR_H);
        Theme.frame(g, cogX(), y, BAR_H, BAR_H, cogHot ? Theme.ROW_HOVER : Theme.ROW, cogHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.icon(g, Theme.Icon.GEAR, cogX() + 5, y + 5, cogHot ? Theme.accentSoft() : Theme.LABEL);
        if (cogHot) chromeTip = "Appearance: accent colour, menu size and opacity";
        Widgets.button(g, font, keysX(), y, keysW(), BAR_H, "Keybinds", Theme.Icon.KEYS, false, Theme.inside(mx, my, keysX(), y, keysW(), BAR_H), true);
        Widgets.button(g, font, resetX(), y, resetW(), BAR_H, "Reset HUD", Theme.Icon.RESET, false, Theme.inside(mx, my, resetX(), y, resetW(), BAR_H), true);
        if (Theme.inside(mx, my, resetX(), y, resetW(), BAR_H)) chromeTip = "Put every HUD element back in its starting place";

        // you: your face, name and tier badge
        int px = cardX(), pw = cardW();
        Theme.frame(g, px, y - 3, pw, BAR_H + 6, Theme.ROW, Theme.BORDER);
        You.face(g, font, px + 4, y, 18);
        Theme.text(g, font, Theme.fit(font, You.name(), pw - 30), px + 26, y - 1, Theme.TEXT);
        You.drawBadge(g, font, px + 26, y + 9);

        // close
        int clx = closeX();
        boolean xHot = Theme.inside(mx, my, clx, y, BAR_H, BAR_H);
        Theme.frame(g, clx, y, BAR_H, BAR_H, xHot ? Theme.BAD : Theme.ROW, xHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.centered(g, font, "×", clx + BAR_H / 2, y + 5, Theme.TEXT);
    }

    // ------------------------------------------------------------------ tabs or the page title

    private int[] tabX = new int[0], tabW = new int[0];

    private int headY() { return wy + TOP_H + 4; }

    private void drawHead(Gfx g, int mx, int my) {
        Page p = shownPage != null ? shownPage : current();
        int y = headY(), x = cx, right = sw > 0 ? cx + cw : wx + ww - 10;
        List<String> tabs = query.isBlank() && stack.isEmpty() ? p.tabs() : null;
        if (tabs != null) {
            if (tabX.length != tabs.size()) { tabX = new int[tabs.size()]; tabW = new int[tabs.size()]; }
            for (int i = 0; i < tabs.size(); i++) {
                String t = tabs.get(i).toUpperCase(java.util.Locale.ROOT);
                int w = Theme.width(font, t) + 12;
                tabX[i] = x;
                tabW[i] = w;
                boolean sel = p.selectedTab() == i, hot = Theme.inside(mx, my, x, y, w, HEAD_H - 4);
                if (hot && !sel) Theme.box(g, x, y, w, HEAD_H - 4, Theme.ROW_HOVER);
                Theme.text(g, font, t, x + 6, y + 6, sel ? 0xFFFFFFFF : hot ? Theme.TEXT : Theme.LABEL);
                if (sel) Theme.pill(g, x + 4, y + HEAD_H - 6, w - 8, 2, Theme.accent());
                x += w + 2;
            }
        } else {
            tabX = new int[0];
            int ty = y + 6;
            if (!stack.isEmpty() && query.isBlank()) {
                boolean hot = Theme.inside(mx, my, cx, ty - 5, 18, 18);
                Theme.card(g, cx, ty - 5, 18, 18, hot ? Theme.ROW_HOVER : Theme.ROW, hot);
                Theme.icon(g, Theme.Icon.BACK, cx + 5, ty, Theme.TEXT);
                x += 24;
            }
            String title = p.title().toUpperCase(java.util.Locale.ROOT);
            Theme.text(g, font, title, x, ty, Theme.TEXT);
            String sub = p.subtitle();
            if (sub != null) {
                int sx0 = x + Theme.width(font, title) + 8;
                g.fill(sx0 - 4, ty, sx0 - 3, ty + 8, Theme.LINE);
                Theme.text(g, font, Theme.fit(font, sub, right - sx0), sx0 + 1, ty, Theme.DIM);
            }
        }
        g.fill(cx, y + HEAD_H - 3, right, y + HEAD_H - 2, Theme.LINE);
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

    private void sideCtx(double mx, double my) {
        setCtx(null, (int) mx, (int) (my + Math.round(sideScroll)), 0);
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
        if (modeOpen) {
            modeOpen = false;
            int i = modeAt(mx, my);
            if (i >= 0) {
                Widget.clickSound();
                Prefs.Coach.MODE.set(i);
                Settings.saveIfDirty();
                requestRebuild();
            }
            return true;
        }
        if (button == 0) {
            int y = barY();
            if (Theme.inside(mx, my, closeX(), y, BAR_H, BAR_H)) { onClose(); return true; }
            if (Theme.inside(mx, my, search.x, search.y, search.w, search.h)) {
                setCtx(null, (int) mx, (int) my, 0);
                search.click(ctx, button);
                return true;
            }
            if (Theme.inside(mx, my, cogX(), y, BAR_H, BAR_H)) { Widget.clickSound(); open(Pages.APPEARANCE); return true; }
            if (Theme.inside(mx, my, keysX(), y, keysW(), BAR_H)) {
                Widget.clickSound();
                Mc.setScreen(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, Minecraft.getInstance().options));
                return true;
            }
            if (Theme.inside(mx, my, resetX(), y, resetW(), BAR_H)) {
                Widget.clickSound();
                vantage.hud.Hud.resetAllLayouts();
                toast("Every HUD element is back in its starting place.");
                return true;
            }
            if (Theme.inside(mx, my, cardX(), y - 3, cardW(), BAR_H + 6)) { Widget.clickSound(); open(Pages.PROFILE); return true; }
            if (Theme.inside(mx, my, wx + 10, profileY(), SIDE_W - 20, 15)) { Widget.clickSound(); open(Pages.PROFILE); return true; }
            if (Theme.inside(mx, my, wx + 10, modeBoxY(), SIDE_W - 20, 16)) { Widget.clickSound(); modeOpen = true; return true; }
            for (int i = 0; i < Math.min(pages.size(), navY.length); i++) {
                Page p = pages.get(i);
                if (Theme.inside(mx, my, wx + 6, navY[i], SIDE_W - 12, NAV_H)) {
                    if (p != root || !stack.isEmpty() || !query.isBlank()) { Widget.clickSound(); open(p); }
                    return true;
                }
            }
            for (int i = 0; i < tabX.length; i++) {
                if (Theme.inside(mx, my, tabX[i], headY(), tabW[i], HEAD_H - 4)) {
                    Widget.clickSound();
                    current().selectTab(i);
                    scroll = scrollTarget = 0;
                    rebuild();
                    return true;
                }
            }
            if (tabX.length == 0 && !stack.isEmpty() && query.isBlank() && Theme.inside(mx, my, cx, headY() + 1, 18, 18)) { Widget.clickSound(); back(); return true; }
        }
        Widgets.TextBox.focused = null;   // clicking anywhere else stops typing; a text box's own click takes it back
        if (sw > 0 && Theme.inside(mx, my, sx, sy, sw, sh)) {
            sideCtx(mx, my);
            inSide = true;
            try {
                for (int i = side.size() - 1; i >= 0; i--) {
                    Widget w = side.get(i);
                    if (w.over(ctx) && w.click(ctx, button)) {
                        pressed = w;
                        pressedSide = true;
                        return true;
                    }
                }
            } finally {
                inSide = false;
            }
        }
        if (Theme.inside(mx, my, cx - 2, cy, cw + 4, ch)) {
            pageCtx(mx, my);
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.over(ctx) && w.click(ctx, button)) {
                    pressed = w;
                    pressedSide = false;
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
            if (pressedSide) sideCtx(evX / k, evY / k);
            else pageCtx(evX / k, evY / k);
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
            if (pressedSide) sideCtx(evX / k, evY / k);
            else pageCtx(evX / k, evY / k);
            pressed.release(ctx);
            pressed = null;
        }
        Settings.saveIfDirty();
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (popover != null || modeOpen) return true;
        if (sw > 0 && maxSideScroll() > 0 && Theme.inside(mx / k, my / k, sx, sy, sw, sh)) {
            sideScroll = Math.max(0, Math.min(maxSideScroll(), sideScroll - scrollY * 20));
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
        if (search.key(ctx, key)) { if (rebuildRequested) rebuild(); return true; }
        for (Widget w : widgets) if (w.key(ctx, key)) { if (rebuildRequested) rebuild(); return true; }
        if (key == 256) { // Esc: close a popover or the gamemode list, then clear the search, then go back, then close
            if (modeOpen) { modeOpen = false; return true; }
            if (popover != null) { popover = null; return true; }
            if (!query.isBlank()) { query = ""; scroll = scrollTarget = 0; rebuild(); return true; }
            if (!stack.isEmpty()) { back(); return true; }
        }
        return false;
    }

    @Override
    protected boolean onChar(int codepoint) {
        if (search.typed(ctx, codepoint)) { if (rebuildRequested) rebuild(); return true; }
        for (Widget w : widgets) if (w.typed(ctx, codepoint)) { if (rebuildRequested) rebuild(); return true; }
        return false;
    }

    public static void openMenu() {
        Mc.setScreen(new MenuScreen());
    }
}
