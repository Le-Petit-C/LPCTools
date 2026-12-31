package lpctools.lpcfymasaapi;

import com.google.gson.JsonElement;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigResettable;
import fi.dy.masa.malilib.config.options.ConfigDouble;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.ConfigListConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.MutableConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigBase;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static lpctools.mixinInterfaces.MASAMixins.MuteMASAConfigMinMaxMixin.*;

public interface LPCConfigUtils {
    static double muteMaxValue(ConfigDouble config, double value){
        return ((MuteMASAConfigMinMaxDouble)config).lPCTools$setMax(value);
    }
    static double muteMinValue(ConfigDouble config, double value){
        return ((MuteMASAConfigMinMaxDouble)config).lPCTools$setMin(value);
    }
    static int muteMaxValue(ConfigInteger config, int value){
        return ((MuteMASAConfigMinMaxInteger)config).lPCTools$setMax(value);
    }
    static int muteMinValue(ConfigInteger config, int value){
        return ((MuteMASAConfigMinMaxInteger)config).lPCTools$setMin(value);
    }
    static void warnFailedLoadingConfig(String configKey, @NotNull JsonElement element){
        LPCAPIInit.LOGGER.warn("Failed to set config value for '{}' from the JSON element '{}'", configKey, element);
    }
    static void warnFailedLoadingConfig(Component configKey, @NotNull JsonElement element){
        warnFailedLoadingConfig(configKey == null ? null : configKey.getString(), element);
    }
    static void warnFailedLoadingConfig(ILPCConfigBase configThis, @NotNull JsonElement element){
        warnFailedLoadingConfig(configThis.getNameKey(), element);
    }
    static int calculateTextButtonWidth(String str, Font textRenderer, int barHeight){
		return (int)Math.round((textRenderer.width(str) + ((barHeight - textRenderer.lineHeight) * 1.414213562)) / 2) * 2;
    }

    static List<String> resolveFilterStrings(@Nullable IConfigBase config, List<String> original) {
        if (!(config instanceof ConfigListConfig.MutableConfigOption<?>)
            && !(config instanceof MutableConfig.MutableConfigOption<?>)) {
            return original;
        }
        ArrayList<String> result = new ArrayList<>();
        IConfigBase current = config;
        while (current != null) {
            addNonBlankFilterStrings(current, result);
            if (current instanceof ConfigListConfig.MutableConfigOption<?> option) {
                current = option.parent;
            } else if (current instanceof MutableConfig.MutableConfigOption<?> option) {
                current = option.parent;
            } else {
                break;
            }
        }
        return result.isEmpty() ? original : result;
    }

    private static void addNonBlankFilterStrings(IConfigBase config, List<String> target) {
        String name = config.getName();
        if (name != null && !name.isBlank()) {
            String lowerName = name.toLowerCase();
            if (!target.contains(lowerName)) target.add(lowerName);
        }
        String displayName = config.getConfigGuiDisplayName();
        if (displayName != null && !displayName.isBlank()) {
            String lowerDisplay = displayName.trim().toLowerCase();
            if (!target.contains(lowerDisplay)) target.add(lowerDisplay);
        }
        if (config instanceof IConfigResettable resettable && resettable.isModified()) {
            if (!target.contains("modified")) target.add("modified");
        }
    }
}
