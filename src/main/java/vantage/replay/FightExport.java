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
        return vantage.compat.Mc.openPath(file);
    }
}
