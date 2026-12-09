package vantage.session;

import net.minecraft.client.Minecraft;

/** Whole-session replays are only in the 26.2 build for now. */
public final class SessionPlayer {
    public static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1f, 2f, 4f, 8f};

    public final SessionInfo info = new SessionInfo();
    public boolean paused;
    public int speedIdx = 3;

    private SessionPlayer() {}

    public static SessionPlayer active() { return null; }

    public static String open(SessionInfo info, long startAt) { return "Session replays need the Minecraft 26.2 build of Vantage for now."; }

    public static void tick(Minecraft mc) {}

    public long clock() { return 0; }

    public long duration() { return 0; }

    public boolean skipping() { return false; }

    public long target() { return -1; }

    public float speed() { return 1; }

    public void say(String s) {}

    public String status() { return null; }

    public void seek(long t) {}

    public void togglePause() {}

    public void exit() {}

    public void nextPlayer() {}

    public void freeCamera() {}

    public String watching() { return null; }
}
