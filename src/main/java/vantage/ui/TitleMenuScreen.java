package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import vantage.Vantage;
import vantage.coach.CoachMode;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;
import vantage.config.Prefs;
import vantage.ui.pages.Pages;

import java.util.ArrayList;
import java.util.List;

/**
 * Vantage's main menu (1.3.4-beta.11), laid out like KwamiX's mockup over Minecraft's panorama: a top bar
 * with the logo, the Optimizer and FPS pill, the gamemode picker and a settings cog; on the left glass
 * buttons and your player card; on the right a server selector with your saved servers, their player
 * counts and pings. It replaces the title screen while Appearance > Custom main menu is on; the Vanilla
 * menu link in the corner opens Minecraft's own title screen once.
 */
public final class TitleMenuScreen extends VScreen {
    /** True while the Vanilla menu button opens Minecraft's title screen, so it isn't swapped back. */
    public static boolean openingVanilla;

    /** Whether a title screen that is about to open should become this one instead. */
    public static boolean replaces(Object screen) {
        return screen instanceof TitleScreen && !openingVanilla && Prefs.Appearance.TITLE_MENU.on();
    }

    /** The glass of every panel: the dark navy of the menus, see-through so the panorama shows. */
    private static final int GLASS = 0xA60C1219, GLASS_BORDER = 0x3A9FB8D0, BTN = 0x66182230, BTN_HOT = 0x9A243246;
    /** Left column and server panel sizes, and the top bar's height, in the menu's own units. */
    private static final int LW = 132, RW = 318, GAP = 8, H = 212, BAR = 24;

    private record Hit(String id, int x, int y, int w, int h) {
        boolean over(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    private final List<Hit> hits = new ArrayList<>();
    private final java.util.Map<String, Float> hover = new java.util.HashMap<>();
    private final Servers servers = new Servers();
    private final Widget.Ctx ctx = new Widget.Ctx();
    private String query = "";
    private final Widgets.TextBox search = new Widgets.TextBox("title.search", "Search servers...", () -> query, q -> { query = q; listScroll = 0; });
    private static int filter = Servers.ALL;
    private ServerData selected;
    private long lastClickAt;
    private ServerData lastClicked;
    private int listScroll;
    private boolean modeOpen;
    private long openedAt;
    private float k = 1;
    private int vw, vh;

    public TitleMenuScreen() { super(Component.literal("Vantage")); }

    @Override
    protected void init() {
        if (openedAt == 0) openedAt = System.currentTimeMillis();
        servers.load();
        servers.pingAll();
        if (selected != null && !servers.all().contains(selected)) selected = null;
        k = Math.max(0.6f, Math.min(1f, Math.min(width * 0.64f / (LW + GAP + RW), height / 290f)));
        vw = Math.round(width / k);
        vh = Math.round(height / k);
        ctx.screen = null;
    }

    @Override
    public void tick() {
        super.tick();
        servers.tick();
    }

    @Override
    public void removed() {
        servers.close();
        super.removed();
    }

    /** The panorama left clear, as in the mockup (only the panels are glass), with a soft shade at the bottom. */
    @Override
    protected void drawBackground(Gfx g, int mx, int my, float delta) {
        drawPanorama(g, delta);
        g.fillGradient(0, 0, width, height / 3, 0x50000000, 0x00000000);
        g.fillGradient(0, height * 2 / 3, width, height, 0x00000000, 0x70000000);
    }

    // ------------------------------------------------------------------ layout

    private int blockX() { return (vw - (LW + GAP + RW)) / 2; }

    private int blockY() { return Math.max(BAR + 20, (vh - H) / 2 + 8); }

    private int barX() { return Math.max(8, Math.min(16, vw / 40)); }

    private int barY() { return Math.max(6, Math.min(14, vh / 30)); }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void draw(Gfx g, int rmx, int rmy, float delta) {
        Font font = Minecraft.getInstance().font;
        hits.clear();
        int mx = Math.round(rmx / k), my = Math.round(rmy / k);
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 300f);
        t = 1f - (1f - t) * (1f - t) * (1f - t);
        g.push();
        g.scale(k, k);
        try {
            int slide = Math.round((1f - t) * 12f);
            drawTopBar(g, font, mx, my);
            g.push();
            g.translate(0, slide);
            drawLeft(g, font, mx, my - slide);
            drawServers(g, font, mx, my - slide);
            g.pop();
            drawCorner(g, font, mx, my);
            if (modeOpen) drawModeList(g, font, mx, my);
        } finally {
            g.pop();
        }
    }

    private static void panel(Gfx g, int x, int y, int w, int h) {
        Theme.glass(g, x, y, w, h, 0);
        Theme.frame(g, x, y, w, h, GLASS, GLASS_BORDER);
        Theme.boxPart(g, x, y, w, h, 0x18FFFFFF, x + 1, y + 1, x + w - 1, y + 2);
    }

    private float hov(String id, boolean on) {
        float v = hover.getOrDefault(id, 0f);
        v += ((on ? 1f : 0f) - v) * (Prefs.Appearance.ANIMATIONS.on() ? 0.3f : 1f);
        hover.put(id, v);
        return v;
    }

    private Hit hit(String id, int x, int y, int w, int h) {
        Hit hh = new Hit(id, x, y, w, h);
        hits.add(hh);
        return hh;
    }

    /** A small glass button with an icon and small capitals; primary ones are filled with the accent. */
    private void smallButton(Gfx g, Font font, String id, String label, Theme.Icon icon, int x, int y, int w, int h,
                             boolean primary, boolean enabled, int mx, int my) {
        boolean on = enabled && Theme.inside(mx, my, x, y, w, h) && !modeOpen;
        float hv = hov(id, on);
        if (primary && enabled) {
            int a = Theme.mix(Theme.accent(), 0xFFFFFFFF, 0.18f * hv);
            Theme.gradientBox(g, x, y, w, h, a, Theme.mix(a, Theme.accent2(), 0.45f));
            Theme.frame(g, x, y, w, h, 0, Theme.alpha(0xFFFFFF, 0x40));
        } else {
            Theme.frame(g, x, y, w, h, Theme.mix(BTN, BTN_HOT, hv), on ? Theme.BORDER_HOT : Theme.BORDER);
        }
        String s = label.toUpperCase(java.util.Locale.ROOT);
        float sc = Theme.smallScale(g);
        int tw = Math.round(Theme.width(font, s) * sc) + (icon != null ? 10 : 0);
        int tx = x + (w - tw) / 2;
        int col = !enabled ? Theme.DIM : primary ? 0xFF06131C : Theme.TEXT;
        if (icon != null) {
            Theme.icon(g, icon, tx, y + (h - 8) / 2, primary && enabled ? col : Theme.mix(Theme.LABEL, Theme.accentSoft(), hv));
            tx += 10;
        }
        Theme.small(g, font, s, tx, y + (h - 6) / 2, col);
        if (enabled) hit(id, x, y, w, h);
    }

    private static int smallW(Gfx g, Font font, String label, boolean icon) {
        return Math.round(Theme.width(font, label.toUpperCase(java.util.Locale.ROOT)) * Theme.smallScale(g)) + (icon ? 10 : 0) + 12;
    }

    // ---- top bar: logo, Optimizer + FPS pill, gamemode, settings

    private int modeX, modeY, modeW;

    private void drawTopBar(Gfx g, Font font, int mx, int my) {
        int x = barX(), y = barY();
        // the parts, measured first so the bar's glass fits around them
        String name = "VANTAGE CLIENT";
        String sub = "// PVP CLIENT " + version();
        float sc = Theme.smallScale(g);
        int brandW = Logo.widthFor(16) + 6 + Math.max(Theme.width(font, name), Math.round(Theme.width(font, sub) * sc));
        boolean opt = Prefs.HitReg.TCP_NODELAY.on();
        String pill = (opt ? "OPTIMIZER: ON" : "OPTIMIZER: OFF") + " (" + Mc.fps() + " FPS)";
        int pillW = Math.round(Theme.width(font, pill) * sc) + 20;
        String mode = "Gamemode: " + CoachMode.current().label;
        int mw = Math.round(Theme.width(font, mode) * sc) + 22;
        int w = 8 + brandW + 10 + pillW + 6 + mw + 6 + 16 + 6;
        panel(g, x, y, w, BAR);

        int cx = x + 8;
        Logo.draw(g, cx, y + 4, 16, 1f);
        cx += Logo.widthFor(16) + 6;
        Theme.text(g, font, name, cx, y + 4, Theme.TEXT);
        Theme.small(g, font, sub, cx, y + 14, Theme.DIM);
        cx += brandW - Logo.widthFor(16) - 6 + 10;

        // Optimizer and frame rate: green when the Optimizer is on; opens its page
        int col = opt ? Theme.GOOD : Theme.DIM;
        boolean pHot = Theme.inside(mx, my, cx, y + 5, pillW, 14) && !modeOpen;
        float hv = hov("opt", pHot);
        Theme.pill(g, cx, y + 5, pillW, 14, Theme.alpha(col, 0x50 + Math.round(0x30 * hv)));
        Theme.pill(g, cx + 1, y + 6, pillW - 2, 12, Theme.mix(0xFF0F1620, col, 0.22f + 0.1f * hv));
        Theme.icon(g, Theme.Icon.BOLT, cx + 5, y + 8, Theme.mix(col, 0xFFFFFFFF, 0.3f));
        Theme.small(g, font, pill, cx + 15, y + 9, Theme.mix(col, 0xFFFFFFFF, 0.45f));
        hit("optimizer", cx, y + 5, pillW, 14);
        cx += pillW + 6;

        // gamemode picker: the coach and tier ranking follow it
        modeX = cx;
        modeY = y + 5;
        modeW = mw;
        boolean mHot = Theme.inside(mx, my, cx, y + 5, mw, 14) || modeOpen;
        Theme.frame(g, cx, y + 5, mw, 14, Theme.mix(BTN, BTN_HOT, hov("mode", mHot)), mHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.small(g, font, mode, cx + 6, y + 9, Theme.LABEL);
        Theme.small(g, font, modeOpen ? "▴" : "▾", cx + mw - 10, y + 9, Theme.LABEL);
        hit("mode", cx, y + 5, mw, 14);
        cx += mw + 6;

        // settings: Vantage's menu
        boolean cHot = Theme.inside(mx, my, cx, y + 4, 16, 16) && !modeOpen;
        Theme.frame(g, cx, y + 4, 16, 16, Theme.mix(BTN, BTN_HOT, hov("cog", cHot)), cHot ? Theme.BORDER_HOT : Theme.BORDER);
        Theme.icon(g, Theme.Icon.GEAR, cx + 4, y + 8, cHot ? Theme.accentSoft() : Theme.LABEL);
        hit("settings", cx, y + 4, 16, 16);
    }

    /** A small arrow, 5 wide and 3 tall, pointing down (or up when open). */
    static void chevron(Gfx g, int x, int y, boolean up, int color) {
        for (int i = 0; i < 3; i++) {
            int row = up ? 2 - i : i;
            g.fill(x + i, y + row, x + 5 - i, y + row + 1, color);
        }
    }

    private void drawModeList(Gfx g, Font font, int mx, int my) {
        String[] labels = CoachMode.labels();
        int rowH = 13, x = modeX, y = modeY + 17, w = Math.max(modeW, 90), h = labels.length * rowH + 6;
        hits.clear();   // only the list takes clicks while it's open
        Theme.frame(g, x, y, w, h, Theme.POPUP, Theme.BORDER_HOT);
        int cur = Prefs.Coach.MODE.i();
        for (int i = 0; i < labels.length; i++) {
            int ry = y + 3 + i * rowH;
            boolean hot = Theme.inside(mx, my, x + 2, ry, w - 4, rowH);
            if (hot) Theme.box(g, x + 2, ry, w - 4, rowH, Theme.ROW_HOVER);
            if (i == cur) g.fill(x + 3, ry + 3, x + 4, ry + rowH - 3, Theme.accent());
            Theme.small(g, font, labels[i], x + 8, ry + 4, i == cur ? Theme.accentSoft() : Theme.TEXT);
            hit("mode:" + i, x + 2, ry, w - 4, rowH);
        }
    }

    // ---- left column: the main buttons, then your player card

    private void drawLeft(Gfx g, Font font, int mx, int my) {
        int x = blockX(), y = blockY();
        panel(g, x, y, LW, H);
        String[][] items = {
                {"single", "Singleplayer"}, {"multi", "Multiplayer"}, {"crosshair", "Crosshair & HUD"},
                {"mods", "Mods & Settings"}, {"options", "Options"}};
        Theme.Icon[] icons = {Theme.Icon.PLAY, Theme.Icon.PEOPLE, Theme.Icon.CROSSHAIR, Theme.Icon.GEAR, Theme.Icon.LIST};
        int by = y + 7, bh = 22;
        for (int i = 0; i < items.length; i++) {
            int bx = x + 7, bw = LW - 14;
            boolean on = Theme.inside(mx, my, bx, by, bw, bh) && !modeOpen;
            float hv = hov(items[i][0], on);
            boolean first = i == 0;
            int fill = Theme.mix(BTN, BTN_HOT, hv);
            Theme.frame(g, bx, by, bw, bh, fill, on ? Theme.alpha(Theme.accent(), 0x90) : Theme.BORDER);
            if (first || hv > 0.01f) {
                // a soft accent wash from the left; the first button always has a little
                int a = Math.round(0x30 * Math.max(first ? 0.6f : 0f, hv));
                Theme.boxPart(g, bx, by, bw, bh, Theme.alpha(Theme.accent(), a), bx + 1, by + 1, bx + 3, by + bh - 1);
            }
            Theme.icon(g, icons[i], bx + 8, by + 7, Theme.mix(Theme.LABEL, Theme.accentSoft(), Math.max(hv, first ? 0.5f : 0f)));
            Theme.text(g, font, items[i][1].toUpperCase(java.util.Locale.ROOT), bx + 22, by + 7, Theme.mix(Theme.TEXT, 0xFFFFFFFF, hv));
            hit(items[i][0], bx, by, bw, bh);
            by += bh + 5;
        }

        // player card: face, name, tier badge, Skins and Quit Game
        int cy = y + H - 7 - 54, cx = x + 7, cw = LW - 14;
        Theme.frame(g, cx, cy, cw, 54, 0x50101822, Theme.BORDER);
        You.face(g, font, cx + 5, cy + 5, 20);
        Theme.text(g, font, Theme.fit(font, You.name(), cw - 34), cx + 30, cy + 5, Theme.TEXT);
        You.drawBadge(g, font, cx + 30, cy + 15);
        int hw = (cw - 14) / 2;
        smallButton(g, font, "skins", "Skins", Theme.Icon.BRUSH, cx + 5, cy + 33, hw, 15, false, true, mx, my);
        smallButton(g, font, "quit", "Quit Game", Theme.Icon.BACK, cx + 9 + hw, cy + 33, hw, 15, false, true, mx, my);
    }

    // ---- right: the server selector

    private static final int ROW_H = 28;

    private int listX, listY, listW, listH;

    private void drawServers(Gfx g, Font font, int mx, int my) {
        int x = blockX() + LW + GAP, y = blockY();
        panel(g, x, y, RW, H);
        Theme.text(g, font, "SERVER SELECTOR", x + 9, y + 8, Theme.TEXT);
        Theme.gradientBox(g, x + 9, y + 18, 24, 1, Theme.accent(), Theme.alpha(Theme.accent2(), 0));

        // search, then the filter tabs on the right of it
        int fy = y + 24;
        int tabsW = 0;
        int[] tw = new int[Servers.FILTERS.length];
        for (int i = 0; i < tw.length; i++) { tw[i] = smallW(g, font, Servers.FILTERS[i], false) - 2; tabsW += tw[i] + 3; }
        int tx = x + RW - 9 - tabsW + 3;
        search.x = x + 9;
        search.y = fy;
        search.w = tx - 6 - (x + 9);
        search.h = 15;
        ctx.g = g;
        ctx.font = font;
        ctx.mx = modeOpen ? -1000 : mx;
        ctx.my = my;
        ctx.dt = 0.016f;
        search.render(ctx);
        hit("search", search.x, search.y, search.w, search.h);
        for (int i = 0; i < tw.length; i++) {
            boolean sel = filter == i, on = Theme.inside(mx, my, tx, fy, tw[i], 15) && !modeOpen;
            float hv = hov("f" + i, on);
            int fill = sel ? Theme.alpha(Theme.accent(), 0x55) : Theme.mix(BTN, BTN_HOT, hv);
            Theme.frame(g, tx, fy, tw[i], 15, fill, sel ? Theme.alpha(Theme.accent(), 0xA0) : Theme.BORDER);
            Theme.smallCentered(g, font, Servers.FILTERS[i], tx + tw[i] / 2, fy + 5, sel ? 0xFFFFFFFF : Theme.LABEL);
            hit("filter:" + i, tx, fy, tw[i], 15);
            tx += tw[i] + 3;
        }

        // the list
        listX = x + 9;
        listY = fy + 21;
        listW = RW - 18;
        listH = H - (listY - y) - 30;
        List<ServerData> shown = servers.shown(filter, query);
        int maxScroll = Math.max(0, shown.size() * (ROW_H + 3) - 3 - listH);
        listScroll = Math.max(0, Math.min(maxScroll, listScroll));
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        boolean inList = Theme.inside(mx, my, listX, listY, listW, listH) && !modeOpen;
        for (int i = 0; i < shown.size(); i++) {
            int ry = listY + i * (ROW_H + 3) - listScroll;
            if (ry + ROW_H < listY || ry > listY + listH) continue;
            drawServer(g, font, shown.get(i), listX, ry, listW - (maxScroll > 0 ? 5 : 0), inList ? mx : -1000, my);
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int barH = Math.max(14, listH * listH / (listH + maxScroll));
            int barY = listY + Math.round((listH - barH) * (listScroll / (float) maxScroll));
            Theme.pill(g, listX + listW - 3, listY, 3, listH, Theme.LINE);
            Theme.pill(g, listX + listW - 3, barY, 3, barH, Theme.accent());
        }
        if (shown.isEmpty()) {
            String msg = servers.all().isEmpty() ? "No saved servers yet. Add one below."
                    : filter == Servers.FAVORITES && query.isBlank() ? "No favorites yet. Click a server's star to add it."
                    : "No servers match.";
            Theme.centered(g, font, msg, listX + listW / 2, listY + listH / 2 - 4, Theme.DIM);
        }

        // buttons along the bottom
        int by = y + H - 23, bx = x + 9;
        String[] ids = {"direct", "add", "edit", "refresh"};
        String[] labels = {"Direct Connect", "Add Server", "Edit", "Refresh"};
        Theme.Icon[] icons = {Theme.Icon.BOLT, Theme.Icon.MOVE, Theme.Icon.BRUSH, Theme.Icon.RESET};
        int jw = smallW(g, font, "Join Server", true) + 6;
        // the four buttons share what's left of the row; icons go first if it's tight
        int room = RW - 18 - jw - 8 - 3 * 4, need = 0;
        for (String l : labels) need += smallW(g, font, l, true);
        boolean withIcons = need <= room;
        int[] bws = new int[labels.length];
        int sum = 0;
        for (int i = 0; i < labels.length; i++) { bws[i] = smallW(g, font, labels[i], withIcons); sum += bws[i]; }
        float stretch = Math.min(1.25f, room / (float) Math.max(1, sum));
        for (int i = 0; i < ids.length; i++) {
            int bw = Math.round(bws[i] * stretch);
            boolean en = i != 2 || selected != null;
            smallButton(g, font, ids[i], labels[i], withIcons ? icons[i] : null, bx, by, bw, 16, false, en, mx, my);
            bx += bw + 4;
        }
        smallButton(g, font, "join", "Join Server", Theme.Icon.PLAY, x + RW - 9 - jw, by, jw, 16, true, selected != null, mx, my);
    }

    private void drawServer(Gfx g, Font font, ServerData s, int x, int y, int w, int mx, int my) {
        boolean sel = s == selected, on = Theme.inside(mx, my, x, y, w, ROW_H) && my >= listY && my < listY + listH;
        float hv = hov("srv:" + s.ip + s.name, on);
        int fill = sel ? Theme.alpha(Theme.accent(), 0x30) : Theme.mix(0x40141C28, 0x70202C3C, hv);
        Theme.frame(g, x, y, w, ROW_H, fill, sel ? Theme.alpha(Theme.accent(), 0xB0) : on ? Theme.BORDER_HOT : Theme.BORDER);

        // icon
        net.minecraft.resources.Identifier icon = servers.icon(s);
        int ix = x + 4, iy = y + 4;
        if (icon != null) g.blit(icon, ix, iy, 20, 20, 0, 0, 64, 64, 64, 64, 0xFFFFFFFF);
        else {
            Theme.gradientBox(g, ix, iy, 20, 20, Theme.mix(Theme.accent(), 0xFF0F1620, 0.35f), Theme.mix(Theme.accent2(), 0xFF0F1620, 0.35f));
            String l = s.name.isEmpty() ? "?" : s.name.substring(0, 1).toUpperCase();
            Theme.centered(g, font, l, ix + 10, iy + 6, 0xFFFFFFFF);
        }

        // right side: players, ping
        float sc = Theme.smallScale(g);
        String ping, players = Servers.players(s);
        int pingCol;
        if (!servers.online(s) && servers.failed(s)) { ping = "Offline"; pingCol = Theme.BAD; }
        else if (servers.pinging(s)) { ping = "Pinging..."; pingCol = Theme.DIM; }
        else if (!servers.online(s)) { ping = "Offline"; pingCol = Theme.BAD; }
        else {
            ping = "Ping: " + s.ping + "ms";
            pingCol = s.ping < 80 ? Theme.GOOD : s.ping < 150 ? Theme.WARN : Theme.BAD;
        }
        int pingW = Math.round(Theme.width(font, ping) * sc);
        int rx = x + w - 6 - pingW;
        Theme.small(g, font, ping, rx, y + 5, pingCol);
        Theme.icon(g, Theme.Icon.SIGNAL, rx - 11, y + 4, pingCol);
        int left = rx - 11;
        if (!players.isEmpty()) {
            int plW = Math.round(Theme.width(font, players) * sc);
            int px = rx - 18 - plW;
            Theme.small(g, font, players, px, y + 5, Theme.LABEL);
            Theme.icon(g, Theme.Icon.PEOPLE, px - 11, y + 4, Theme.LABEL);
            left = px - 11;
        }

        // favorite star, under the ping: always shown when starred, else on hover
        boolean fav = Servers.favorite(s);
        int sx = x + w - 14, sy = y + 15;
        boolean starHot = Theme.inside(mx, my, sx - 2, sy - 2, 12, 12);
        if (fav || on) {
            Theme.text(g, font, fav ? "★" : "☆", sx, sy, fav ? Theme.WARN : starHot ? Theme.TEXT : Theme.DIM);
            if (on) hit("star:" + System.identityHashCode(s), sx - 2, sy - 2, 12, 12);
        }

        // name, address, first line of the MOTD
        int tx = x + 29, nameW = left - 6 - tx;
        Theme.text(g, font, Theme.fit(font, s.name, nameW), tx, y + 4, Theme.TEXT);
        Theme.small(g, font, Theme.fit(font, s.ip, Math.round((w - 60) / sc)), tx, y + 13, Theme.DIM);
        String motd = Servers.motd(s);
        if (!motd.isEmpty()) Theme.small(g, font, Theme.fit(font, motd, Math.round((sx - 6 - tx) / sc)), tx, y + 20, servers.failed(s) ? Theme.mix(Theme.BAD, Theme.LABEL, 0.5f) : Theme.LABEL);
        hit("row:" + System.identityHashCode(s), x, Math.max(y, listY), w, Math.min(y + ROW_H, listY + listH) - Math.max(y, listY));
    }

    // ---- corner: versions and the vanilla menu link

    private void drawCorner(Gfx g, Font font, int mx, int my) {
        String info = "Minecraft " + Mc.minecraftVersion() + "  |  Vantage " + version();
        Theme.small(g, font, info, 8, vh - 11, 0xA0FFFFFF);
        String v = "Vanilla menu";
        int w = smallW(g, font, v, false);
        smallButton(g, font, "vanilla", v, null, vw - w - 8, vh - 20, w, 14, false, true, mx, my);
    }

    private static String version() {
        String v = Vantage.VERSION;
        int plus = v.indexOf('+');
        return "v" + (plus > 0 ? v.substring(0, plus) : v);
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean onClick(double rmx, double rmy, int button, boolean doubled) {
        double mx = rmx / k, my = rmy / k;
        Hit h = null;
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).over(mx, my)) { h = hits.get(i); break; }
        if (modeOpen) {
            modeOpen = false;
            if (h != null && h.id().startsWith("mode:")) {
                Widget.clickSound();
                Prefs.Coach.MODE.set(Integer.parseInt(h.id().substring(5)));
                vantage.config.Settings.saveIfDirty();
            }
            return true;
        }
        if (h == null || button != 0) {
            Widgets.TextBox.focused = null;
            return false;
        }
        String id = h.id();
        if (!id.equals("search")) Widgets.TextBox.focused = null;
        if (id.startsWith("row:")) {
            ServerData s = byId(id.substring(4));
            if (s == null) return true;
            long now = System.currentTimeMillis();
            if (s == lastClicked && now - lastClickAt < 300) { join(s); return true; }
            lastClicked = s;
            lastClickAt = now;
            selected = s;
            return true;
        }
        if (id.startsWith("star:")) {
            ServerData s = byId(id.substring(5));
            if (s != null) { Widget.clickSound(); Servers.toggleFavorite(s); }
            return true;
        }
        if (id.startsWith("filter:")) {
            Widget.clickSound();
            filter = Integer.parseInt(id.substring(7));
            listScroll = 0;
            return true;
        }
        if (id.equals("search")) {
            ctx.mx = (int) mx;
            ctx.my = (int) my;
            search.click(ctx, button);
            return true;
        }
        Widget.clickSound();
        Minecraft mc = Minecraft.getInstance();
        switch (id) {
            case "single" -> Mc.setScreen(new SelectWorldScreen(this));
            case "multi" -> Mc.setScreen(new JoinMultiplayerScreen(this));
            case "crosshair" -> Mc.setScreen(new MenuScreen(Pages.CROSSHAIR).from(this));
            case "mods", "settings" -> Mc.setScreen(new MenuScreen(this));
            case "options" -> Mc.setScreen(Mc.optionsScreen(this));
            case "optimizer" -> Mc.setScreen(new MenuScreen(Pages.HITREG).from(this));
            case "mode" -> modeOpen = true;
            case "skins" -> Mc.setScreen(new net.minecraft.client.gui.screens.options.SkinCustomizationScreen(this, mc.options));
            case "quit" -> mc.stop();
            case "vanilla" -> {
                openingVanilla = true;
                try {
                    Mc.setScreen(new TitleScreen());
                } finally {
                    openingVanilla = false;
                }
            }
            case "direct" -> {
                ServerData s = new ServerData("Minecraft Server", "", ServerData.Type.OTHER);
                Mc.setScreen(new DirectJoinServerScreen(this, ok -> {
                    if (ok) join(s);
                    else Mc.setScreen(this);
                }, s));
            }
            case "add" -> {
                ServerData s = new ServerData("Minecraft Server", "", ServerData.Type.OTHER);
                Mc.setScreen(new ManageServerScreen(this, Component.translatable("manageServer.add.title"), ok -> {
                    if (ok) {
                        servers.load();
                        ServerData hidden = servers.list().unhide(s.ip);
                        if (hidden != null) { hidden.copyNameIconFrom(s); servers.list().save(); }
                        else { servers.list().add(s, false); servers.list().save(); }
                    }
                    Mc.setScreen(this);
                }, s));
            }
            case "edit" -> {
                ServerData sel = selected;
                if (sel == null) return true;
                ServerData copy = new ServerData(sel.name, sel.ip, ServerData.Type.OTHER);
                copy.copyFrom(sel);
                Mc.setScreen(new ManageServerScreen(this, Component.translatable("manageServer.edit.title"), ok -> {
                    if (ok) {
                        servers.load();
                        for (int i = 0; i < servers.list().size(); i++) {
                            ServerData d = servers.list().get(i);
                            if (d.ip.equals(sel.ip) && d.name.equals(sel.name)) { d.copyFrom(copy); break; }
                        }
                        servers.list().save();
                    }
                    selected = null;
                    Mc.setScreen(this);
                }, copy));
            }
            case "refresh" -> servers.refresh();
            case "join" -> { if (selected != null) join(selected); }
            default -> { }
        }
        return true;
    }

    private ServerData byId(String id) {
        for (ServerData s : servers.all()) if (String.valueOf(System.identityHashCode(s)).equals(id)) return s;
        return null;
    }

    private void join(ServerData s) {
        ConnectScreen.startConnecting(this, Minecraft.getInstance(), ServerAddress.parseString(s.ip), s, false, null);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (Theme.inside(mx / k, my / k, listX, listY, listW, listH)) {
            listScroll -= (int) Math.round(scrollY * 20);
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    protected boolean onKey(int key) {
        if (search.key(ctx, key)) { listScroll = 0; return true; }
        if (key == 256 && modeOpen) { modeOpen = false; return true; }
        if ((key == 257 || key == 335) && selected != null) { join(selected); return true; }
        return false;
    }

    @Override
    protected boolean onChar(int codepoint) { return search.typed(ctx, codepoint); }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override public boolean isPauseScreen() { return false; }
}
