package vantage.data;

import vantage.Vantage;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * The one background thread for disk work (notebook, settings, arenas). Everything runs in the order
 * it was queued, so an arena is always written before it can be deleted and saves never overlap.
 * Nothing that touches the world or the game's objects may run here: only plain data and files.
 */
public final class Io {
    private static final ExecutorService EX = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Vantage IO");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private Io() {}

    public static void run(Runnable job) {
        EX.execute(() -> {
            try {
                job.run();
            } catch (Throwable t) {
                Vantage.LOG.warn("Background task failed", t);
            }
        });
    }

    public static <T> Future<T> submit(Callable<T> job) { return EX.submit(job); }

    /** Waits for everything queued so far (for shutdown). */
    public static boolean flush(long seconds) {
        try {
            EX.submit(() -> {}).get(seconds, TimeUnit.SECONDS);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
