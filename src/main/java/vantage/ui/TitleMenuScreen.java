package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import vantage.Vantage;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.compat.VScreen;
import vantage.config.Prefs;

import java.util.ArrayList;
import java.util.List;

/**
 * Vantage's own main menu, brought over from Vantage Client: a dark panel on the left with the logo and the
 * usual buttons over Minecraft's panorama. It replaces the title screen while Appearance > Custom main menu
 * is on; the Vanilla menu button in the corner opens Minecraft's own title screen once.
 */
public final class TitleMenuScreen extends VScreen {
    /** True while the Vanilla menu button opens Minecraft's title screen, so it isn't swapped back. */
    public static boolean openingVanilla;

    /** Whether a title screen that is about to open should become this one instead. */
    public static boolean replaces(Object screen) {
        return screen instanceof TitleScreen && !openingVanilla && Prefs.Appearance.TITLE_MENU.on();
    }

    private record Button(String label, boolean primary, Runnable action, int x, int y, int w, int h) {
        boolean over(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    private final List<Button> buttons = new ArrayList<>();
    private final float[] hover = new float[8];
    private Button vanilla;
    private long openedAt;

    public TitleMenuScreen() { super(Component.literal("Vantage")); }

    @Override
    protected void init() {
        if (openedAt == 0) openedAt = System.currentTimeMillis();
        buttons.clear();
        int bw = 170, bh = 22, gap = 6;
        int x = left();
        int y = height / 2 - 40;
        buttons.add(new Button("Singleplayer", true, () -> Mc.setScreen(new SelectWorldScreen(this)), x, y, bw, bh));
        y += bh + gap;
        buttons.add(new Button("Multiplayer", false, () -> Mc.setScreen(new JoinMultiplayerScreen(this)), x, y, bw, bh));
        y += bh + gap;
        buttons.add(new Button("Options", false, () -> Mc.setScreen(Mc.optionsScreen(this)), x, y, bw, bh));
        y += bh + gap;
        buttons.add(new Button("Vantage", false, () -> Mc.setScreen(new MenuScreen(this)), x, y, bw, bh));
        y += bh + gap;
        buttons.add(new Button("Quit Game", false, () -> Minecraft.getInstance().stop(), x, y, bw, bh));
        vanilla = new Button("Vanilla menu", false, () -> {
            openingVanilla = true;
            try {
                Mc.setScreen(new TitleScreen());
            } finally {
                openingVanilla = false;
            }
        }, width - 96, height - 28, 88, 20);
    }

    private int left() { return Math.max(30, width / 10); }

    @Override
    protected void draw(Gfx g, int mx, int my, float delta) {
        Font font = Minecraft.getInstance().font;
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 350f);
        t = 1f - (1f - t) * (1f - t) * (1f - t); // ease out
        int left = left();

        // the panel behind the buttons, fading out to the right
        int panelR = left + 220;
        g.fill(0, 0, panelR, height, 0xC00C1219);
        for (int i = 0; i < 40; i += 2) g.fill(panelR + i, 0, panelR + i + 2, height, Theme.alpha(0x0C1219, Math.round(0xC0 * (1f - (i + 1) / 40f))));

        int titleY = height / 2 - 102;
        int slide = Math.round((1f - t) * 20f);
        int logoSize = 40;
        Logo.draw(g, left, titleY - 4 - slide, logoSize, t);
        int tx = left + Logo.widthFor(logoSize) + 8;
        g.push();
        g.translate(tx, titleY - slide);
        g.scale(3f, 3f);
        g.text(font, "VANTAGE", 0, 0, Theme.alpha(Theme.accent(), Math.round(255 * t)), true);
        g.pop();
        Theme.text(g, font, "PvP Client", tx + 2, titleY + 28 - slide, Theme.alpha(Theme.LABEL, Math.max(4, Math.round(255 * t))));
        g.fill(tx + 2, titleY + 40 - slide, tx + 52, titleY + 41 - slide, Theme.accent());

        for (int i = 0; i < buttons.size(); i++) drawButton(g, font, buttons.get(i), i, mx, my);
        drawButton(g, font, vanilla, hover.length - 1, mx, my);

        String info = "Minecraft " + Mc.minecraftVersion() + "  |  Vantage " + Vantage.VERSION.split("\\+")[0];
        Theme.text(g, font, info, 8, height - 14, 0xA0FFFFFF);
    }

    private void drawButton(Gfx g, Font font, Button b, int slot, int mx, int my) {
        float target = b.over(mx, my) ? 1f : 0f;
        hover[slot] += (target - hover[slot]) * (Prefs.Appearance.ANIMATIONS.on() ? 0.25f : 1f);
        float h = hover[slot];
        if (b.primary()) {
            int a = Theme.mix(Theme.accent(), 0xFFFFFFFF, 0.2f * h);
            Theme.gradientBox(g, b.x(), b.y(), b.w(), b.h(), a, Theme.mix(a, Theme.ACCENT2, 0.35f));
        } else {
            Theme.box(g, b.x(), b.y(), b.w(), b.h(), Theme.mix(0xE6131B26, 0xF01C2735, h));
            int barW = Math.round((b.w() - 8) * h);
            if (barW > 0) g.fill(b.x() + (b.w() - barW) / 2, b.y() + b.h() - 2, b.x() + (b.w() + barW) / 2, b.y() + b.h() - 1, Theme.accent());
        }
        Theme.centered(g, font, b.label(), b.x() + b.w() / 2, b.y() + (b.h() - 8) / 2, b.primary() ? 0xFFFFFFFF : Theme.TEXT);
    }

    @Override
    protected boolean onClick(double mx, double my, int button, boolean doubled) {
        if (button != 0) return false;
        for (Button b : buttons) if (b.over(mx, my)) { Widget.clickSound(); b.action().run(); return true; }
        if (vanilla != null && vanilla.over(mx, my)) { Widget.clickSound(); vanilla.action().run(); return true; }
        return false;
    }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override public boolean isPauseScreen() { return false; }
}
