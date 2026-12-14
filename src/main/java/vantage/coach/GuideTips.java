package vantage.coach;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Guide content from assets/vantage/coach/guides.txt (1.3.3-beta.11 on): techniques, advice and strategy per
 * gamemode, added on top of what CoachMode and ModeTips list. Kept in a text file so more guides can be added
 * without touching code; see the file's header for the format.
 */
final class GuideTips {
    private GuideTips() {}

    private static final String FILE = "/assets/vantage/coach/guides.txt";
    /** "MODE kind" to lines. */
    private static Map<String, List<String>> table;

    private static synchronized Map<String, List<String>> table() {
        if (table != null) return table;
        Map<String, List<String>> t = new HashMap<>();
        try (InputStream in = GuideTips.class.getResourceAsStream(FILE)) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                List<List<String>> into = new ArrayList<>();
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.strip();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    if (line.startsWith("[") && line.endsWith("]")) {
                        into.clear();
                        String[] head = line.substring(1, line.length() - 1).trim().split("\\s+");
                        if (head.length != 2) continue;
                        for (String mode : head[0].split(",")) {
                            into.add(t.computeIfAbsent(mode.trim().toUpperCase(java.util.Locale.ROOT) + " " + head[1].toLowerCase(java.util.Locale.ROOT),
                                    k -> new ArrayList<>()));
                        }
                        continue;
                    }
                    for (List<String> l : into) l.add(line);
                }
            }
        } catch (Throwable e) {
            vantage.Vantage.LOG.warn("Couldn't read the coach guides", e);
        }
        table = t;
        return t;
    }

    private static String[] get(String mode, String kind) {
        List<String> out = new ArrayList<>(table().getOrDefault(mode + " " + kind, List.of()));
        out.addAll(table().getOrDefault("ALL " + kind, List.of()));
        return out.toArray(new String[0]);
    }

    static String[] techniques(String mode) { return get(mode, "techniques"); }

    static String[] advice(String mode) { return get(mode, "advice"); }

    static String[] strategy(String mode) { return get(mode, "strategy"); }
}
