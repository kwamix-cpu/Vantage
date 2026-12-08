package vantage.replay;

import java.nio.file.Path;

/**
 * Opens a folder or file with the system's default app. (This class used to also save fights as offline
 * HTML pages; that was removed in 1.3, since the 3D replay and the shareable stats link cover it.)
 */
public final class FightExport {
    private FightExport() {}

    /** Opens a file with the system's default app, through Minecraft's platform helper. */
    public static boolean open(Path file) {
        try {
            net.minecraft.util.Util.getPlatform().openPath(file);
            return true;
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("could not open {}", file, t);
        }
        return false;
    }
}
