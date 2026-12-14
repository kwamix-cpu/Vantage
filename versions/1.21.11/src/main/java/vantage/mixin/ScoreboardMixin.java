package vantage.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.chat.numbers.NumberFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import vantage.config.Prefs;

/** Hides the red numbers on the sidebar scoreboard (Tweaks page). */
@Mixin(Gui.class)
public abstract class ScoreboardMixin {
    @ModifyVariable(method = "displayScoreboardSidebar", at = @At("STORE"), require = 0)
    private NumberFormat vantage$hideScores(NumberFormat format) {
        return Prefs.Tweaks.HIDE_SCORES.on() ? BlankFormat.INSTANCE : format;
    }
}
