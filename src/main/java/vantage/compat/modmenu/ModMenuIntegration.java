package vantage.compat.modmenu;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import vantage.ui.MenuScreen;

/**
 * Mod Menu support: its config button opens Vantage's menu, and closing the menu goes back to
 * Mod Menu's list. Fabric only loads this class when Mod Menu is installed and asks for it.
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return MenuScreen::new;
    }
}
