package vantage.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import vantage.badge.NickHider;

/** Every piece of text the game draws or measures passes through here: swap your name for your nick (see {@link NickHider}). */
@Mixin(StringDecomposer.class)
public abstract class NickTextMixin {
    @WrapMethod(method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z")
    private static boolean vantage$nick(String string, int offset, Style current, Style reset, FormattedCharSink sink, Operation<Boolean> original) {
        String s = string;
        if (offset == 0) {
            try {
                s = NickHider.apply(string);
            } catch (Throwable t) {
                s = string;
            }
        }
        return original.call(s, offset, current, reset, sink);
    }
}
