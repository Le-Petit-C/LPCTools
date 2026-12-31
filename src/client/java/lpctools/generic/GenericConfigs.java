package lpctools.generic;

import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import lpctools.generic.async.AsyncLimitParams;
import lpctools.lpcfymasaapi.LPCConfigList;
import lpctools.lpcfymasaapi.configButtons.derivedConfigs.ArrayOptionListConfig;
import lpctools.lpcfymasaapi.configButtons.derivedConfigs.ConfigOpenGuiConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.DoubleConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.HotkeyConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.*;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.BooleanConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.IntegerConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCValueChangeCallback;
import lpctools.lpcfymasaapi.render.instance.PcieBandwidthDetector;
import lpctools.util.CachedSupplier;
import lpctools.util.inGame.HasCommandMethod;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

import static lpctools.LPCTools.*;
import static lpctools.generic.GenericData.*;
import static lpctools.generic.GenericRegistry.*;
import static lpctools.lpcfymasaapi.LPCConfigStatics.*;

//TODO:生成条件：不检测脚下方块（蝙蝠）
//TODO:生成条件：天空光照/方块光照切换
//TODO:Shadow Config

public class GenericConfigs {
    private static final ILPCValueChangeCallback runSpawnConditionChanged = SPAWN_CONDITION_CHANGED.runner()::onSpawnConditionChanged;
    public static final LPCConfigList generic = new LPCConfigList(page, "generic");
    static {listStack.push(generic);}
    @SuppressWarnings("unused")
    public static final ConfigOpenGuiConfig configOpenGuiConfig = addConfigOpenGuiConfig("Z,C");
    public static final BooleanConfig pauseOnConfigPage = addBooleanConfig("pauseOnConfigPage", false);
    static {pauseOnConfigPage.setValueChangeCallback(()->pauseOnConfigPage.getPage().shouldPause = pauseOnConfigPage.getAsBoolean());}
    public static final IntegerConfig labelButtonDistance = addIntegerConfig("labelButtonDistance", 10, 0, 100);
    public static final IntegerConfig indentAll = addIntegerConfig("indentAll", 0, 0, 100);
    public static final IntegerConfig indentSpaces = addIntegerConfig("indentSpaces", 4, 0, 20);
    public static final IntegerConfig indentShift = addIntegerConfig("indentShift", 0, 0, 100);
    public static final BooleanConfig useLabelIndent = addBooleanConfig("useLabelIndent", false);
    static {useLabelIndent.setValueChangeCallback(()-> useLabelIndent.getPage().markNeedUpdate());}
    public static final IntegerConfig spawnLightLevelLimit = addIntegerConfig("spawnLightLevelLimit", 0, 0, 15, runSpawnConditionChanged);
    public static final BooleanConfig liquidPlacesAsCanSpawn = addBooleanConfig("liquidPlacesAsCanSpawn", false, runSpawnConditionChanged);
    public static final BlockListConfig extraSpawnBlocks = addBlockListConfig("extraSpawnBlocks", defaultExtraSpawnBlocks, runSpawnConditionChanged);
    public static final BlockListConfig extraNoSpawnBlocks = addBlockListConfig("extraNoSpawnBlocks", defaultExtraNoSpawnBlocks, runSpawnConditionChanged);
    public static final Vector3dConfig hitBoxRequirement = addConfigEx(list->new Vector3dConfig(list, "hitBoxRequirement", new Vec3(Zombie.DEFAULT_BB_WIDTH, Zombie.DEFAULT_BB_HEIGHT, Zombie.DEFAULT_BB_WIDTH), GenericConfigs::hitBoxCallback));

    // 这玩意缩进不正常，也许需要一次重构解决
    public static final ShadowConfigListConfig.ShadowConfigListTemplate spawnConfigsShadowList = new ShadowConfigListConfig.ShadowConfigListTemplate(generic, "spawnConfigsShadowList");
    static { spawnConfigsShadowList.addConfigs(spawnLightLevelLimit, liquidPlacesAsCanSpawn, extraSpawnBlocks, extraNoSpawnBlocks, hitBoxRequirement); }

    public static final BooleanConfig reachDistanceAlwaysUnlimited = addBooleanConfig("reachDistanceAlwaysUnlimited", false);
    public static final BooleanConfig playClickSoundFromModMenu = addBooleanConfig("playClickSoundFromModMenu", false);
    public static final HotkeyConfig horizontalScrollButton = addHotkeyConfig("horizontalScrollKey",
        KeybindSettings.create(KeybindSettings.Context.GUI, KeyAction.BOTH, true, false, false, false), null, null);
    static {addConfig(SelectionScreenConfigs.selectionScreenConfigs);}
    @SuppressWarnings("unused")
    public static final ButtonConfig clearLPCToolsCache = addButtonConfig("clearLPCToolsCache", (b, m)->CachedSupplier.clearAllCache());
    public static final DoubleConfig updateMillisLimitPerFrame = addDoubleConfig("updateMillisLimitPerFrame", 2, 0.5, 1000, UpdateTimer::notifyLimitConfigChanged);
    // 默认值取探测到的本机 GPU PCIe 链路理论带宽（GB/s）；注册配置时探测一次，之后由配置系统保存/覆盖
    public static final DoubleConfig estimatedUploadBandwidthGBps = addDoubleConfig("estimatedUploadBandwidthGBps", detectedUploadBandwidthGBps(), 0.001, 100000);
    public static final UniqueIntegerConfig maxCommandLength = addConfigEx(l->new UniqueIntegerConfig(l, "maxCommandLength", 32767, 0, Integer.MAX_VALUE, null));
    public static final ArrayOptionListConfig<HasCommandMethod> hasCommandMethod = addArrayOptionListConfig("hasCommandMethod");
    static {
        for(HasCommandMethod method : HasCommandMethod.values())
            hasCommandMethod.addOption(hasCommandMethod.getFullTranslationKey() + '.' + method.name().toLowerCase(),
                method.name().toLowerCase(), method);
    }
    static {addConfig(OperationSpeedLimit.limitOperationSpeed);}
    static {addConfig(Bypassing.bypassing);}
    public static final FunctionalBlocks functionalBlocks = addConfigEx(l->new FunctionalBlocks(l, "functionalBlocks"));
    public static final BooleanConfig malilibConfigSwitcherParentLostFix = addBooleanConfig("malilibConfigSwitcherParentLostFix", false);
    static {addConfig(RenderLimitParams.instance);}
    static {addConfig(AsyncLimitParams.instance);}
    static {listStack.pop();}
    
    private static double detectedUploadBandwidthGBps() {
        return Math.round(PcieBandwidthDetector.detect() * 100.0) / 100.0;
    }

    private static double hitBoxClamp(double x) { return Math.clamp(x, 0, 16); }
    private static void hitBoxCallback() {
        Vec3 pos = hitBoxRequirement.getPos();
        if(hitBoxClamp(pos.x()) != pos.x() || hitBoxClamp(pos.y()) != pos.y() || hitBoxClamp(pos.z()) != pos.z())
            hitBoxRequirement.setPos(new Vec3(hitBoxClamp(pos.x()), hitBoxClamp(pos.y()), hitBoxClamp(pos.z())));
        else runSpawnConditionChanged.onValueChanged();
    }
}
