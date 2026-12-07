package vantage.replay;

import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Theme;
import vantage.config.Prefs;
import vantage.combat.HitQuality;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Shares a fight as one self-contained HTML page (stats, timeline, aim, top-down replay). The page
 * works offline and needs no server: send the file to anyone and they open it in a browser.
 */
public final class FightExport {
    private static final Gson GSON = new Gson();
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault());

    private FightExport() {}

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("vantage").resolve("exports");
    }

    public static Path export(FightRecord r) throws Exception {
        String tpl;
        try (InputStream in = FightExport.class.getResourceAsStream("/assets/vantage/viewer.html")) {
            if (in == null) throw new IllegalStateException("viewer.html missing from the jar");
            tpl = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        JsonObject data = GSON.toJsonTree(r).getAsJsonObject();
        // Never share where the fight happened or who the opponent is beyond their name
        for (String k : new String[]{"dimension", "originX", "originY", "originZ", "opponentUuid", "arena", "extras"}) data.remove(k);
        JsonArray tiers = new JsonArray();
        for (HitQuality q : HitQuality.values()) {
            JsonObject t = new JsonObject();
            t.addProperty("label", q.label);
            t.addProperty("color", String.format("#%06x", q.color() & 0xFFFFFF));
            tiers.add(t);
        }
        data.add("tiers", tiers);
        // "</" would end the <script> block early; JSON allows "<\/" as the same text
        String json = GSON.toJson(data).replace("</", "<\\/");
        String html = tpl.replace("\"__FIGHT_DATA__\"", json);

        String safeName = r.opponent.replaceAll("[^A-Za-z0-9_-]", "_");
        Path file = dir().resolve("fight-" + STAMP.format(Instant.ofEpochMilli(r.start)) + "-" + safeName + ".html");
        Files.createDirectories(file.getParent());
        Files.writeString(file, html);
        return file;
    }

    /** Writes the page, opens it in the browser, and copies its path to the clipboard. */
    public static void exportAndOpen(FightRecord r) {
        Minecraft mc = Minecraft.getInstance();
        try {
            Path file = export(r);
            String path = file.toAbsolutePath().toString();
            try {
                mc.keyboardHandler.setClipboard(path);
            } catch (Throwable ignored) {
            }
            boolean opened = open(file);
            say(mc, "\u00a75[Vantage] \u00a7fSaved fight page" + (opened ? " and opened it" : "")
                    + ". \u00a77Path copied: " + file.getFileName());
        } catch (Throwable t) {
            vantage.Vantage.LOG.warn("Fight export failed", t);
            say(mc, "\u00a7c[Vantage] Could not export the fight (see latest.log)");
        }
    }

    /** Opens a file with the system's default app, through Minecraft's platform helper. */
    public static boolean open(Path file) {
        for (String cls : new String[]{"net.minecraft.util.Util", "net.minecraft.Util"}) {
            try {
                Object platform = Class.forName(cls).getMethod("getPlatform").invoke(null);
                for (Method m : platform.getClass().getMethods()) {
                    if (m.getParameterCount() != 1) continue;
                    Class<?> p = m.getParameterTypes()[0];
                    if (m.getName().equals("openPath") && p == Path.class) { m.invoke(platform, file); return true; }
                    if (m.getName().equals("openFile") && p == java.io.File.class) { m.invoke(platform, file.toFile()); return true; }
                    if (m.getName().equals("openUri") && p == URI.class) { m.invoke(platform, file.toUri()); return true; }
                }
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static void say(Minecraft mc, String msg) {
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal(msg));
    }
}
