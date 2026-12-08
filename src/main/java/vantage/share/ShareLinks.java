package vantage.share;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import vantage.Vantage;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.data.FightRecord;
import vantage.data.Store;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * Shareable links to the stats page: build, copy to the clipboard, and post in chat. Links open on
 * Vantage's own page on GitHub Pages (the docs/ folder of the Vantage repository) unless an address is
 * set with /vantage site.
 */
public final class ShareLinks {
    /** Served by GitHub Pages from docs/ on the main branch of github.com/kwamix-cpu/Vantage. */
    public static final String DEFAULT_PAGE = "https://kwamix-cpu.github.io/Vantage/";

    private ShareLinks() {}

    public static String pageUrl() {
        String own = ShareCodec.normalise(Prefs.Share.PAGE_URL.get());
        return own != null ? own : DEFAULT_PAGE;
    }

    /** Sets another page address ("default" or empty goes back to Vantage's page); returns the address in use. */
    public static String setPageUrl(String raw) {
        String r = raw == null ? "" : raw.replace("\"", "").trim();
        String clean = r.equalsIgnoreCase("default") ? null : ShareCodec.normalise(r);
        Prefs.Share.PAGE_URL.set(clean == null ? "" : clean);
        Settings.save();
        return pageUrl();
    }

    private static String you() {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player != null) return mc.player.getName().getString();
            return mc.getUser().getName();
        } catch (Throwable t) {
            return "";
        }
    }

    public static String fight(FightRecord r) { return ShareCodec.fightLink(pageUrl(), you(), r, vantage.combat.JumpResets.windowStartMs(), vantage.combat.JumpResets.windowMs()); }

    /** Overall stats: this session only, or every saved fight. */
    public static String stats(boolean sessionOnly) {
        List<FightRecord> list = new ArrayList<>();
        for (FightRecord f : Store.fights()) if (!sessionOnly || f.start >= Store.SESSION_START) list.add(f);
        return ShareCodec.statsLink(pageUrl(), you(), list, sessionOnly ? "This session" : "All fights",
                vantage.combat.JumpResets.windowStartMs(), vantage.combat.JumpResets.windowMs());
    }

    /** Copies the link and posts it in chat as a clickable line. Returns false if there was no link. */
    public static boolean share(String link, String what) {
        Minecraft mc = Minecraft.getInstance();
        if (link == null) return false;
        try {
            mc.keyboardHandler.setClipboard(link);
        } catch (Throwable ignored) {
        }
        MutableComponent open = Component.literal("§d§n[open]");
        try {
            open = open.withStyle(s -> s.withClickEvent(new ClickEvent.OpenUrl(URI.create(link))));
        } catch (Throwable t) {
            Vantage.LOG.debug("link click event failed", t);
        }
        say(mc, Component.literal("§5[Vantage] §f" + what + " link copied (" + link.length() + " characters). ").append(open));
        return true;
    }

    private static void say(Minecraft mc, Component c) {
        if (mc.player != null) mc.player.displayClientMessage(c, false);
    }
}
