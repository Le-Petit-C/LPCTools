package lpctools.script;

import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import fi.dy.masa.malilib.util.data.Color4f;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import lpctools.LPCTools;
import lpctools.lpcfymasaapi.LPCConfigList;
import lpctools.lpcfymasaapi.configButtons.derivedConfigs.ArrayOptionListConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.*;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.ButtonConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.ThirdListConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.UniqueIntegerConfig;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;

import static lpctools.lpcfymasaapi.LPCConfigStatics.*;

public class ScriptConfigs {
    public static final LPCConfigList script = new LPCConfigList(LPCTools.page, "scripts");
    static {listStack.push(script);}
    public static final ColorConfig guidelineColor = addColorConfig("guidelineColor", Color4f.fromColor(0xffffffff));
    public static final IntegerConfig guidelineThickness = addIntegerConfig("guidelineThickness", 2, 0, 16);
    public static final ArrayOptionListConfig<DragVisualMode> dragVisualMode = addArrayOptionListConfig("dragVisualMode");
    static {
        String prefix = dragVisualMode.getFullPath().append('.').toString();
        for(var method : DragVisualMode.values())
            dragVisualMode.addOption(prefix + method.key, method.key, method);
    }
    public static final BooleanConfig dragBoundaryConstraint = addBooleanConfig("dragBoundaryConstraint", true);
    public static final ColorConfig moveHighlightColor = addColorConfig("moveHighlightColor", Color4f.fromColor(0x3fffffff));
    public static final ReservedDistanceConfig reservedDistance = addConfig(new ReservedDistanceConfig());
    public static final HotkeyConfig dragDisplayKey = addHotkeyConfig("dragDisplayKey", KeybindSettings.MODIFIER_GUI, "LEFT_ALT", null);
    public static final HotkeyConfig copyPastDisplayKey = addHotkeyConfig("copyPastDisplayKey", KeybindSettings.MODIFIER_GUI, "LEFT_CONTROL", null);
    public static final HotkeyConfig insertRemoveDisplayKey = addHotkeyConfig("insertRemoveDisplayKey", KeybindSettings.MODIFIER_GUI, "LEFT_SHIFT", null);
    public static final HotkeyConfig hoverTextDisplayKey = addHotkeyConfig("hoverTextDisplayKey", KeybindSettings.MODIFIER_GUI, "", null);
    public static final DoubleConfig stretchSensitivity = addDoubleConfig("stretchSensitivity", 0.25, -1.0, 1.0);

    @SuppressWarnings("unused")
    public static final ButtonConfig clearScriptTasks = addButtonConfig("clearScriptTasks", (button, mouseButton)->{
        clearScriptTasks();
        script.getPage().applyToPageInstanceIfNotNull(page->page.cursorInfo(Component.translatable("lpctools.configs.scripts.clearScriptTasks.info"), 2000));
    });
    @SuppressWarnings("unused")
    public static final ButtonConfig clearGlobalStaticVariables = addButtonConfig("clearGlobalStaticVariables", (button, mouseButton)->{
            clearGlobalStaticVariables();
            script.getPage().applyToPageInstanceIfNotNull(page->page.cursorInfo(Component.translatable("lpctools.configs.scripts.clearGlobalStaticVariables.info"), 2000));
        });
    @SuppressWarnings("unused")
    public static final ButtonConfig clearAllStaticVariables = addButtonConfig("clearAllStaticVariables", (button, mouseButton)->{
            clearAllStaticVariables();
            script.getPage().applyToPageInstanceIfNotNull(page->page.cursorInfo(Component.translatable("lpctools.configs.scripts.clearAllStaticVariables.info"), 2000));
        });
    @SuppressWarnings("unused")
    public static final ButtonConfig reloadScripts = addButtonConfig("reloadScripts", (button, mouseButton)->{
            ScriptsConfig.instance.setValueFromJsonElement(ScriptsConfig.instance.getAsJsonElement());
            script.getPage().applyToPageInstanceIfNotNull(page->page.cursorInfo(Component.translatable("lpctools.configs.scripts.reloadScripts.info"), 2000));
        });
    static {addConfig(ScriptsConfig.instance);}
    //static {addConfig(StaticVariables.instance);}
    static {listStack.pop();}
    
    public static final StaticVariableMap globalStaticVariables = new StaticVariableMap();
    public static HashSet<CompletableFuture<?>> scriptTasks = new HashSet<>();

    public static void addTask(CompletableFuture<?> task) {
        scriptTasks.add(task);
        task.whenComplete((_, _) -> scriptTasks.remove(task));
    }
    
    public static boolean isHoverTextDisplayKeyPressed(){
        var keybind = hoverTextDisplayKey.getKeybind();
        if(keybind.getKeys().isEmpty()) return true;
        return keybind.isPressed();
    }
    
    public static boolean isDragDisplayKeyPressed(){
        var keybind = dragDisplayKey.getKeybind();
        if(keybind.getKeys().isEmpty()) return true;
        return keybind.isPressed();
    }
    
    public static boolean isCopyPastDisplayKeyPressed(){
        var keybind = copyPastDisplayKey.getKeybind();
        if(keybind.getKeys().isEmpty()) return true;
        return keybind.isPressed();
    }
    
    public static boolean isInsertRemoveDisplayKeyPressed(){
        var keybind = insertRemoveDisplayKey.getKeybind();
        if(keybind.getKeys().isEmpty()) return true;
        return keybind.isPressed();
    }
    
    public static void clearGlobalStaticVariables(){
        globalStaticVariables.clearVariables();
        ScriptsConfig.instance.markNeedRecompileAll();
    }

    public static void clearScriptTasks(){
        var old = scriptTasks;
        scriptTasks = new HashSet<>();
        for(var task : old) task.cancel(false);
        ScriptsConfig.instance.markNeedRecompileAll();
    }
    
    public static void clearAllStaticVariables(){
        clearGlobalStaticVariables();
        ScriptsConfig.instance.iterateConfigs().forEach(ScriptConfig::clearStaticVariables);
    }
    
    public enum DragVisualMode {
        VERTICAL_DRAG ("vertical_drag", false, true),
        FREE_DRAG ("free_drag", true, true),
        POSITION_JUMP ("position_jump", false, false);
        public final String key;
        public final boolean moveX, moveY;
        DragVisualMode (String key, boolean moveX, boolean moveY){
            this.key = key;
            this.moveX = moveX;
            this.moveY = moveY;
        }
    }
    
    public static class ReservedDistanceConfig extends ThirdListConfig{
        public final UniqueIntegerConfig
            left = new UniqueIntegerConfig(this, "left", 40, 0, Integer.MAX_VALUE, null),
            top = new UniqueIntegerConfig(this, "top", 40, 0, Integer.MAX_VALUE, null),
            right = new UniqueIntegerConfig(this, "right", 40, 0, Integer.MAX_VALUE, null),
            bottom = new UniqueIntegerConfig(this, "bottom", 40, 0, Integer.MAX_VALUE, null);
        public ReservedDistanceConfig() {
            super(script, "reservedDistance", null);
            left.allowSlider = top.allowSlider = right.allowSlider = bottom.allowSlider = false;
            addConfigs(left, top, right, bottom);
        }
        
        @Override public void getButtonOptions(ButtonOptionArrayList res) {
            super.getButtonOptions(res);
            if(!isExpanded()){
                left.getButtonOptions(res);
                top.getButtonOptions(res);
                right.getButtonOptions(res);
                bottom.getButtonOptions(res);
            }
        }
    }
    
    public static class StaticVariableMap{
        public final Object2IntOpenHashMap<String> variableIndexMap = new Object2IntOpenHashMap<>();
        public final ArrayList<Object> variableList = new ArrayList<>();
        
        // 清除所有静态变量，但不会清除变量引用，请自行确保不再有之前的变量引用被使用
        public void clearVariables(){
            variableIndexMap.clear();
            variableList.clear();
        }
        
        public StaticVariableReference getVariableReference(String name){
			int index;
			if(variableIndexMap.containsKey(name))
				index = variableIndexMap.getInt(name);
            else {
				index = variableList.size();
                variableIndexMap.put(name, index);
                variableList.add(null);
			}
			return new StaticVariableReference(name, index);
		}
        
        public class StaticVariableReference {
            public final String name;
            public final int index;
            StaticVariableReference(String name, int index){
                this.name = name;
                this.index = index;
            }
            public void setValue(Object value){variableList.set(index, value);}
            public Object getValue() {return variableList.get(index);}
        }
    }
}
