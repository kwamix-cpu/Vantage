package vantage.hud;

import vantage.ui.Theme;

/** How long you've been in this world or server. Idea from EvergreenHUD; written for Vantage. */
public final class PlayTime extends InfoLine {
    PlayTime() { super("playtime", "Play time", "How long you've been on this server or world", 8, -42); }

    @Override public Theme.Icon icon() { return Theme.Icon.PLAY; }

    @Override String label() { return "Playing"; }

    @Override String template() { return "00:00:00"; }

    @Override String value(boolean p) {
        long s;
        if (p) s = 3 * 60 * 60 + 25 * 60 + 7;
        else {
            long since = vantage.tweaks.Tweaks.joinedAt();
            if (since <= 0) return null;
            s = (System.currentTimeMillis() - since) / 1000;
        }
        return String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }
}
