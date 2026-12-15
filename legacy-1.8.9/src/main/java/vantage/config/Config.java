package vantage.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every Vantage setting, saved as JSON in .minecraft/vantage-1.8.9/config.json. Fields are read straight from
 * {@link #get()}; call {@link #save()} after changing one.
 */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance;

    // HUD: on/off and position (fraction of the screen, 0..1) per module id
    public Map<String, Boolean> hudOn = new LinkedHashMap<String, Boolean>();
    public Map<String, double[]> hudPos = new LinkedHashMap<String, double[]>();
    public float hudScale = 1.0f;
    public boolean hudBackground = true;
    public int accent = 0xFF5B8CFF;

    // Crosshair
    public boolean crosshairOn = true;
    public int crosshairShape = 0;        // see Crosshair.SHAPES
    public int crosshairSize = 5;
    public int crosshairGap = 2;
    public int crosshairThickness = 1;
    public boolean crosshairDot = false;
    public boolean crosshairOutline = true;
    public int crosshairColour = 0xFFFFFFFF;
    public boolean crosshairTargetColour = true;
    public int crosshairTarget = 0xFFFF5A5F;
    public boolean crosshairThirdPerson = false;

    // Coach
    public boolean coachOn = true;
    public boolean coachLive = true;
    public boolean autoMode = true;
    public String mode = "CLASSIC";
    public boolean fightSummary = true;
    public int summarySeconds = 8;

    // Fights
    public boolean saveFights = true;

    // Tweaks
    public boolean toggleSprint = false;
    public boolean fullbright = false;
    public boolean ownNametag = true;
    public boolean tierTag = true;
    public boolean hideLocraw = true;

    private Config() {}

    public static File dir() {
        File d = new File(Minecraft.getMinecraft().mcDataDir, "vantage-1.8.9");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static Config get() {
        if (instance == null) load();
        return instance;
    }

    public static void load() {
        File f = new File(dir(), "config.json");
        Config c = null;
        if (f.exists()) {
            try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                c = GSON.fromJson(r, Config.class);
            } catch (Exception e) {
                vantage.Vantage.LOG.warn("Couldn't read Vantage config, using defaults", e);
            }
        }
        instance = c != null ? c : new Config();
        if (instance.hudOn == null) instance.hudOn = new LinkedHashMap<String, Boolean>();
        if (instance.hudPos == null) instance.hudPos = new LinkedHashMap<String, double[]>();
    }

    public static void save() {
        if (instance == null) return;
        File f = new File(dir(), "config.json");
        File tmp = new File(dir(), "config.json.tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            GSON.toJson(instance, w);
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Couldn't save Vantage config", e);
            return;
        }
        if (f.exists()) f.delete();
        tmp.renameTo(f);
    }
}
