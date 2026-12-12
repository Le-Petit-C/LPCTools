package lpctools.debugs;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import lpctools.LPCTools;
import lpctools.debugs.ThreeBodyDisplay.ThreeBodyDisplay;
import lpctools.lpcfymasaapi.LPCConfigList;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.BooleanConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.HotkeyConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.StringListConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.*;
import lpctools.lpcfymasaapi.interfaces.ILPCUniqueConfigBase;
import lpctools.tools.ToolUtils;
import lpctools.util.CachedSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.function.BiFunction;

import static lpctools.generic.GenericUtils.mayMobSpawnOn;
import static lpctools.lpcfymasaapi.LPCConfigStatics.*;
import static lpctools.util.DataUtils.*;

@SuppressWarnings("unused")
public class DebugConfigs {
    public static final LPCConfigList debugs = new LPCConfigList(LPCTools.page, "debugs");
    static {listStack.push(debugs);}
    public static final BooleanConfig displayClickSlotArguments = addBooleanConfig("displayClickSlotArguments", false);
    public static final HotkeyConfig keyActDebug = addHotkeyConfig("keyActDebug", "", DebugConfigs::keyActDebugCallback);
    public static final BooleanConfig showExecuteTime = addBooleanConfig("showExecuteTime", false);
    public static final HotkeyConfig getBlockStateHotkey = addHotkeyConfig("getBlockStateHotkey", "", DebugConfigs::getBlockStateHotkeyCallback);
    public static final BooleanConfig briefBlockState = addBooleanConfig("briefBlockState", true);
    public static final MandelbrotSetRender mandelbrotSetRender = addConfig(new MandelbrotSetRender(debugs));
    public static final BooleanHotkeyThirdListConfig booleanHotkeyThirdListTest =
        addBooleanHotkeyThirdListConfig(debugs, "booleanHotkeyThirdListTest", false, null, DebugConfigs::booleanHotkeyThirdListTestCallback);
    public static final UniqueIntegerConfig uniqueIntegerConfigTest = booleanHotkeyThirdListTest.addConfig(new UniqueIntegerConfig(booleanHotkeyThirdListTest, "uniqueIntegerConfigTest", 0));
    public static final ButtonConfig buttonConfigTest = addButtonConfig(booleanHotkeyThirdListTest, "button", DebugConfigs::buttonConfigTestCallback);
    private static final ImmutableMap<String, BiFunction<MutableConfig<ILPCUniqueConfigBase>, String, ILPCUniqueConfigBase>> configSuppliers =ImmutableMap.of(
        "button", (parent, key)->new ButtonConfig(parent, key){@Override public @NotNull String getFullTranslationKey() {return "lpctools.configs.debugs.booleanHotkeyThirdListTest.mutable.button";}},
        "buttonHotkey", (parent, key)->new ButtonHotkeyConfig(parent, key, null){@Override public @NotNull String getFullTranslationKey() {return "lpctools.configs.debugs.booleanHotkeyThirdListTest.mutable.buttonHotkey";}},
        "mutable", (parent, key)->new MutableConfig<>(parent, key, booleanHotkeyThirdListTest.getFullTranslationKey() + ".mutable", getConfigSuppliers(), null){@Override public @NotNull String getFullTranslationKey() {return "lpctools.configs.debugs.booleanHotkeyThirdListTest.mutable.mutable";}}
    );
    public static final MutableConfig<ILPCUniqueConfigBase> MUTABLE_CONFIG_TEST = booleanHotkeyThirdListTest.addConfig(new MutableConfig<>(booleanHotkeyThirdListTest, "mutable", booleanHotkeyThirdListTest.getFullTranslationKey() + ".mutable", configSuppliers, null));
    public static final BooleanHotkeyThirdListConfig renderDebugShapes = addConfig(ToolUtils.configBuilder("renderDebugShapes").withParent(debugs).withToolRunner(DebugShapes::new).build());
    public static final BooleanHotkeyThirdListConfig displayComponentsSpecial = addConfig(ToolUtils.configBuilder("displayComponentsSpecial").withParent(debugs).withToolRunner(DisplayComponentSpecial::new).build());
    private static ImmutableMap<String, BiFunction<MutableConfig<ILPCUniqueConfigBase>, String, ILPCUniqueConfigBase>> getConfigSuppliers(){return configSuppliers;}
    static {Registries.ON_SCREEN_CHANGED.register(newScreen -> buttonConfigTest.buttonName = null);}
    static {addConfig(TimeTest.timeTest);}
    static {addConfig(GpuCacheMissTest.gpuCacheMissTest);}
    static {addConfig(TranslucentQuadsTest.translucentQuadsTest);}
    static {addConfig(ThreeBodyDisplay.threeBody);}
    public static final BooleanThirdListConfig displayPacketNames = addBooleanHotkeyThirdListConfig("displayPacketNames");
    public static final StringListConfig ignoredPacketNames = addStringListConfig(displayPacketNames, "ignoredPacketNames", ImmutableList.of(), DebugConfigs::ignoredPacketNamesCallback);
    public static final CachedSupplier<ImmutableSet<String>> cachedIgnoredPacketNames = new CachedSupplier<>(()->ImmutableSet.copyOf(ignoredPacketNames.get()));
    static {listStack.pop();}
    
    private static void booleanHotkeyThirdListTestCallback(){
        if(booleanHotkeyThirdListTest.isExpanded())
            clientMessage("Value changed! current is " + booleanHotkeyThirdListTest.getBooleanValue(), false);
    }
    
    private static void buttonConfigTestCallback(ButtonBase button, int mouseButton){
        clientMessage("❤Ahh❤It's❤Button❤" + mouseButton + "❤", false);
        if(buttonConfigTest.buttonName == null) buttonConfigTest.buttonName = Component.translatable("lpctools.mew~").getString();
        else buttonConfigTest.buttonName = "❤" + buttonConfigTest.buttonName + "❤";
    }
    
    private static boolean keyActDebugCallback(KeyAction action, IKeybind bind){
        LocalPlayer player = Minecraft.getInstance().player;
        if(player == null) return false;
        player.setXRot(0);
        player.setYRot(0);
        return true;
    }
    private static boolean getBlockStateHotkeyCallback(KeyAction action, IKeybind keybind){
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;
        LocalPlayer player = client.player;
        if(world == null || player == null) return false;
        BlockPos pos = player.blockPosition();
        BlockState state = world.getBlockState(pos);
        BlockState finalState;
        if(state.isAir()) finalState = world.getBlockState(pos.below());
        else finalState = state;
        if(briefBlockState.getAsBoolean()){
            String msg = "isOpaque:" + finalState.canOcclude() + '\n' +
                "isTransparent:" + finalState.propagatesSkylightDown() + '\n' +
                "isOpaqueFullCube:" + finalState.isSolidRender() + '\n' +
                "mayMobSpawnOn:" + mayMobSpawnOn(finalState) + '\n';
            player.displayClientMessage(Component.nullToEmpty(msg), false);
        }
        else player.displayClientMessage(Component.nullToEmpty(finalState.toString()), false);
        return true;
    }

    private static void ignoredPacketNamesCallback() { cachedIgnoredPacketNames.invalidate(); }
}
