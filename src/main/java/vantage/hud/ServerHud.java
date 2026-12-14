package vantage.hud;

import net.minecraft.client.Minecraft;
import vantage.ui.Theme;

/** The server you're on. Idea from EvergreenHUD; written for Vantage. */
public final class ServerHud extends InfoLine {
    ServerHud() { super("server", "Server", "The address of the server you're playing on", 8, -24); }

    @Override public Theme.Icon icon() { return Theme.Icon.PEOPLE; }

    @Override String label() { return "Server"; }

    @Override String template() { return "play.example.net"; }

    @Override String value(boolean p) {
        if (p) return "play.example.net";
        Minecraft mc = Minecraft.getInstance();
        if (mc.hasSingleplayerServer()) return "Singleplayer";
        var s = mc.getCurrentServer();
        return s == null ? "-" : s.ip;
    }
}
