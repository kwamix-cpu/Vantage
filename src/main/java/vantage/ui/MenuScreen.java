package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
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
 * Vantage's menu (1.3.4-beta.12): one window with a sidebar on the left (the logo, your profile, every page,
 * and Edit layout / Reset layout at the bottom), a top bar (search, settings, Keybinds, you), tabs or the
 * page title under it, then the page. The HUD page adds a config panel fixed on the right. Pages scroll and
 * are clipped to their area; sub-pages (a module's settings) open with a back button.
 */
public class MenuScreen extends VScreen {
    /** Sidebar width, top bar height and the tabs/title row under it. */
    private static final int SIDE_W = 156, TOP_H = 36, HEAD_H = 28, NAV_H = 21;

    private List<Page> pages = sidebarPages();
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

    /** The sidebar in the owner's order, without hidden pages (they show, dimmed, while editing the menu). */
    private static List<Page> sidebarPages() {
        List<Page> all = MenuEdits.sort("sidebar", Pages.main(), Page::title), out = new ArrayList<>();
        for (Page p : all) if (!MenuEdits.gone("page:" + p.title())) out.add(p);
        return out.isEmpty() ? all : out;
    }

    private int builtEdits = Integer.MIN_VALUE;

    /** The owner changed the menu (or a new one came in): new sidebar, page built again. */
    private void editsChanged() {
        builtEdits = MenuEdits.revision();
        pages = sidebarPages();
        if (!pages.contains(root)) root = pages.get(0);
        rebuildRequested = true;
    }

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
        int px = wx + SIDE_W + 16, pw = wx + ww - 16 - px;
        int sideW = query.isBlank() ? p.sideWidth() : 0;
        if (sideW > 0 && pw - sideW - 10 < 240) sideW = 0;   // too narrow: no side panel
        sw = sideW;
        cx = px;
        cw = sideW > 0 ? pw - sideW - 10 : pw;
        cy = wy + TOP_H + HEAD_H + 10;
        ch = wy + wh - 12 - cy;
        sx = cx + cw + 10;
        sy = wy + TOP_H + 8;
        sh = wy + wh - 8 - sy;
    }

    /** The cards on the page that can swap places while editing the menu. */
    private List<MenuEdits.Run> runs = List.of();

    private void rebuild() {
        MenuEdits.scope(true);
        try {
            rebuildNow();
        } finally {
            MenuEdits.scope(false);
        }
    }

    /** The page's name for its card order: its title, and which tab. */
    private String pageKey(Page p) {
        if (!query.isBlank()) return null;
        return p.tabs() != null && stack.isEmpty() ? p.title() + "#" + p.selectedTab() : p.title();
    }

    private void rebuildNow() {
        rebuildRequested = false;
        builtFightsRev = vantage.data.Store.fightsRevision();
        builtEdits = MenuEdits.revision();
        shownPage = shown();
        fitWindow();
        widgets.clear();
        side.clear();
        pressed = null;
        drag = 0;
        MenuEdits.page = pageKey(shownPage);
        Layout l = new Layout(widgets, font, cx, cy + 2, cw - 6);
        shownPage.build(this, l);
        l.end();
        contentH = l.y() - cy;
        runs = MenuEdits.page != null ? MenuEdits.arrange(widgets, MenuEdits.page) : List.of();
        if (!runs.isEmpty()) {
            int bottom = cy;
            for (Widget w : widgets) bottom = Math.max(bottom, w.y + w.h);
            contentH = Math.min(contentH, bottom - cy + Layout.CARD_GAP);
        }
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
        MenuEdits.scope(true);
        try {
            drawEdited(g, mx, my, dt);
        } finally {
            MenuEdits.scope(false);
            MenuEdits.probing(false);
        }
    }

    private void drawEdited(Gfx g, int mx, int my, float dt) {
        MenuEdits.frame(mx, my);
        if (builtEdits != MenuEdits.revision()) editsChanged();
        if (!MenuEdits.editing() && drag != 0) drag = 0;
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
        // edit mode: a box round the text under the mouse
        String hov = MenuEdits.hovered();
        if (hov != null && popover == null && drag == 0) {
            float[] b = MenuEdits.hoveredBox();
            int x1 = (int) Math.floor(b[0]) - 2, y1 = (int) Math.floor(b[1]) - 2, x2 = (int) Math.ceil(b[2]) + 2, y2 = (int) Math.ceil(b[3]) + 2;
            g.outline(x1, y1, x2 - x1, y2 - y1, Theme.accent());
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
        boolean free = popover == null && !profileOpen;
        MenuEdits.probing(free && drag == 0);
        drawSidebar(g, free ? mx : -10000, my);
        drawTopBar(g, free ? mx : -10000, my);
        drawHead(g, free ? mx : -10000, my);

        // page, clipped to its area and scrolled
        int off = (int) Math.round(scroll);
        g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
        g.push();
        g.translate(0, -off);
        boolean inContent = Theme.inside(mx, my, cx - 2, cy, cw + 4, ch) && free;
        MenuEdits.probing(inContent && drag == 0);
        setCtx(g, mx, inContent && drag == 0 ? my + off : -10000, dt);
        for (Widget w : widgets) {
            if (w.y + w.h < cy + off - 2 || w.y > cy + off + ch + 2) continue;
            w.render(ctx);
        }
        MenuEdits.probing(false);
        if (MenuEdits.editing()) drawCardMarks(g, inContent ? mx : -10000, my + off);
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
            MenuEdits.probing(inSidePanel && drag == 0);
            setCtx(g, mx, inSidePanel ? my + soff : -10000, dt);
            for (Widget w : side) w.render(ctx);
            MenuEdits.probing(false);
            if (inSidePanel) for (Widget w : side) if (w.over(ctx)) { String t = w.tooltip(ctx); if (t != null) tip = t; }
            g.pop();
            g.disableScissor();
        }

        MenuEdits.probing(false);
        if (drag != 0 && dragging) drawDrag(g, mx, my);
        if (MenuEdits.editing() && drag == 0 && popover == null && !profileOpen && MenuEdits.hovered() != null) {
            String k2 = MenuEdits.hoveredKey();
            tip = "Right-click to rename" + (MenuEdits.hideable(k2) ? " or hide" : "")
                    + (k2 != null && (k2.startsWith("card:") || k2.startsWith("page:") || k2.startsWith("hud:")) ? ". Drag to move" : "");
        }

        // toast at the bottom of the page
        if (toast != null && System.currentTimeMillis() - toastAt < 5000) {
            String t = Theme.fit(font, toast, cw - 20);
            int tw = Theme.width(font, t) + 16, tx = cx + (cw - tw) / 2, ty = wy + wh - 26;
            Theme.frame(g, tx, ty, tw, 16, Theme.POPUP, Theme.alpha(Theme.WARN, 0x80));
            Theme.text(g, font, t, tx + 8, ty + 4, Theme.WARN);
        }

        if (profileOpen) drawProfileList(g, mx, my);
        if (popover != null) {
            setCtx(g, mx, my, dt);
            popover.render(ctx);
        }
        if (tip == null) tip = chromeTip;
        if (tip != null && popover == null && !profileOpen) drawTooltip(g, tip, mx, my);
    }

    // ------------------------------------------------------------------ sidebar

    private String chromeTip;
    private int[] navY = new int[0];

    private int profileY() { return wy + 40; }

    private int footY() { return wy + wh - 54; }

    private void drawSidebar(Gfx g, int mx, int my) {
        int x = wx + 10, y = wy + 10;
        // brand: the logo, VANTAGE // MODS and the version
        Logo.draw(g, x, y, 20, 1f);
        int bx = x + Logo.widthFor(20) + 6;
        Theme.text(g, font, "VANTAGE", bx, y + 1, Theme.TEXT);
        Theme.small(g, font, versionLabel(), bx, y + 12, Theme.DIM);

        // the profile you're on: click for the list
        int py = profileY(), pw = SIDE_W - 20;
        boolean pHot = Theme.inside(mx, my, x, py, pw, 16) || profileOpen;
        Theme.frame(g, x, py, pw, 16, pHot ? Theme.ROW_HOVER : Theme.CONTROL, pHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.icon(g, Theme.Icon.PEOPLE, x + 5, py + 4, Theme.accentSoft());
        Theme.text(g, font, Theme.fit(font, vantage.config.Profiles.active(), pw - 30), x + 16, py + 4, Theme.TEXT);
        chevron(g, x + pw - 11, py + 7, profileOpen, Theme.LABEL);
        String tip = Theme.inside(mx, my, x, py, pw, 16) ? "Your profile: its own settings and HUD layout. Click to switch" : null;
        g.fill(wx + 8, py + 23, wx + SIDE_W - 8, py + 24, Theme.LINE);

        // every page, in its group
        int ny = py + 29;
        if (navY.length != pages.size()) navY = new int[pages.size()];
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            String group = Pages.groupOf(p);
            boolean starts = group != null && (i == 0 || !group.equals(Pages.groupOf(pages.get(i - 1))));
            if (starts && i > 0) ny += 8;
            if (starts && ny + NAV_H * 2 < footY()) {
                Theme.small(g, font, group, x + 2, ny + 1, Theme.DIM);
                ny += 12;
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
            MenuEdits.key("page:" + p.title());
            Theme.text(g, font, railName(p), x + 17, ny + 5, sel ? 0xFFFFFFFF : hot ? Theme.TEXT : Theme.LABEL);
            MenuEdits.key(null);
            if (MenuEdits.hidden("page:" + p.title())) {
                Theme.box(g, wx + 6, ny, SIDE_W - 12, NAV_H, 0x90000000);
                Theme.small(g, font, "HIDDEN", wx + SIDE_W - 44, ny + 7, Theme.WARN);
            }
            String b = p.badge();
            if (b != null) {
                int bw = Theme.width(font, b) + 8;
                Theme.pill(g, wx + SIDE_W - 10 - bw, ny + 3, bw, 12, sel ? Theme.alpha(Theme.accent(), 0x55) : 0x30FFFFFF);
                Theme.centered(g, font, b, wx + SIDE_W - 10 - bw / 2, ny + 5, sel ? 0xFFFFFFFF : Theme.LABEL);
            }
            ny += NAV_H + 2;
        }

        // Edit layout and Reset layout at the bottom, whatever page is open
        int fy = footY(), bw = SIDE_W - 20;
        Widgets.button(g, font, x, fy, bw, 18, "Edit layout", Theme.Icon.MOVE, true, Theme.inside(mx, my, x, fy, bw, 18), true);
        Widgets.button(g, font, x, fy + 22, bw, 18, "Reset layout", Theme.Icon.RESET, false, Theme.inside(mx, my, x, fy + 22, bw, 18), true);
        if (Theme.inside(mx, my, x, fy + 22, bw, 18)) tip = "Put every HUD element back in its starting place";
        chromeTip = tip;
    }

    /** A small arrow, 5 wide and 3 tall, pointing down (or up when open). */
    private static void chevron(Gfx g, int x, int y, boolean up, int color) {
        for (int i = 0; i < 3; i++) {
            int row = up ? 2 - i : i;
            g.fill(x + i, y + row, x + 5 - i, y + row + 1, color);
        }
    }

    /** The name in the sidebar: the page title, shortened where it's long. */
    private static String railName(Page p) {
        String t = p.title();
        return switch (t) {
            case "Replay Settings" -> "Replays";
            default -> t;
        };
    }

    private boolean profileOpen;

    /** The profiles, then "New profile" and "Manage profiles", under the profile box. */
    private List<String> profileItems() {
        List<String> items = new ArrayList<>(vantage.config.Profiles.list());
        items.add("+ New profile");
        items.add("Manage profiles");
        return items;
    }

    private void drawProfileList(Gfx g, int mx, int my) {
        List<String> items = profileItems();
        int rowH = 14, x = wx + 10, w = SIDE_W - 20, h = items.size() * rowH + 6, y = profileY() + 18;
        Theme.frame(g, x, y, w, h, Theme.POPUP, Theme.BORDER_HOT);
        String cur = vantage.config.Profiles.active();
        for (int i = 0; i < items.size(); i++) {
            int ry = y + 3 + i * rowH;
            boolean hot = Theme.inside(mx, my, x + 2, ry, w - 4, rowH), extra = i >= items.size() - 2;
            if (hot) Theme.box(g, x + 2, ry, w - 4, rowH, Theme.ROW_HOVER);
            String it = items.get(i);
            if (it.equals(cur) && !extra) g.fill(x + 3, ry + 3, x + 4, ry + rowH - 3, Theme.accent());
            Theme.text(g, font, Theme.fit(font, it, w - 14), x + 8, ry + 3, extra ? Theme.LABEL : it.equals(cur) ? Theme.accentSoft() : Theme.TEXT);
        }
    }

    private int profileAt(double mx, double my) {
        List<String> items = profileItems();
        int rowH = 14, x = wx + 10, w = SIDE_W - 20, y = profileY() + 18;
        for (int i = 0; i < items.size(); i++) if (Theme.inside(mx, my, x + 2, y + 3 + i * rowH, w - 4, rowH)) return i;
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

    private int cardW() { return Math.max(70, Math.min(130, Theme.width(font, You.name()) + 26)); }

    private int cardX() { return closeX() - 6 - cardW(); }

    private int keysW() { return Theme.width(font, "Keybinds") + 22; }

    private int keysX() { return cardX() - 8 - keysW(); }

    private int cogX() { return keysX() - 4 - BAR_H; }

    private int searchX() { return wx + SIDE_W + 16; }

    private int editX() { return cogX() - 4 - BAR_H; }

    private int searchW() { return Math.max(90, Math.min(260, (MenuEdits.allowed() ? editX() : cogX()) - 10 - searchX())); }

    // ------------------------------------------------------------------ editing the menu (owner, Mod Mode)

    private static final String[] TOOLS = {"Save for everyone", "Undo", "Reset all", "Done"};
    private final int[] toolX = new int[TOOLS.length], toolW = new int[TOOLS.length];
    private boolean confirmDone;

    private void layoutTools() {
        int x = searchX();
        for (int i = 0; i < TOOLS.length; i++) {
            toolW[i] = Theme.width(font, TOOLS[i]) + 14;
            toolX[i] = x;
            x += toolW[i] + 4;
        }
    }

    private void drawTools(Gfx g, int mx, int my) {
        layoutTools();
        int y = barY();
        boolean dirty = MenuEdits.dirty(), saving = MenuEdits.saving();
        boolean[] on = {dirty && !saving, dirty && !saving, !saving, !saving};
        for (int i = 0; i < TOOLS.length; i++) {
            boolean hot = Theme.inside(mx, my, toolX[i], y, toolW[i], BAR_H);
            Widgets.button(g, font, toolX[i], y, toolW[i], BAR_H, TOOLS[i], null, i == 0, hot, on[i]);
        }
        int end = toolX[TOOLS.length - 1] + toolW[TOOLS.length - 1] + 8;
        if (end + 40 < editX()) Theme.small(g, font, saving ? "SAVING..." : dirty ? "EDITING · NOT SAVED" : "EDITING", end, y + 6,
                dirty ? Theme.WARN : Theme.accentSoft());
        if (Theme.inside(mx, my, toolX[0], y, toolW[0], BAR_H)) chromeTip = "Commit your menu edits to client.json: every Vantage player gets them";
        else if (Theme.inside(mx, my, toolX[1], y, toolW[1], BAR_H)) chromeTip = "Throw away what you haven't saved";
        else if (Theme.inside(mx, my, toolX[2], y, toolW[2], BAR_H)) chromeTip = "Clear every edit: the menu as it ships. Save to give it to everyone";
        else if (Theme.inside(mx, my, toolX[3], y, toolW[3], BAR_H)) chromeTip = "Stop editing the menu";
    }

    private boolean clickTools(double mx, double my) {
        layoutTools();
        int y = barY();
        for (int i = 0; i < TOOLS.length; i++) {
            if (!Theme.inside(mx, my, toolX[i], y, toolW[i], BAR_H)) continue;
            boolean dirty = MenuEdits.dirty();
            if (MenuEdits.saving()) return true;
            switch (i) {
                case 0 -> { if (dirty) { Widget.clickSound(); MenuEdits.save(); } }
                case 1 -> { if (dirty) { Widget.clickSound(); MenuEdits.undo(); toast("Back to the menu everyone has."); } }
                case 2 -> { Widget.clickSound(); MenuEdits.resetAll(); toast("Every edit cleared. Save for everyone to give them the menu as it ships."); }
                default -> {
                    Widget.clickSound();
                    if (dirty && !confirmDone) {
                        confirmDone = true;
                        toast("Your edits aren't saved. Press Done again to throw them away.");
                        return true;
                    }
                    MenuEdits.stop();
                }
            }
            if (i != 3) confirmDone = false;
            return true;
        }
        return false;
    }

    /** While editing: titled cards show they can be dragged; hidden ones are dimmed. Page space. */
    private void drawCardMarks(Gfx g, int mx, int myPage) {
        int off = (int) Math.round(scroll);
        g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
        g.push();
        g.translate(0, -off);
        for (MenuEdits.Run r : runs) {
            for (MenuEdits.Card c : r.cards) {
                if (c.title == null) continue;
                Widgets.CardBg b = c.bg;
                if (MenuEdits.hidden(c.key(MenuEdits.page))) {
                    Theme.box(g, b.x, b.y, b.w, b.h, 0x90000000);
                    Theme.small(g, font, "HIDDEN", b.x + b.w - 34, b.y + 7, Theme.WARN);
                }
                Widget h = heading(c);
                if (h != null && Theme.inside(mx, myPage, h.x, h.y, h.w, h.h)) g.outline(b.x, b.y, b.w, b.h, Theme.alpha(Theme.accent(), 0xA0));
            }
        }
        g.pop();
        g.disableScissor();
    }

    private static Widget heading(MenuEdits.Card c) {
        for (Widget m : c.members) if (m instanceof Widgets.Heading) return m;
        return null;
    }

    // dragging: 1 a sidebar page, 2 a card, 3 a HUD tile
    private int drag;
    private boolean dragging;
    private double dragX0, dragY0;
    private int dragIndex;
    private MenuEdits.Run dragRun;
    private Widget dragWidget;
    private String dragLabel;

    private boolean startDrag(double mx, double my) {
        for (int i = 0; i < Math.min(pages.size(), navY.length); i++) {
            if (Theme.inside(mx, my, wx + 6, navY[i], SIDE_W - 12, NAV_H)) {
                beginDrag(1, mx, my);
                dragIndex = i;
                dragLabel = MenuEdits.t(railName(pages.get(i)));
                return true;
            }
        }
        if (!Theme.inside(mx, my, cx - 2, cy, cw + 4, ch)) return false;
        double py = my + Math.round(scroll);
        for (MenuEdits.Run r : runs) {
            for (int i = 0; i < r.cards.size(); i++) {
                MenuEdits.Card c = r.cards.get(i);
                Widget h = c.title != null ? heading(c) : null;
                if (h != null && Theme.inside(mx, py, h.x, h.y, h.w, h.h)) {
                    beginDrag(2, mx, my);
                    dragRun = r;
                    dragIndex = i;
                    dragLabel = MenuEdits.t(c.title);
                    return true;
                }
            }
        }
        for (Widget w : widgets) {
            if (w instanceof Movable mv && Theme.inside(mx, py, w.x, w.y, w.w, w.h)) {
                beginDrag(3, mx, my);
                dragWidget = w;
                dragLabel = MenuEdits.t(mv.moveKey());
                return true;
            }
        }
        return false;
    }

    private void beginDrag(int kind, double mx, double my) {
        drag = kind;
        dragging = false;
        dragX0 = mx;
        dragY0 = my;
        confirmDone = false;
    }

    /** What the right-clicked text belongs to: what it was drawn with, else the setting row under the mouse. */
    private String editKeyAt(double mx, double my) {
        String k = MenuEdits.hoveredKey();
        if (k != null) return k;
        List<Widget> list = sw > 0 && Theme.inside(mx, my, sx, sy, sw, sh) ? side : widgets;
        double py = my + Math.round(list == side ? sideScroll : scroll);
        for (Widget w : list) if (w instanceof Widgets.LabelRow r && r.editKey != null && Theme.inside(mx, py, w.x, w.y, w.w, w.h)) return r.editKey;
        return null;
    }

    /** Where a dragged sidebar page or card would go: the index among the others. */
    private int dropIndex(int[] tops, int[] heights, int from, double y) {
        int j = 0;
        for (int i = 0; i < tops.length; i++) if (i != from && tops[i] + heights[i] / 2.0 < y) j++;
        return j;
    }

    private int[] navHeights() {
        int[] h = new int[Math.min(pages.size(), navY.length)];
        java.util.Arrays.fill(h, NAV_H);
        return h;
    }

    private int[][] runBoxes(MenuEdits.Run r) {
        int[] t = new int[r.cards.size()], h = new int[r.cards.size()];
        for (int i = 0; i < t.length; i++) { t[i] = r.cards.get(i).bg.y; h[i] = r.cards.get(i).bg.h; }
        return new int[][]{t, h};
    }

    private Widget tileAt(double mx, double py) {
        for (Widget w : widgets)
            if (w != dragWidget && w instanceof Movable mv && ((Movable) dragWidget).moveGroup().equals(mv.moveGroup())
                    && Theme.inside(mx, py, w.x, w.y, w.w, w.h)) return w;
        return null;
    }

    private void drawDrag(Gfx g, int mx, int my) {
        int off = (int) Math.round(scroll);
        int lineColor = Theme.accent();
        if (drag == 1) {
            int n = Math.min(pages.size(), navY.length);
            int[] tops = java.util.Arrays.copyOf(navY, n);
            int j = dropIndex(tops, navHeights(), dragIndex, my);
            List<Integer> others = new ArrayList<>();
            for (int i = 0; i < n; i++) if (i != dragIndex) others.add(i);
            int ly = others.isEmpty() ? navY[0] : j < others.size() ? navY[others.get(j)] - 1 : navY[others.get(others.size() - 1)] + NAV_H + 1;
            g.fill(wx + 6, ly - 1, wx + SIDE_W - 6, ly + 1, lineColor);
        } else if (drag == 2 && dragRun != null) {
            int[][] b = runBoxes(dragRun);
            int j = dropIndex(b[0], b[1], dragIndex, my + off);
            List<Integer> others = new ArrayList<>();
            for (int i = 0; i < b[0].length; i++) if (i != dragIndex) others.add(i);
            Widgets.CardBg first = dragRun.cards.get(0).bg;
            int ly = others.isEmpty() ? first.y : j < others.size() ? b[0][others.get(j)] - Layout.CARD_GAP / 2
                    : b[0][others.get(others.size() - 1)] + b[1][others.get(others.size() - 1)] + Layout.CARD_GAP / 2;
            ly -= off;
            if (ly >= cy && ly <= cy + ch) g.fill(first.x, ly - 1, first.x + first.w, ly + 1, lineColor);
        } else if (drag == 3 && dragWidget != null) {
            Widget t = tileAt(mx, my + off);
            if (t != null && t.y - off >= cy - t.h && t.y - off <= cy + ch) {
                g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
                g.outline(t.x - 2, t.y - off - 2, t.w + 4, t.h + 4, lineColor);
                g.disableScissor();
            }
        }
        if (dragLabel != null) {
            String l = Theme.fit(font, dragLabel, 140);
            int w = Theme.width(font, l) + 12;
            Theme.frame(g, mx + 8, my - 7, w, 14, Theme.POPUP, Theme.alpha(lineColor, 0xC0));
            Theme.text(g, font, l, mx + 14, my - 4, Theme.TEXT);
        }
    }

    /** The mouse came up after pressing a page, card or tile while editing: drop it, or do the plain click. */
    private void endDrag(double mx, double my) {
        int kind = drag;
        drag = 0;
        if (!dragging) {
            if (kind == 1 && dragIndex < pages.size()) {
                Page p = pages.get(dragIndex);
                if (p != root || !stack.isEmpty() || !query.isBlank()) { Widget.clickSound(); open(p); }
            } else if (kind == 3 && dragWidget != null) {
                pageCtx(mx, my);
                if (dragWidget.click(ctx, 0)) { pressed = null; }
            }
            dragWidget = null;
            return;
        }
        dragging = false;
        double off = Math.round(scroll);
        if (kind == 1) {
            int n = Math.min(pages.size(), navY.length);
            int j = dropIndex(java.util.Arrays.copyOf(navY, n), navHeights(), dragIndex, my);
            List<Page> order = new ArrayList<>(pages.subList(0, n));
            Page moved = order.remove(dragIndex);
            order.add(Math.min(j, order.size()), moved);
            // hidden pages aren't in the list unless editing, which this is: the order covers them all
            List<String> keys = new ArrayList<>();
            for (Page p : order) keys.add(p.title());
            MenuEdits.reorder("sidebar", keys);
        } else if (kind == 2 && dragRun != null) {
            int[][] b = runBoxes(dragRun);
            int j = dropIndex(b[0], b[1], dragIndex, my + off);
            List<MenuEdits.Card> order = new ArrayList<>(dragRun.cards);
            MenuEdits.Card moved = order.remove(dragIndex);
            order.add(Math.min(j, order.size()), moved);
            List<String> keys = new ArrayList<>();
            for (MenuEdits.Card c : order) if (c.title != null) keys.add(c.title);
            MenuEdits.reorder("cards:" + MenuEdits.page, keys);
        } else if (kind == 3 && dragWidget != null) {
            Widget t = tileAt(mx, my + off);
            if (t != null) {
                String group = ((Movable) dragWidget).moveGroup();
                List<String> keys = new ArrayList<>();
                for (Widget w : widgets) if (w instanceof Movable mv && mv.moveGroup().equals(group)) keys.add(mv.moveKey());
                String from = ((Movable) dragWidget).moveKey(), to = ((Movable) t).moveKey();
                int fi = keys.indexOf(from), ti = keys.indexOf(to);
                keys.remove(fi);
                keys.add(ti, from);
                MenuEdits.reorder(group, keys);
            }
        }
        dragWidget = null;
        dragRun = null;
    }

    private void drawTopBar(Gfx g, int mx, int my) {
        int y = barY();
        search.x = searchX();
        search.y = y;
        search.w = searchW();
        search.h = BAR_H;
        setCtx(g, mx, my, 0);
        if (MenuEdits.editing()) {
            MenuEdits.probing(false);
            drawTools(g, mx, my);
            MenuEdits.probing(popover == null && !profileOpen && drag == 0);
        } else {
            search.render(ctx);
        }
        if (MenuEdits.allowed() && !MenuEdits.editing()) {
            boolean eHot = Theme.inside(mx, my, editX(), y, BAR_H, BAR_H);
            Theme.frame(g, editX(), y, BAR_H, BAR_H, eHot ? Theme.ROW_HOVER : Theme.alpha(Theme.accent(), 0x30), eHot ? Theme.BORDER_HOT : Theme.alpha(Theme.accent(), 0x90));
            Theme.icon(g, Theme.Icon.BRUSH, editX() + 5, y + 5, eHot ? Theme.TEXT : Theme.accentSoft());
            if (eHot) chromeTip = "Edit the menu for every Vantage player: rename, move and hide things";
        }

        // settings cog, Keybinds and Reset HUD
        boolean cogHot = Theme.inside(mx, my, cogX(), y, BAR_H, BAR_H);
        Theme.frame(g, cogX(), y, BAR_H, BAR_H, cogHot ? Theme.ROW_HOVER : Theme.ROW, cogHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.icon(g, Theme.Icon.GEAR, cogX() + 5, y + 5, cogHot ? Theme.accentSoft() : Theme.LABEL);
        if (cogHot) chromeTip = "Settings";
        Widgets.button(g, font, keysX(), y, keysW(), BAR_H, "Keybinds", Theme.Icon.KEYS, false, Theme.inside(mx, my, keysX(), y, keysW(), BAR_H), true);

        // you: your face and name
        int px = cardX(), pw = cardW();
        Theme.frame(g, px, y, pw, BAR_H, Theme.ROW, Theme.BORDER);
        You.face(g, font, px + 3, y + 3, 12);
        Theme.text(g, font, Theme.fit(font, You.name(), pw - 24), px + 19, y + 5, Theme.TEXT);

        // close
        int clx = closeX();
        boolean xHot = Theme.inside(mx, my, clx, y, BAR_H, BAR_H);
        Theme.frame(g, clx, y, BAR_H, BAR_H, xHot ? Theme.BAD : Theme.ROW, xHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.centered(g, font, "×", clx + BAR_H / 2, y + 5, Theme.TEXT);
    }

    // ------------------------------------------------------------------ tabs or the page title

    private int[] tabX = new int[0], tabW = new int[0];

    private int headY() { return wy + TOP_H + 6; }

    private void drawHead(Gfx g, int mx, int my) {
        Page p = shownPage != null ? shownPage : current();
        int y = headY(), x = cx, right = sw > 0 ? cx + cw : wx + ww - 16;
        List<String> tabs = query.isBlank() && stack.isEmpty() ? p.tabs() : null;
        if (tabs != null) {
            if (tabX.length != tabs.size()) { tabX = new int[tabs.size()]; tabW = new int[tabs.size()]; }
            for (int i = 0; i < tabs.size(); i++) {
                String t = MenuEdits.upper(tabs.get(i));
                int w = Theme.width(font, t) + 16;
                tabX[i] = x;
                tabW[i] = w;
                boolean sel = p.selectedTab() == i, hot = Theme.inside(mx, my, x, y, w, HEAD_H - 4);
                if (hot && !sel) Theme.box(g, x, y, w, HEAD_H - 4, Theme.ROW_HOVER);
                Theme.text(g, font, t, x + 8, y + 8, sel ? 0xFFFFFFFF : hot ? Theme.TEXT : Theme.LABEL);
                if (sel) Theme.pill(g, x + 4, y + HEAD_H - 6, w - 8, 2, Theme.accent());
                x += w + 6;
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
            String title = MenuEdits.upper(p.title());
            Theme.text(g, font, title, x, ty, Theme.TEXT);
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
        MenuEdits.scope(true);
        try {
            return onClickNow(evX, evY, evB);
        } finally {
            MenuEdits.scope(false);
        }
    }

    private boolean onClickNow(double evX, double evY, int evB) {
        double mx = evX / k, my = evY / k;
        int button = evB;
        if (popover != null) {
            setCtx(null, (int) mx, (int) my, 0);
            if (popover.over(ctx)) popoverPressed = popover.click(ctx, button);
            else popover = null;
            return true;
        }
        if (profileOpen) {
            profileOpen = false;
            int i = profileAt(mx, my);
            List<String> items = profileItems();
            if (i >= 0) {
                Widget.clickSound();
                if (i == items.size() - 1) open(Pages.SETTINGS.at(0));
                else if (i == items.size() - 2) {
                    String n = vantage.config.Profiles.create("Profile");
                    toast("Made " + n + " from your current settings.");
                    open(Pages.SETTINGS.at(0));
                } else if (!items.get(i).equals(vantage.config.Profiles.active()) && vantage.config.Profiles.use(items.get(i))) {
                    toast("Switched to " + items.get(i) + ".");
                    rebuild();
                }
            }
            return true;
        }
        if (MenuEdits.editing()) {
            if (button == 1) {
                String hov = MenuEdits.hovered();
                if (hov != null) {
                    Widgets.TextBox.focused = null;
                    openPopover(new RenamePopover(hov, editKeyAt(mx, my), (int) mx + 4, (int) my + 4, MenuEdits.hoveredHud(), null));
                    return true;
                }
            }
            if (button == 0 && clickTools(mx, my)) return true;
            if (button == 0 && startDrag(mx, my)) return true;
        } else if (button == 0 && MenuEdits.allowed() && Theme.inside(mx, my, editX(), barY(), BAR_H, BAR_H)) {
            Widget.clickSound();
            query = "";
            MenuEdits.start();
            toast("Editing the menu. Right-click any text to rename it, drag pages, cards and HUD tiles to move them.");
            return true;
        }
        if (button == 0) {
            int y = barY();
            if (Theme.inside(mx, my, closeX(), y, BAR_H, BAR_H)) { onClose(); return true; }
            if (!MenuEdits.editing() && Theme.inside(mx, my, search.x, search.y, search.w, search.h)) {
                setCtx(null, (int) mx, (int) my, 0);
                search.click(ctx, button);
                return true;
            }
            if (Theme.inside(mx, my, cogX(), y, BAR_H, BAR_H)) { Widget.clickSound(); open(Pages.SETTINGS.at(vantage.ui.pages.SettingsPage.LOOK)); return true; }
            if (Theme.inside(mx, my, keysX(), y, keysW(), BAR_H)) {
                Widget.clickSound();
                Mc.setScreen(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, Minecraft.getInstance().options));
                return true;
            }
            if (Theme.inside(mx, my, wx + 10, profileY(), SIDE_W - 20, 16)) { Widget.clickSound(); profileOpen = true; return true; }
            if (Theme.inside(mx, my, wx + 10, footY(), SIDE_W - 20, 18)) {
                Widget.clickSound();
                Mc.setScreen(new vantage.hud.HudEditorScreen(this));
                return true;
            }
            if (Theme.inside(mx, my, wx + 10, footY() + 22, SIDE_W - 20, 18)) {
                Widget.clickSound();
                vantage.hud.Hud.resetAllLayouts();
                toast("Every HUD element is back in its starting place.");
                return true;
            }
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
        if (drag != 0) {
            if (!dragging && Math.hypot(evX / k - dragX0, evY / k - dragY0) > 3) dragging = true;
            return true;
        }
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
        if (drag != 0) {
            MenuEdits.scope(true);
            try {
                endDrag(evX / k, evY / k);
            } finally {
                MenuEdits.scope(false);
            }
            return true;
        }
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
        if (popover != null || profileOpen) return true;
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
        if (popover != null && popover.key(ctx, key)) return true;
        // a focused text box takes the key first (Backspace, Esc to stop typing, and letters that are keybinds)
        if (search.key(ctx, key)) { if (rebuildRequested) rebuild(); return true; }
        for (Widget w : widgets) if (w.key(ctx, key)) { if (rebuildRequested) rebuild(); return true; }
        if (key == 256) { // Esc: close a popover or the gamemode list, then clear the search, then go back, then close
            if (profileOpen) { profileOpen = false; return true; }
            if (popover != null) { popover = null; return true; }
            if (!query.isBlank()) { query = ""; scroll = scrollTarget = 0; rebuild(); return true; }
            if (!stack.isEmpty()) { back(); return true; }
        }
        return false;
    }

    @Override
    protected boolean onChar(int codepoint) {
        if (popover != null && popover.typed(ctx, codepoint)) return true;
        if (search.typed(ctx, codepoint)) { if (rebuildRequested) rebuild(); return true; }
        for (Widget w : widgets) if (w.typed(ctx, codepoint)) { if (rebuildRequested) rebuild(); return true; }
        return false;
    }

    public static void openMenu() {
        Mc.setScreen(new MenuScreen());
    }
}
