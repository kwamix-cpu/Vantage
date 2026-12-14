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
 * Vantage's menu (1.3.4-beta.10): a header with the name, search and you; under it a rail of every page
 * as an icon tab; then the open page; and a slim footer with the HUD layout buttons. Pages scroll and
 * are clipped to their area; sub-pages (a module's settings) open with a back button.
 */
public class MenuScreen extends VScreen {
    /** Header bar, then GAP, then the page rail, then GAP, then the page panel; FOOT_H is the footer under it. */
    private static final int TOP_H = 30, GAP = 4, RAIL_Y = TOP_H + GAP, RAIL_H = 36, PANEL_Y = RAIL_Y + RAIL_H + GAP,
            HEAD_H = PANEL_Y + 28, FOOT_H = 26;
    /** The header's controls: search box, player card, connection pill and close button, all this tall. */
    private static final int BAR_Y = 5, BAR_H = 20;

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

    /** What's typed in the search box. While it isn't empty, the page shows every matching setting instead. */
    private String query = "";
    private final Widgets.TextBox search = new Widgets.TextBox("menu.search", "Search settings...", () -> query, q -> {
        query = q;
        scroll = scrollTarget = 0;
        requestRebuild();
    });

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
        wh = Math.min(p.preferredHeight() + 40, vh - 12);
        wx = (vw - ww) / 2;
        wy = (vh - wh) / 2;
        cx = wx + 10;
        cw = ww - 20;
        cy = wy + HEAD_H;
        ch = wh - HEAD_H - FOOT_H - 4;
    }

    private void rebuild() {
        rebuildRequested = false;
        builtFightsRev = vantage.data.Store.fightsRevision();
        fitWindow();
        widgets.clear();
        pressed = null;
        Layout l = new Layout(widgets, font, cx, cy + 2, cw - 6);
        shownPage = shown();
        shownPage.build(this, l);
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

        // four stacked panels: header, page rail, page, footer
        panel(g, wx, wy, ww, TOP_H, Theme.SIDEBAR);
        panel(g, wx, wy + RAIL_Y, ww, RAIL_H, Theme.SIDEBAR);
        panel(g, wx, wy + PANEL_Y, ww, wh - PANEL_Y - FOOT_H, Theme.BG);
        panel(g, wx, wy + wh - FOOT_H + GAP, ww, FOOT_H - GAP, Theme.SIDEBAR);
        drawRail(g, mx, my);
        drawHeader(g, mx, my);
        drawFooter(g, mx, my);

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

        // popover and tooltip on top
        if (popover != null) {
            setCtx(g, mx, my, dt);
            popover.render(ctx);
        }
        if (tip == null) tip = railTip;
        if (tip != null && popover == null) drawTooltip(g, tip, mx, my);
    }

    /** One of the menu's panels: dark navy with a soft shadow, a faint blue-grey border and a light top edge. */
    private static void panel(Gfx g, int x, int y, int w, int h, int fill) {
        Theme.glass(g, x, y, w, h, fill);
        Theme.frame(g, x, y, w, h, 0, PANEL_BORDER);
    }

    /** The panels' border: the replay viewer's blue-grey. */
    private static final int PANEL_BORDER = 0x2E9FB8D0;

    // ------------------------------------------------------------------ page rail

    /** Each page's tab on the rail: x and width, worked out for the window's width. */
    private int[] railX = new int[0], railW = new int[0];
    private boolean railIcons;   // too narrow for labels: icons only, the name as a tooltip

    private void layoutRail() {
        int n = pages.size(), groups = 0;
        for (Page p : pages) if (Pages.groupLabel(p) != null) groups++;
        int sep = 9, avail = ww - 12 - Math.max(0, groups - 1) * sep;
        int need = 0;
        for (Page p : pages) need += Theme.width(font, railName(p)) + 16;
        railIcons = need > avail;
        if (railX.length != n) { railX = new int[n]; railW = new int[n]; }
        // tabs share the room by their label's width, so short names aren't padded out to the longest
        float k2 = railIcons ? 1 : avail / (float) need;
        int x = wx + 6;
        for (int i = 0; i < n; i++) {
            Page p = pages.get(i);
            if (i > 0 && Pages.groupLabel(p) != null) x += sep;
            int w = railIcons ? Math.max(18, avail / n) : Math.round((Theme.width(font, railName(p)) + 16) * k2);
            railX[i] = x;
            railW[i] = w;
            x += w;
        }
    }

    /** The name on a page's tab: the page title, shortened where it's long. */
    private static String railName(Page p) {
        String t = p.title();
        return switch (t) {
            case "Replay Settings" -> "Replays";
            case "Tier Ranking" -> "Ranking";
            case "Appearance" -> "Look";
            default -> t;
        };
    }

    private void drawRail(Gfx g, int mx, int my) {
        layoutRail();
        int y = wy + RAIL_Y + 3, h = RAIL_H - 6;
        String tip = null;
        for (int i = 0; i < pages.size(); i++) {
            Page p = pages.get(i);
            int x = railX[i], w = railW[i];
            if (i > 0 && Pages.groupLabel(p) != null) g.fill(x - 5, y + 6, x - 4, y + h - 6, Theme.LINE);
            boolean sel = p == root, hot = Theme.inside(mx, my, x, y, w, h) && popover == null;
            if (sel) {
                // the open page: a soft accent glow rising from a bright bar along the bottom
                Theme.box(g, x + 1, y + 1, w - 2, h - 2, Theme.alpha(Theme.accent(), 0x1C));
                g.fillGradient(x + 3, y + h / 2, x + w - 3, y + h - 2, Theme.alpha(Theme.accent(), 0x00), Theme.alpha(Theme.accent(), 0x38));
                Theme.pill(g, x + 6, y + h - 2, w - 12, 2, Theme.accent());
            } else if (hot) {
                Theme.box(g, x + 1, y + 1, w - 2, h - 2, Theme.ROW_HOVER);
            }
            int ic = sel ? Theme.accentSoft() : hot ? Theme.TEXT : Theme.DIM;
            if (railIcons) {
                Theme.icon(g, p.icon(), x + w / 2 - 4, y + h / 2 - 5, ic);
                if (hot) tip = p.title();
            } else {
                Theme.icon(g, p.icon(), x + w / 2 - 4, y + 3, ic);
                String name = railName(p);
                Theme.centered(g, font, name, x + w / 2, y + 15, sel ? 0xFFFFFFFF : hot ? Theme.TEXT : Theme.LABEL);
            }
        }
        if (tip != null) railTip = tip;
        else railTip = null;
    }

    private String railTip;

    // ------------------------------------------------------------------ footer

    private int editX() { return wx + 6; }

    private int resetX() { return wx + 6 + 86; }

    private int footY() { return wy + wh - FOOT_H + GAP + 3; }

    private void drawFooter(Gfx g, int mx, int my) {
        // HUD layout: always one click away, whatever page is open
        int fy = footY();
        Widgets.button(g, font, editX(), fy, 82, 16, "Edit layout", Theme.Icon.MOVE, true,
                Theme.inside(mx, my, editX(), fy, 82, 16), true);
        Widgets.button(g, font, resetX(), fy, 82, 16, "Reset layout", Theme.Icon.RESET, false,
                Theme.inside(mx, my, resetX(), fy, 82, 16), true);
        String hint = "by KwamiX \u00b7 Insert or /vantage";
        Theme.small(g, font, hint, wx + ww - 10 - Math.round(Theme.width(font, hint) * Theme.smallScale(g)), fy + 5, Theme.DIM);
        if (toast != null && System.currentTimeMillis() - toastAt < 5000) {
            int tx = resetX() + 92;
            String t = Theme.fit(font, toast, wx + ww - 150 - tx);
            Theme.text(g, font, t, tx, fy + 4, Theme.WARN);
        }
    }

    private static String playerName() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player != null) return mc.player.getName().getString();
            return mc.getUser().getName();
        } catch (Throwable t) {
            return "";
        }
    }

    /** "v1.3.3-beta.20", without the Minecraft version the jar's version carries after the +. */
    private static String versionLabel() {
        String v = vantage.Vantage.VERSION;
        int plus = v.indexOf('+');
        return "v" + (plus > 0 ? v.substring(0, plus) : v);
    }

    // the top bar, right to left: close button, connection pill, player card; the search box on the left
    private int closeX() { return wx + ww - 10 - BAR_H; }

    private int searchX() { return wx + 130; }

    private int searchW() { return Math.min(200, Math.max(100, ww / 4)); }

    /** Ping and frame rate, re-read a few times a second rather than every frame. */
    private String statLine = "", statusText = "";
    private int statusColor;
    private long statAt;

    private void refreshStats() {
        long now = System.currentTimeMillis();
        if (now - statAt < 250 && !statLine.isEmpty()) return;
        statAt = now;
        Minecraft mc = Minecraft.getInstance();
        int ping = -1;
        try {
            if (mc.player != null && mc.getConnection() != null) {
                var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                if (info != null) ping = info.getLatency();
            }
        } catch (Throwable ignored) {
        }
        int fps = Mc.fps();
        boolean local = mc.hasSingleplayerServer();
        statLine = (local || ping < 0 ? "local" : ping + " ms") + " \u00b7 " + fps + " FPS";
        if (mc.level == null) {
            statusText = "Not in a world";
            statusColor = Theme.DIM;
        } else if (local) {
            statusText = "Singleplayer";
            statusColor = Theme.GOOD;
        } else {
            String q = ping < 0 ? "" : ping < 80 ? " \u00b7 Stable" : ping < 150 ? " \u00b7 Fair" : " \u00b7 Laggy";
            statusText = "Connected" + q;
            statusColor = ping < 0 || ping < 80 ? Theme.GOOD : ping < 150 ? Theme.WARN : Theme.BAD;
        }
    }

    private void drawHeader(Gfx g, int mx, int my) {
        refreshStats();
        int y = wy + BAR_Y;

        // close
        int clx = closeX();
        boolean xHot = Theme.inside(mx, my, clx, y, BAR_H, BAR_H);
        Theme.card(g, clx, y, BAR_H, BAR_H, xHot ? Theme.BAD : Theme.ROW, xHot);
        Theme.centered(g, font, "\u00d7", clx + BAR_H / 2, y + 6, Theme.TEXT);

        // connection: a tinted pill with a status dot
        int sw = Theme.width(font, statusText) + 20, sx = clx - 6 - sw;
        Theme.pill(g, sx, y, sw, BAR_H, Theme.alpha(statusColor, 0x55));
        Theme.pill(g, sx + 1, y + 1, sw - 2, BAR_H - 2, Theme.mix(0xFF0F1620, statusColor, 0.14f));
        Theme.statusDot(g, sx + 8, y + BAR_H / 2, statusColor);
        Theme.text(g, font, statusText, sx + 14, y + 6, Theme.mix(statusColor, 0xFFFFFFFF, 0.35f));

        // you: a letter badge, your name, ping and FPS
        String name = playerName();
        if (name.isEmpty()) name = "Player";
        int nw = Math.max(Theme.width(font, name), Math.round(Theme.width(font, statLine) * 0.75f));
        int pw = nw + 30, px = sx - 6 - pw;
        if (px > searchX() + searchW() + 8) {
            Theme.card(g, px, y - 2, pw, BAR_H + 4, Theme.ROW, false);
            Theme.gradientBox(g, px + 4, y + 2, 16, 16, Theme.mix(Theme.accent(), 0xFF0F1620, 0.25f), Theme.mix(Theme.accent2(), 0xFF0F1620, 0.25f));
            Theme.centered(g, font, name.substring(0, 1).toUpperCase(), px + 12, y + 6, 0xFFFFFFFF);
            Theme.text(g, font, name, px + 24, y, Theme.TEXT);
            Theme.small(g, font, statLine, px + 24, y + 11, Theme.DIM);
        }

        // brand: the logo and the name, the version under it
        Logo.draw(g, wx + 9, y + 1, 18, 1f);
        int bx = wx + 9 + Logo.widthFor(18) + 6;
        Theme.text(g, font, "VANTAGE", bx, y + 1, Theme.TEXT);
        Theme.small(g, font, versionLabel(), bx, y + 12, Theme.accentSoft());

        // search
        search.x = searchX();
        search.y = y;
        search.w = searchW();
        search.h = BAR_H;
        setCtx(g, mx, popover == null ? my : -10000, 0);
        search.render(ctx);

        // the page's title in capitals at the top of its panel, like the replay viewer's panels, and its hint after it
        Page p = shownPage != null ? shownPage : current();
        int ty = wy + PANEL_Y + 10, x = cx;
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
            Theme.text(g, font, Theme.fit(font, sub, cx + cw - sx0), sx0 + 1, ty, Theme.DIM);
        }
        g.fill(cx, wy + HEAD_H - 5, cx + cw, wy + HEAD_H - 4, Theme.LINE);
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
            if (Theme.inside(mx, my, closeX(), wy + BAR_Y, BAR_H, BAR_H)) { onClose(); return true; }
            if (!stack.isEmpty() && query.isBlank() && Theme.inside(mx, my, cx, wy + PANEL_Y + 6, 18, 18)) { Widget.clickSound(); back(); return true; }
            if (Theme.inside(mx, my, search.x, search.y, search.w, search.h)) {
                setCtx(null, (int) mx, (int) my, 0);
                search.click(ctx, button);
                return true;
            }
            if (Theme.inside(mx, my, editX(), footY(), 82, 16)) {
                Widget.clickSound();
                Mc.setScreen(new vantage.hud.HudEditorScreen(this));
                return true;
            }
            if (Theme.inside(mx, my, resetX(), footY(), 82, 16)) {
                Widget.clickSound();
                vantage.hud.Hud.resetAllLayouts();
                toast("Every module is back in its starting place.");
                return true;
            }
            for (int i = 0; i < Math.min(pages.size(), railX.length); i++) {
                Page p = pages.get(i);
                if (Theme.inside(mx, my, railX[i], wy + RAIL_Y + 3, railW[i], RAIL_H - 6)) {
                    if (p != root || !stack.isEmpty() || !query.isBlank()) { Widget.clickSound(); open(p); }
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
        if (key == 256) { // Esc: close popover, then clear the search, then go back, then close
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
