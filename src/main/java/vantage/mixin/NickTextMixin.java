package vantage.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vantage.badge.NickHider;
import vantage.config.Prefs;

/**
 * Every piece of text the game draws or measures passes through here: swap your name for your nick (see {@link NickHider}).
 * A plain argument swap, so with the nick hider off this costs one check and nothing is allocated (it used to wrap
 * the whole method, which made an object for every string drawn).
 */
@Mixin(StringDecomposer.class)
public abstract class NickTextMixin {
    @ModifyVariable(method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static String vantage$nick(String string, @Local(argsOnly = true, ordinal = 0) int offset) {
        if (offset != 0 || !Prefs.Tweaks.NICK_HIDER.on()) return string;
        try {
            return NickHider.apply(string);
        } catch (Throwable t) {
            return string;
        }
    }
}
