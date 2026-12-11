package vantage.tweaks;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import vantage.config.Prefs;

/**
 * Stacks a chat message that repeats the one before it: the old line goes and the new one shows
 * "(x2)", "(x3)" and so on. Idea from Polyfrost's Chatting; written for Vantage.
 */
public final class ChatStack {
    private ChatStack() {}

    private static String lastText;
    private static Component lastShown;
    private static int count = 1;

    /**
     * Called as a message is added. newest is what's at the top of chat now (null when empty).
     * Returns the message to add, and whether the newest line should be removed first.
     */
    public static Component stack(Component incoming, Component newest, Runnable removeNewest) {
        if (!Prefs.Tweaks.STACK_CHAT.on() || incoming == null) {
            lastText = null;
            return incoming;
        }
        String text = incoming.getString();
        if (text.isBlank()) {
            lastText = null;
            return incoming;
        }
        if (text.equals(lastText) && newest != null && newest == lastShown) {
            removeNewest.run();
            count++;
            Component out = incoming.copy().append(Component.literal(" (x" + count + ")").withStyle(ChatFormatting.GRAY));
            lastShown = out;
            return out;
        }
        lastText = text;
        count = 1;
        lastShown = incoming;
        return incoming;
    }
}
