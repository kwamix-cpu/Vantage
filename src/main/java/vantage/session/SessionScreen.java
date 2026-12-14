package vantage.session;

import net.minecraft.network.chat.Component;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;
import vantage.ui.Theme;

import java.util.List;

/**
 * The session replay's timeline (J): click or drag to jump anywhere, the list of moments (fights, deaths,
 * dimension changes) to jump to, playback speed, cameras, and leaving the replay. The replay keeps
 * playing behind it.
 */
public final class SessionScreen extends VScreen {
    private final SessionPlayer p;
    private boolean dragging;
    private int tlX, tlY, tlW, listY, scroll;

    public SessionScreen(SessionPlayer p) {
        super(Component.literal("Session replay"));
        this.p = p;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void drawBackground(Gfx g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x70000000);
    }

    private int panelW() { return Math.min(520, width - 20); }

    @Override
    protected void draw(Gfx g, int mx, int my, float delta) {
        drawBackground(g, mx, my, delta);
        if (SessionPlayer.active() != p) { onClose(); return; }
        int w = panelW(), x = (width - w) / 2, y = 20;
        int h = height - 40;
        Theme.overlay(g, x, y, w, h);
        g.text(font, p.info.title() + "  ·  " + new java.text.SimpleDateFormat("d MMM yyyy, HH:mm").format(new java.util.Date(p.info.started)),
                x + 10, y + 10, Theme.TEXT, true);
        String size = SessionFiles.size(p.info.bytes);
        g.text(font, size, x + w - 10 - Theme.width(font, size), y + 10, Theme.DIM, true);

        // timeline
        tlX = x + 10;
        tlW = w - 20;
        tlY = y + 32;
        long dur = Math.max(1, p.duration());
        Theme.pill(g, tlX, tlY + 2, tlW, 4, Theme.OFF);
        int prog = (int) (Math.min(1, p.clock() / (double) dur) * tlW);
        if (prog > 0) Theme.gradientPill(g, tlX, tlY + 2, Math.max(4, prog), 4, Theme.accent(), Theme.mix(Theme.accent(), Theme.accent2(), prog / (float) tlW));
        List<SessionInfo.Marker> ms = SessionHud.markers(p);
        for (SessionInfo.Marker m : ms) {
            int mx2 = tlX + (int) (m.t / (double) dur * tlW);
            g.fill(mx2, tlY - 3, mx2 + 1, tlY + 11, SessionHud.markerColor(m.kind));
        }
        g.fill(tlX + prog - 1, tlY - 4, tlX + prog + 1, tlY + 12, Theme.TEXT);
        if (Theme.inside(mx, my, tlX, tlY - 4, tlW, 16)) {
            long t = (long) ((mx - tlX) / (double) tlW * dur);
            String tt = SessionHud.time(t);
            g.text(font, tt, Math.min(tlX + tlW - Theme.width(font, tt), Math.max(tlX, mx - Theme.width(font, tt) / 2)), tlY + 14, Theme.LABEL, true);
        }
        String now = SessionHud.time(p.clock()) + " / " + SessionHud.time(dur);
        g.text(font, now, tlX, tlY + 26, Theme.TEXT, true);

        // buttons
        int by = tlY + 40, bx = tlX;
        bx = button(g, bx, by, p.paused ? "Play" : "Pause", true, mx, my) + 6;
        for (int i = 0; i < SessionPlayer.SPEEDS.length; i++) {
            bx = button(g, bx, by, SessionHud.speedLabel(SessionPlayer.SPEEDS[i]), i == p.speedIdx, mx, my) + 2;
        }
        bx += 6;
        bx = button(g, bx, by, "Next player", false, mx, my) + 2;
        button(g, bx, by, "Free camera", false, mx, my);
        String exit = "Leave replay";
        int ew = Theme.width(font, exit) + 12;
        boolean eh = Theme.inside(mx, my, tlX + tlW - ew, by, ew, 16);
        Theme.box(g, tlX + tlW - ew, by, ew, 16, eh ? Theme.BAD : Theme.CONTROL);
        g.text(font, exit, tlX + tlW - ew + 6, by + 4, Theme.TEXT, true);

        // moments
        listY = by + 26;
        g.text(font, "Moments", tlX, listY, Theme.LABEL, true);
        int rowY = listY + 12, rows = Math.max(1, (y + h - 8 - rowY) / 14);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, ms.size() - rows)));
        if (ms.isEmpty()) g.text(font, "No fights or dimension changes in this session yet.", tlX, rowY, Theme.DIM, true);
        for (int i = scroll; i < ms.size() && i < scroll + rows; i++) {
            SessionInfo.Marker m = ms.get(i);
            int ry = rowY + (i - scroll) * 14;
            boolean hov = Theme.inside(mx, my, tlX, ry - 2, tlW, 13);
            if (hov) Theme.box(g, tlX, ry - 2, tlW, 13, Theme.ROW_HOVER);
            g.fill(tlX + 2, ry + 1, tlX + 5, ry + 8, SessionHud.markerColor(m.kind));
            g.text(font, SessionHud.time(m.t), tlX + 10, ry, Theme.LABEL, true);
            g.text(font, Theme.fit(font, m.text, tlW - 70), tlX + 60, ry, Theme.TEXT, true);
        }
        g.text(font, "K pause · arrows skip / speed · PgUp/PgDn moments · N players · M free camera · Esc closes",
                x + 10, y + h - 12, Theme.DIM, true);
    }

    private int button(Gfx g, int x, int y, String label, boolean on, int mx, int my) {
        int w = Theme.width(font, label) + 10;
        boolean hov = Theme.inside(mx, my, x, y, w, 16);
        Theme.box(g, x, y, w, 16, on ? (hov ? Theme.lighten(Theme.accent()) : Theme.accent()) : (hov ? Theme.ROW_HOVER : Theme.CONTROL));
        g.text(font, label, x + 5, y + 4, Theme.TEXT, true);
        return x + w;
    }

    private void seekMouse(double mx) {
        p.seek((long) (Math.max(0, Math.min(1, (mx - tlX) / tlW)) * Math.max(1, p.duration())));
    }

    @Override
    protected boolean onClick(double mx, double my, int b, boolean doubled) {
        if (b != 0) return false;
        if (Theme.inside(mx, my, tlX, tlY - 4, tlW, 16)) { dragging = true; return true; }
        int by = tlY + 40, bx = tlX;
        int w = Theme.width(font, p.paused ? "Play" : "Pause") + 10;
        if (Theme.inside(mx, my, bx, by, w, 16)) { p.togglePause(); return true; }
        bx += w + 6;
        for (int i = 0; i < SessionPlayer.SPEEDS.length; i++) {
            int sw = Theme.width(font, SessionHud.speedLabel(SessionPlayer.SPEEDS[i])) + 10;
            if (Theme.inside(mx, my, bx, by, sw, 16)) { p.speedIdx = i; return true; }
            bx += sw + 2;
        }
        bx += 6;
        int nw = Theme.width(font, "Next player") + 10;
        if (Theme.inside(mx, my, bx, by, nw, 16)) { p.nextPlayer(); return true; }
        bx += nw + 2;
        if (Theme.inside(mx, my, bx, by, Theme.width(font, "Free camera") + 10, 16)) { p.freeCamera(); return true; }
        int ew = Theme.width(font, "Leave replay") + 12;
        if (Theme.inside(mx, my, tlX + tlW - ew, by, ew, 16)) { Mc.setScreen(null); p.exit(); return true; }
        List<SessionInfo.Marker> ms = SessionHud.markers(p);
        int rowY = listY + 12;
        if (my >= rowY - 2) {
            int i = scroll + (int) ((my - rowY + 2) / 14);
            if (i >= 0 && i < ms.size()) {
                p.seek(Math.max(0, ms.get(i).t - 2000));
                p.say(ms.get(i).text);
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean onDrag(double mx, double my, int b, double dx, double dy) {
        return dragging;
    }

    @Override
    protected boolean onRelease(double mx, double my, int b) {
        if (dragging) {
            dragging = false;
            seekMouse(mx);   // only on release: going back restarts the replay, so not while dragging
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll -= (int) Math.signum(sy) * 2;
        return true;
    }

    @Override
    protected boolean onKey(int key) {
        if (key == 74) { onClose(); return true; } // J closes
        if (key == 75) { p.togglePause(); return true; }
        return false;
    }
}
