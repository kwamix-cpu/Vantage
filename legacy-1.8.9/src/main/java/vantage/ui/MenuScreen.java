package vantage.ui;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import vantage.Vantage;
import vantage.coach.GameMode;
import vantage.coach.ModeDetect;
import vantage.coach.Profile;
import vantage.coach.Skill;
import vantage.config.Config;
import vantage.crosshair.Crosshair;
import vantage.data.FightLog;
import vantage.data.FightRecord;
import vantage.hud.Hud;
import vantage.hud.HudEditor;
import vantage.hud.HudModule;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Vantage menu (Right Shift or /vantage). Drawn immediate-mode: each frame the page draws itself and registers
 * the clickable areas it drew, so clicks always match what's on screen.
 */
public final class MenuScreen extends GuiScreen {
    private static final String[] PAGES = {"Profile", "Coach", "HUD", "Crosshair", "Fights", "Settings"};
    private static int page = 0;
    private static GameMode viewMode;
    private static int fightFilter = -1;   // -1 all, else GameMode ordinal
    private static int selectedFight = -1;

    private int px, py, pw, ph;        // panel
    private int cx, cy, cw, ch;        // content area
    private int scroll, contentH;
    private boolean confirmClear;
    private String hoverHelp;

    private interface Drag { void at(double frac); }

    private static final class Hit {
        final int x, y, w, h; final Runnable click; final Drag drag;
        Hit(int x, int y, int w, int h, Runnable click, Drag drag) { this.x = x; this.y = y; this.w = w; this.h = h; this.click = click; this.drag = drag; }
        boolean in(int mx, int my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    private final List<Hit> hits = new ArrayList<Hit>();
    private Hit dragging;
    private int mouseX, mouseY;

    public MenuScreen() {
        if (viewMode == null) viewMode = ModeDetect.current();
    }

    @Override
    public void initGui() {
        pw = Math.min(width - 20, 480);
        ph = Math.min(height - 20, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + 100;
        cy = py + 28;
        cw = pw - 110;
        ch = ph - 36;
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        mouseX = mx;
        mouseY = my;
        hits.clear();
        hoverHelp = null;
        if (dragging != null && dragging.drag != null) {
            if (Mouse.isButtonDown(0)) dragging.drag.at(Math.max(0, Math.min(1, (mx - dragging.x) / (double) dragging.w)));
            else { dragging = null; Config.save(); }
        }
        drawRect(0, 0, width, height, 0x99000000);
        Draw.round(px, py, pw, ph, Draw.BG);
        Draw.rect(px, py, 92, ph, Draw.PANEL);
        Draw.shadow("§lVANTAGE", px + 10, py + 10, Draw.ACCENT);
        Draw.text("1.8.9 beta", px + 10, py + 21, Draw.DIM);
        for (int i = 0; i < PAGES.length; i++) {
            final int idx = i;
            int y = py + 40 + i * 20;
            boolean hot = over(px + 6, y, 80, 16);
            if (i == page) Draw.round(px + 6, y, 80, 16, Draw.CARD_HOT);
            else if (hot) Draw.round(px + 6, y, 80, 16, Draw.CARD);
            if (i == page) Draw.rect(px + 6, y + 3, 2, 10, Draw.ACCENT);
            Draw.text(PAGES[i], px + 14, y + 4, i == page ? Draw.TEXT : Draw.LABEL);
            click(px + 6, y, 80, 16, new Runnable() { public void run() { page = idx; scroll = 0; confirmClear = false; } });
        }
        Draw.text(Vantage.VERSION, px + 10, py + ph - 12, Draw.DIM);
        Draw.shadow(PAGES[page], cx, py + 10, Draw.TEXT);

        // content, clipped and scrolled
        ScaledResolution sr = new ScaledResolution(mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(cx * f, mc.displayHeight - (cy + ch) * f, cw * f, ch * f);
        int y0 = cy - scroll;
        int end;
        switch (page) {
            case 0: end = profile(y0); break;
            case 1: end = coach(y0); break;
            case 2: end = hud(y0); break;
            case 3: end = crosshair(y0); break;
            case 4: end = fights(y0); break;
            default: end = settings(y0); break;
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        contentH = end - y0;
        int maxScroll = Math.max(0, contentH - ch);
        if (scroll > maxScroll) scroll = maxScroll;
        if (maxScroll > 0) {
            int barH = Math.max(12, ch * ch / contentH);
            int barY = cy + (ch - barH) * scroll / maxScroll;
            Draw.rect(px + pw - 5, barY, 2, barH, 0x40FFFFFF);
        }
        // only keep clicks that are inside the visible content (or the sidebar)
        List<Hit> keep = new ArrayList<Hit>();
        for (Hit h : hits) if (h.x < cx || h.y + h.h > cy && h.y < cy + ch) keep.add(h);
        hits.clear();
        hits.addAll(keep);
        if (hoverHelp != null) tooltip(hoverHelp, mx, my);
        GlStateManager.color(1, 1, 1, 1);
    }

    // ------------------------------------------------------------------ pages

    private int profile(int y) {
        y = modeChips(y);
        Profile.Result r = Profile.of(viewMode);
        Draw.round(cx, y, cw, 46, Draw.CARD);
        String tier = r.tier();
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx + 10, y + 9, 0);
        GlStateManager.scale(2, 2, 1);
        Draw.shadow(tier, 0, 0, Profile.tierColour(tier));
        GlStateManager.popMatrix();
        int tx = cx + 20 + Draw.width(tier) * 2;
        Draw.text(viewMode.label, tx, y + 8, Draw.TEXT);
        Draw.text(r.overall < 0 ? "No graded fights yet" : "Overall " + r.overall + " / 100", tx, y + 20, Draw.LABEL);
        Draw.text(r.fights + " fights   " + r.wins + "W " + r.losses + "L", tx, y + 31, Draw.DIM);
        if (r.fights < Profile.MIN_FIGHTS) Draw.right((Profile.MIN_FIGHTS - r.fights) + " more for a tier", cx + cw - 8, y + 8, Draw.WARN);
        if (viewMode != ModeDetect.current()) {
            button(cx + cw - 78, y + 26, 70, 14, "Play this", new Runnable() { public void run() { ModeDetect.manualPick(viewMode); } });
        } else Draw.right("Playing now", cx + cw - 8, y + 30, Draw.GOOD);
        y += 54;
        String hint = "Skills from your last " + Profile.WINDOW + " fights in this mode (newer count more). Hover one to see how it's graded.";
        y += Draw.wrapped(hint, cx, y, cw, Draw.DIM) + 2;
        for (Skill s : viewMode.skills) {
            Integer v = r.skills.get(s);
            Draw.round(cx, y, cw, 18, Draw.CARD);
            Draw.text(s.label, cx + 8, y + 5, Draw.TEXT);
            if (v == null) Draw.right("not enough data", cx + cw - 8, y + 5, Draw.DIM);
            else {
                Draw.bar(cx + 100, y + 7, cw - 150, 4, v, Draw.scoreColour(v));
                Draw.right(v + "  " + Profile.tierFor(v), cx + cw - 8, y + 5, Draw.scoreColour(v));
            }
            if (over(cx, y, cw, 18)) hoverHelp = s.help;
            y += 20;
        }
        Skill weak = r.weakest();
        if (weak != null) {
            y += 4;
            String a = "Work on " + weak.label + ": " + vantage.coach.Advice.forSkill(weak, viewMode);
            int h = Draw.wrappedHeight(a, cw - 16) + 10;
            Draw.round(cx, y, cw, h, Draw.CARD);
            Draw.wrapped(a, cx + 8, y + 5, cw - 16, Draw.WARN);
            y += h + 4;
        }
        return y;
    }

    private int coach(int y) {
        final Config c = Config.get();
        y = toggle(y, "Coach", "Live tips during fights and advice after them.", c.coachOn, new Runnable() { public void run() { c.coachOn = !c.coachOn; } });
        y = toggle(y, "Live tips", "One short tip at a time in the coach panel while you fight.", c.coachLive, new Runnable() { public void run() { c.coachLive = !c.coachLive; } });
        y = toggle(y, "Fight summary", "A card after each fight with your numbers and what to work on.", c.fightSummary, new Runnable() { public void run() { c.fightSummary = !c.fightSummary; } });
        y = toggle(y, "Auto-detect mode", "Reads the Hypixel mode from /locraw (hidden from chat), the sidebar, or your kit.", c.autoMode, new Runnable() { public void run() { c.autoMode = !c.autoMode; } });
        GameMode d = ModeDetect.detected();
        Draw.text("Coaching for: §f" + ModeDetect.current().label + (d != null && c.autoMode ? "§8  (detected from " + ModeDetect.source() + ")" : ""), cx, y + 2, Draw.LABEL);
        y += 16;
        y = modeChips(y);
        Draw.wrapped(viewMode.about, cx, y, cw, Draw.LABEL);
        y += Draw.wrappedHeight(viewMode.about, cw) + 6;
        y = tipList(y, "Techniques", viewMode.techniques);
        y = tipList(y, "In the moment", viewMode.advice);
        return y;
    }

    private int tipList(int y, String title, String[] tips) {
        Draw.shadow(title, cx, y, Draw.ACCENT);
        y += 12;
        for (String t : tips) {
            int h = Draw.wrappedHeight(t, cw - 20) + 8;
            Draw.round(cx, y, cw, h, Draw.CARD);
            Draw.rect(cx + 6, y + 7, 2, 2, Draw.ACCENT);
            Draw.wrapped(t, cx + 14, y + 4, cw - 20, Draw.TEXT);
            y += h + 2;
        }
        return y + 6;
    }

    private int hud(int y) {
        final Config c = Config.get();
        button(cx, y, 100, 16, "Edit layout", new Runnable() { public void run() { mc.displayGuiScreen(new HudEditor(MenuScreen.this)); } });
        button(cx + 106, y, 100, 16, "Reset positions", new Runnable() {
            public void run() { for (HudModule m : Hud.MODULES) m.reset(); Config.save(); }
        });
        y += 24;
        y = toggle(y, "Backgrounds", "Dark backing behind HUD text.", c.hudBackground, new Runnable() { public void run() { c.hudBackground = !c.hudBackground; } });
        y = slider(y, "HUD scale", String.format(Locale.ROOT, "%.2fx", c.hudScale), (c.hudScale - 0.5) / 1.5, new Drag() {
            public void at(double f) { c.hudScale = Math.round((0.5 + f * 1.5) * 20) / 20f; }
        });
        for (final HudModule m : Hud.MODULES) {
            y = toggle(y, m.name, null, m.on(), new Runnable() { public void run() { m.setOn(!m.on()); } });
        }
        return y;
    }

    private static final int[] COLOURS = {0xFFFFFFFF, 0xFFFF5A5F, 0xFF3DDC84, 0xFF22D3EE, 0xFFFFC53D, 0xFFF0A6CA, 0xFF8B5CF6, 0xFF5B8CFF, 0xFF000000};

    private int crosshair(int y) {
        final Config c = Config.get();
        Draw.round(cx + cw - 70, y, 70, 70, 0xFF3A4A2E);
        Draw.round(cx + cw - 70, y + 40, 70, 30, 0xFF5B4632);
        Crosshair.draw(cx + cw - 35, y + 35, c.crosshairColour);
        Draw.centred("Preview", cx + cw - 35, y + 74, Draw.DIM);
        int lw = cw - 80;
        int y1 = y;
        y = toggleW(y, lw, "Custom crosshair", c.crosshairOn, new Runnable() { public void run() { c.crosshairOn = !c.crosshairOn; } });
        Draw.round(cx, y, lw, 18, Draw.CARD);
        Draw.text("Shape", cx + 8, y + 5, Draw.TEXT);
        button(cx + lw - 78, y + 2, 70, 14, Crosshair.SHAPES[c.crosshairShape], new Runnable() {
            public void run() { c.crosshairShape = (c.crosshairShape + 1) % Crosshair.SHAPES.length; }
        });
        y += 20;
        y = sliderW(y, lw, "Size", String.valueOf(c.crosshairSize), c.crosshairSize / 15.0, new Drag() { public void at(double f) { c.crosshairSize = (int) Math.round(f * 15); } });
        y = sliderW(y, lw, "Gap", String.valueOf(c.crosshairGap), c.crosshairGap / 10.0, new Drag() { public void at(double f) { c.crosshairGap = (int) Math.round(f * 10); } });
        y = Math.max(y, y1 + 86);
        y = slider(y, "Thickness", String.valueOf(c.crosshairThickness), (c.crosshairThickness - 1) / 4.0, new Drag() { public void at(double f) { c.crosshairThickness = 1 + (int) Math.round(f * 4); } });
        y = toggle(y, "Centre dot", null, c.crosshairDot, new Runnable() { public void run() { c.crosshairDot = !c.crosshairDot; } });
        y = toggle(y, "Outline", null, c.crosshairOutline, new Runnable() { public void run() { c.crosshairOutline = !c.crosshairOutline; } });
        y = toggle(y, "Show in third person", null, c.crosshairThirdPerson, new Runnable() { public void run() { c.crosshairThirdPerson = !c.crosshairThirdPerson; } });
        y = colours(y, "Colour", c.crosshairColour, new Drag() { public void at(double i) { c.crosshairColour = COLOURS[(int) i]; } });
        y = toggle(y, "Change colour on players", "Your crosshair turns this colour while it's on a player or mob.", c.crosshairTargetColour, new Runnable() { public void run() { c.crosshairTargetColour = !c.crosshairTargetColour; } });
        y = colours(y, "On target", c.crosshairTarget, new Drag() { public void at(double i) { c.crosshairTarget = COLOURS[(int) i]; } });
        return y;
    }

    private int fights(int y) {
        List<FightRecord> all = FightLog.all();
        button(cx, y, 90, 14, "Open folder", new Runnable() { public void run() { open(FightLog.dir()); } });
        button(cx + 96, y, 70, 14, "Reload", new Runnable() { public void run() { FightLog.load(); selectedFight = -1; } });
        y += 20;
        // filter chips
        int x = cx;
        x = chip(x, y, "All", fightFilter == -1, new Runnable() { public void run() { fightFilter = -1; selectedFight = -1; } });
        for (final GameMode m : GameMode.values()) {
            boolean any = false;
            for (FightRecord f : all) if (m.name().equals(f.mode)) { any = true; break; }
            if (!any) continue;
            if (x + Draw.width(m.label) + 12 > cx + cw) { x = cx; y += 16; }
            x = chip(x, y, m.label, fightFilter == m.ordinal(), new Runnable() { public void run() { fightFilter = m.ordinal(); selectedFight = -1; } });
        }
        y += 20;
        List<FightRecord> shown = new ArrayList<FightRecord>();
        for (FightRecord f : all) if (fightFilter < 0 || GameMode.values()[fightFilter].name().equals(f.mode)) shown.add(f);
        if (shown.isEmpty()) { Draw.text("No fights yet. Fights save here as you play.", cx, y, Draw.DIM); return y + 12; }
        SimpleDateFormat df = new SimpleDateFormat("MMM d HH:mm", Locale.ROOT);
        for (int i = 0; i < shown.size() && i < 100; i++) {
            final FightRecord f = shown.get(i);
            final int idx = i;
            boolean open = i == selectedFight;
            int rc = "WIN".equals(f.result) ? Draw.GOOD : "LOSS".equals(f.result) ? Draw.BAD : Draw.DIM;
            Draw.round(cx, y, cw, 18, open ? Draw.CARD_HOT : over(cx, y, cw, 18) ? Draw.CARD_HOT : Draw.CARD);
            Draw.rect(cx, y + 3, 2, 12, rc);
            Draw.text(f.opponent, cx + 8, y + 5, Draw.TEXT);
            Draw.text(GameMode.byName(f.mode).label, cx + 100, y + 5, Draw.LABEL);
            Draw.text(f.landed + "/" + f.taken + "  x" + f.bestCombo, cx + 190, y + 5, Draw.LABEL);
            Draw.right(df.format(new Date(f.time)), cx + cw - 8, y + 5, Draw.DIM);
            click(cx, y, cw, 18, new Runnable() { public void run() { selectedFight = selectedFight == idx ? -1 : idx; } });
            y += 20;
            if (open) y = fightDetail(y, f);
        }
        return y;
    }

    private int fightDetail(int y, FightRecord f) {
        String[] lines = {
                "Result: " + f.result.charAt(0) + f.result.substring(1).toLowerCase(Locale.ROOT) + "   Length: " + String.format(Locale.ROOT, "%.1fs", f.durationMs / 1000.0) + "   Server: " + f.server,
                "Hits " + f.landed + " landed, " + f.taken + " taken   Accuracy " + Math.round(f.accuracy() * 100) + "%   Swings into hit delay " + f.iframeSwings,
                String.format(Locale.ROOT, "Reach avg %.2f, max %.2f   Best combo %d   Longest combo on you %d", f.avgReach(), f.maxReach, f.bestCombo, f.longestTaken),
                "Crits " + f.crits + "   Sprint hits " + f.sprintHits + "   W-tap hits " + f.wTapHits + "   Block-hits " + f.blockHits + "   Jump resets " + f.resets,
                "First hits " + f.firstHits + " of " + f.exchanges + " exchanges   " + String.format(Locale.ROOT, "CPS %.1f", f.avgCps) + "   Health lost " + String.format(Locale.ROOT, "%.1f", f.healthLost / 2) + " hearts",
                "Rod " + f.rodHits + "/" + f.rodThrows + " (" + f.rodFollowUps + " followed up)   Bow " + f.arrowsHit + "/" + f.arrowsShot + "   Pots " + f.potsLanded + "/" + f.potsThrown + "   Heals " + f.heals + "   Blocks " + f.blocksPlaced,
        };
        int h = 8;
        for (String l : lines) h += Draw.wrappedHeight(l, cw - 16);
        int rows = (f.skills.size() + 1) / 2;
        h += rows * 11 + 6;
        Draw.round(cx + 4, y, cw - 4, h, 0xFF101720);
        int yy = y + 4;
        for (String l : lines) yy += Draw.wrapped(l, cx + 10, yy, cw - 16, Draw.LABEL);
        yy += 4;
        int i = 0;
        for (Map.Entry<String, Integer> e : f.skills.entrySet()) {
            String label;
            try { label = Skill.valueOf(e.getKey()).label; } catch (IllegalArgumentException ex) { continue; }
            int x = cx + 10 + (i % 2) * ((cw - 16) / 2);
            Draw.text(label, x, yy + (i / 2) * 11, Draw.TEXT);
            Draw.right(String.valueOf(e.getValue()), x + (cw - 16) / 2 - 10, yy + (i / 2) * 11, Draw.scoreColour(e.getValue()));
            i++;
        }
        return y + h + 4;
    }

    private int settings(int y) {
        final Config c = Config.get();
        y = toggle(y, "Auto sprint", "Sprints whenever you walk forward. Letting go of W still resets sprint, so W-taps work.", c.toggleSprint, new Runnable() { public void run() { c.toggleSprint = !c.toggleSprint; } });
        y = toggle(y, "Fullbright", "Maximum brightness everywhere.", c.fullbright, new Runnable() { public void run() { c.fullbright = !c.fullbright; } });
        y = toggle(y, "Your nametag in third person", "Shows your own name above your head in F5.", c.ownNametag, new Runnable() { public void run() { c.ownNametag = !c.ownNametag; } });
        y = toggle(y, "Skill tier on your nametag", "Your tier for the current mode, like HT3 | Name.", c.tierTag, new Runnable() { public void run() { c.tierTag = !c.tierTag; } });
        y = toggle(y, "Save fight logs", "Keeps every fight as a file in .minecraft/vantage-1.8.9/fights.", c.saveFights, new Runnable() { public void run() { c.saveFights = !c.saveFights; } });
        y = toggle(y, "Hide /locraw replies", "Vantage asks Hypixel which mode you're in; this hides the answer from chat.", c.hideLocraw, new Runnable() { public void run() { c.hideLocraw = !c.hideLocraw; } });
        y = slider(y, "Summary time", c.summarySeconds + "s", (c.summarySeconds - 3) / 12.0, new Drag() { public void at(double f) { c.summarySeconds = 3 + (int) Math.round(f * 12); } });
        y += 6;
        button(cx, y, 120, 16, confirmClear ? "Click again to delete" : "Delete all fight logs", new Runnable() {
            public void run() {
                if (confirmClear) { FightLog.clear(); confirmClear = false; } else confirmClear = true;
            }
        });
        button(cx + 126, y, 100, 16, "Open Vantage folder", new Runnable() { public void run() { open(Config.dir()); } });
        return y + 22;
    }

    // ------------------------------------------------------------------ widgets

    private int modeChips(int y) {
        int x = cx;
        for (final GameMode m : GameMode.values()) {
            int w = Draw.width(m.label) + 12;
            if (x + w > cx + cw) { x = cx; y += 16; }
            x = chip(x, y, m.label, m == viewMode, new Runnable() { public void run() { viewMode = m; } });
        }
        return y + 22;
    }

    private int chip(int x, int y, String label, boolean on, Runnable r) {
        int w = Draw.width(label) + 10;
        Draw.round(x, y, w, 14, on ? Draw.ACCENT : over(x, y, w, 14) ? Draw.CARD_HOT : Draw.CARD);
        Draw.text(label, x + 5, y + 3, on ? 0xFFFFFFFF : Draw.LABEL);
        click(x, y, w, 14, r);
        return x + w + 3;
    }

    private int toggle(int y, String label, String help, boolean on, Runnable flip) { return toggleW(y, cw, label, help, on, flip); }

    private int toggleW(int y, int w, String label, boolean on, Runnable flip) { return toggleW(y, w, label, null, on, flip); }

    private int toggleW(int y, int w, String label, String help, boolean on, final Runnable flip) {
        Draw.round(cx, y, w, 18, over(cx, y, w, 18) ? Draw.CARD_HOT : Draw.CARD);
        Draw.text(label, cx + 8, y + 5, Draw.TEXT);
        int sx = cx + w - 28;
        Draw.round(sx, y + 4, 20, 10, on ? Draw.ACCENT : Draw.OFF);
        Draw.rect(on ? sx + 11 : sx + 1, y + 5, 8, 8, 0xFFFFFFFF);
        click(cx, y, w, 18, new Runnable() { public void run() { flip.run(); Config.save(); } });
        if (help != null && over(cx, y, w, 18)) hoverHelp = help;
        return y + 20;
    }

    private int slider(int y, String label, String value, double frac, Drag d) { return sliderW(y, cw, label, value, frac, d); }

    private int sliderW(int y, int w, String label, String value, double frac, Drag d) {
        Draw.round(cx, y, w, 18, Draw.CARD);
        Draw.text(label, cx + 8, y + 5, Draw.TEXT);
        int bx = cx + 90, bw = w - 140;
        Draw.rect(bx, y + 8, bw, 2, Draw.OFF);
        int kx = bx + (int) Math.round(Math.max(0, Math.min(1, frac)) * bw);
        Draw.rect(bx, y + 8, kx - bx, 2, Draw.ACCENT);
        Draw.rect(kx - 2, y + 4, 4, 10, 0xFFFFFFFF);
        Draw.right(value, cx + w - 8, y + 5, Draw.LABEL);
        hits.add(new Hit(bx - 3, y, bw + 6, 18, null, d));
        return y + 20;
    }

    private int colours(int y, String label, int current, final Drag pick) {
        Draw.round(cx, y, cw, 18, Draw.CARD);
        Draw.text(label, cx + 8, y + 5, Draw.TEXT);
        for (int i = 0; i < COLOURS.length; i++) {
            final int idx = i;
            int x = cx + 90 + i * 16;
            if (COLOURS[i] == current) Draw.rect(x - 1, y + 2, 14, 14, 0xFFFFFFFF);
            Draw.rect(x, y + 3, 12, 12, COLOURS[i]);
            click(x, y + 3, 12, 12, new Runnable() { public void run() { pick.at(idx); Config.save(); } });
        }
        return y + 20;
    }

    private void button(int x, int y, int w, int h, String label, Runnable r) {
        Draw.round(x, y, w, h, over(x, y, w, h) ? Draw.ACCENT : Draw.CARD_HOT);
        Draw.centred(label, x + w / 2, y + (h - 8) / 2, Draw.TEXT);
        click(x, y, w, h, r);
    }

    private void click(int x, int y, int w, int h, Runnable r) { hits.add(new Hit(x, y, w, h, r, null)); }

    private boolean over(int x, int y, int w, int h) { return mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h; }

    private void tooltip(String s, int mx, int my) {
        List<String> lines = Draw.font().listFormattedStringToWidth(s, 200);
        int w = 0;
        for (String l : lines) w = Math.max(w, Draw.width(l));
        int x = Math.min(mx + 10, width - w - 12), y = Math.min(my + 10, height - lines.size() * 10 - 10);
        Draw.round(x - 4, y - 4, w + 8, lines.size() * 10 + 6, 0xF0151E2A);
        for (int i = 0; i < lines.size(); i++) Draw.text(lines.get(i), x, y + i * 10, Draw.TEXT);
    }

    private static void open(File dir) {
        try {
            java.awt.Desktop.getDesktop().open(dir);
        } catch (Throwable t) {
            try {
                org.lwjgl.Sys.openURL(dir.toURI().toString());
            } catch (Throwable ignored) {
                Vantage.LOG.warn("Couldn't open " + dir);
            }
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (button != 0) return;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!h.in(mx, my)) continue;
            if (h.drag != null) { dragging = h; h.drag.at(Math.max(0, Math.min(1, (mx - h.x) / (double) h.w))); }
            else h.click.run();
            mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.create(new net.minecraft.util.ResourceLocation("gui.button.press"), 1.0F));
            return;
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int d = Mouse.getEventDWheel();
        if (d != 0) scroll = Math.max(0, scroll - Integer.signum(d) * 20);
    }

    @Override
    public void onGuiClosed() { Config.save(); }

    @Override
    public boolean doesGuiPauseGame() { return false; }
}
