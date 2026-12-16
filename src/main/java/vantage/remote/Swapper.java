package vantage.remote;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

/**
 * Swaps the Vantage jar for a downloaded update after Minecraft has closed. Started by {@link Updater} as its own
 * small Java process (from a copy of the jar, so the jar it replaces isn't in use), because Windows won't let a
 * running game's mod jar be deleted. Plain Java only: no Minecraft or Fabric classes are on its classpath.
 *
 * <p>Args: game pid, old jar, downloaded jar, new jar's path in the mods folder.
 */
public final class Swapper {
    private Swapper() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 4) return;
        long pid = Long.parseLong(args[0]);
        Path old = Path.of(args[1]), download = Path.of(args[2]), target = Path.of(args[3]);
        // wait for the game to close (up to two minutes), then a moment for Windows to let go of the files
        ProcessHandle.of(pid).ifPresent(h -> {
            try {
                h.onExit().get(120, TimeUnit.SECONDS);
            } catch (Exception ignored) {
            }
        });
        Thread.sleep(1500);
        if (!Files.isRegularFile(download)) return;
        Path part = target.resolveSibling(target.getFileName() + ".part"); // Fabric only loads .jar files
        Files.copy(download, part, StandardCopyOption.REPLACE_EXISTING);
        // the old jar has to go first: two Vantage jars in mods/ would stop the game from starting
        boolean gone = false;
        for (int i = 0; i < 60 && !gone; i++) {
            try {
                Files.deleteIfExists(old);
                gone = true;
            } catch (Exception e) {
                Thread.sleep(1000);
            }
        }
        if (!gone) {
            Files.deleteIfExists(part); // keep the old version; Vantage tries again next time
            System.out.println("couldn't remove " + old + ", update left for next time");
            return;
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        Files.deleteIfExists(download);
        System.out.println("installed " + target);
    }
}
