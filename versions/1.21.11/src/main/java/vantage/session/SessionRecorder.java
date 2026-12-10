package vantage.session;

import net.minecraft.client.Minecraft;

/** Whole-session recording is only in the 26.2 build for now; on 1.21.11 nothing is recorded. */
public final class SessionRecorder {
    public static final int T_CONFIG = 0, T_PLAY = 1;

    private SessionRecorder() {}

    public static boolean recording() { return false; }

    public static long elapsedMs() { return 0; }

    public static long bytes() { return 0; }

    public static java.nio.file.Path recordingDir() { return null; }

    public static void marker(int kind, String text) {}

    public static void tick(Minecraft mc) {}

    public static void stop() {}

    public static void shutdown() {}
}
