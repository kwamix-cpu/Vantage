package vantage.replay;

import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Path;

/**
 * Opens a folder or file with the system's default app. (This class used to also save fights as offline
 * HTML pages; that was removed in 1.3, since the 3D replay and the shareable stats link cover it.)
 */
public final class FightExport {
    private FightExport() {}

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
}
