package lpctools.compact.ModMenu;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import fi.dy.masa.malilib.gui.GuiBase;
import lpctools.LPCTools;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.NonNull;

import static lpctools.generic.GenericConfigs.playClickSoundFromModMenu;
import static lpctools.tweaks.TweakConfigs.modMenuPlayClickSound;

public class ModMenu implements ModMenuApi {
    @Override public @NonNull ConfigScreenFactory<?> getModConfigScreenFactory() {
        return (screen) -> {
            GuiBase gui = LPCTools.page.get();
            gui.setParent(screen);
            if(playClickSoundFromModMenu.getAsBoolean() && !modMenuPlayClickSound.getAsBoolean())
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 1.0f));
            return gui;
        };
    }
}
