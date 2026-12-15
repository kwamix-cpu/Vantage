package vantage.hud;

import vantage.config.Config;

/** One movable HUD element. Draws at 0,0 (the HUD translates and scales) and reports its size. */
public abstract class HudModule {
    public final String id, name;
    final double defX, defY;
    final boolean defOn;
    int w = 40, h = 10;  // last drawn size, unscaled

    protected HudModule(String id, String name, double defX, double defY, boolean defOn) {
        this.id = id;
        this.name = name;
        this.defX = defX;
        this.defY = defY;
        this.defOn = defOn;
    }

    public boolean on() {
        Boolean b = Config.get().hudOn.get(id);
        return b == null ? defOn : b;
    }

    public void setOn(boolean v) {
        Config.get().hudOn.put(id, v);
        Config.save();
    }

    public double x() { double[] p = Config.get().hudPos.get(id); return p == null ? defX : p[0]; }

    public double y() { double[] p = Config.get().hudPos.get(id); return p == null ? defY : p[1]; }

    public void move(double x, double y) { Config.get().hudPos.put(id, new double[]{x, y}); }

    public void reset() { Config.get().hudPos.remove(id); }

    /** Whether there is anything to show right now (outside the editor). */
    public boolean visible() { return true; }

    /** Draws the module at 0,0 and returns {width, height}. In the editor, show sample content when empty. */
    public abstract int[] draw(boolean editor);
}
