package vantage.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vantage.tweaks.ChatStack;

import java.util.List;

/** Stacks repeated chat messages (Tweaks page). */
@Mixin(ChatComponent.class)
public abstract class ChatStackMixin {
    @Shadow @Final private List<GuiMessage> allMessages;

    @Shadow private void refreshTrimmedMessages() {}

    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private Component vantage$stack(Component message) {
        Component newest = allMessages.isEmpty() ? null : allMessages.get(0).content();
        return ChatStack.stack(message, newest, () -> {
            allMessages.remove(0);
            refreshTrimmedMessages();
        });
    }
}
