package io.github.zeynuks.battleevents.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.zeynuks.battleevents.client.gui.BattleEventsConfigScreen;

public class BattleEventsModMenuIntegration implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return BattleEventsConfigScreen::new;
    }
}
