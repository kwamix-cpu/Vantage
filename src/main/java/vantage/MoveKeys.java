package vantage;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/**
 * Keeps held movement keys held. The game only learns a key is down from the press event, and anything that
 * drops all keys while you play (a screen flashing open, a focus blip, a server opening and closing a menu)
 * can leave W "let go" while you're still holding it, until you press it again. Each tick, with no screen
 * open and the window focused, a movement key that is physically held but not down in the game is put back
 * down. This is what the game itself does when a menu closes. It only ever presses keys you are holding;
 * releasing is left to the game, and toggle sprint / toggle sneak are never touched.
 */
public final class MoveKeys {
    private MoveKeys() {}

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || vantage.compat.Mc.screen() != null || !mc.isWindowActive()) return;
        Options o = mc.options;
        hold(mc, o.keyUp);
        hold(mc, o.keyDown);
        hold(mc, o.keyLeft);
        hold(mc, o.keyRight);
        hold(mc, o.keyJump);
        if (!o.toggleSprint().get()) hold(mc, o.keySprint);
        if (!o.toggleCrouch().get()) hold(mc, o.keyShift);
    }

    private static void hold(Minecraft mc, KeyMapping k) {
        if (k.isDown() || k.isUnbound()) return;
        InputConstants.Key key = InputConstants.getKey(k.saveString());
        if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() < 0) return;
        if (InputConstants.isKeyDown(mc.getWindow(), key.getValue())) k.setDown(true);
    }
}
