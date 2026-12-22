package lpctools.lpcfymasaapi.interfaces;

import fi.dy.masa.malilib.config.*;
import fi.dy.masa.malilib.config.gui.ConfigOptionChangeListenerTextField;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.LeftRight;
import fi.dy.masa.malilib.gui.MaLiLibIcons;
import fi.dy.masa.malilib.gui.button.*;
import fi.dy.masa.malilib.gui.widgets.WidgetColorIndicator;
import fi.dy.masa.malilib.gui.widgets.WidgetKeybindSettings;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.IButtonActionListenHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

public interface ILPCUniqueConfigBase extends ILPCUniqueConfig, SimpleDirtyImpl{
    @Override default void addButtons(int x, int y, int labelWidth, int configWidth, ButtonConsumer consumer) {
        ButtonGeneric resetButton;
        if(this instanceof IConfigResettable resettable){
            resetButton = consumer.createResetButton(x + configWidth + 2, y, resettable);
            consumer.addButton(resetButton, (_, _)->{
                resettable.resetToDefault();
                getPage().markNeedUpdate();
                return true;
            });
        }
        else resetButton = null;
        ButtonOptionArrayList options = new ButtonOptionArrayList();
        getButtonOptions(options);
        float weightSum = 0;
        int h = 20;
        FloatArrayList weightList = new FloatArrayList();
        IntArrayList shiftList = new IntArrayList();
        int shift = 0;
        for(ButtonOption option : options) {
            float weight = option.widthWeight;
            switch (option.type){
                case WIDTH -> shift += (int)weight;
                case WEIGHT -> weightSum += weight;
                case HEIGHT -> shift += (int) (h * weight);
            }
            weightList.add(weightSum);
            shift += 2;
            shiftList.add(shift);
        }
        if(weightSum == 0) weightSum = 1;
        int weightedWidthSum = configWidth - shift;
        int lastX = x;
        int a = 0;
        for(ButtonOption option : options){
            int currentX = (int)(weightList.getFloat(a) * weightedWidthSum / weightSum) + shiftList.getInt(a) + x;
            IButtonActionHandler handler = option.actionHandler;
            Supplier<@Nullable String> supplier = option.buttonId;
            IButtonActionHandler _handler = (button, mouseButton) -> {
                String key = supplier == null ? null : supplier.get();
                if(key != null) button.setDisplayString(Component.translatable(key).getString());
                if(handler != null) return handler.handleAction(button, mouseButton);
                // 没有显式处理器时，按钮自身的 onMouseClickedImpl 已经完成操作（如 ConfigButtonBoolean 切换布尔值）。
                // 这里必须返回 true 表示点击已消费，否则 malilib 的 WidgetContainer/WidgetListBase 会认为未处理，
                // 并在回退到 GuiBase.onMouseClicked 时再次派发同一次点击，导致布尔值被切换两次。
                return true;
            };
            String key = supplier == null ? null : supplier.get();
            String str = key == null ? "" : Component.translatable(key).getString();
            if(option.allocator != null)
                option.allocator.create(lastX, y, currentX - lastX - 2, 20, str, _handler, consumer, resetButton);
            lastX = currentX;
            ++a;
        }
    }
    
    enum ButtonWeightType {
        WEIGHT,//权重
        HEIGHT,//高度比率
        WIDTH//直接作为宽度
    }
    //allocator为空表示这个位置不创建按钮，只是占位
    //仅在按钮创建时和被按后使用buttonId更新按钮名称，支持翻译键
    //widthWeight为负时表示此配置按钮宽度是相对按钮高度设置的，不再作为宽度占比使用
    class ButtonOption{
        public ButtonWeightType type;
        public float widthWeight;
        public @Nullable IButtonActionHandler actionHandler;
        public @Nullable Supplier<@Nullable String> buttonId;
        public @Nullable IButtonAllocator allocator;
        public ButtonOption(ButtonWeightType type, float widthWeight, @Nullable IButtonActionHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator) {
            this.type = type;
            this.widthWeight = widthWeight;
            this.actionHandler = actionHandler;
            this.buttonId = buttonId;
            this.allocator = allocator;
        }
        public ButtonOption(float widthWeight, @Nullable IButtonActionListenHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator){
            this(widthWeight < 0 ? ButtonWeightType.HEIGHT : ButtonWeightType.WEIGHT, Math.abs(widthWeight), actionHandler, buttonId, allocator);
        }
        public ButtonOption(float widthWeight, @Nullable IButtonActionHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator){
            this(widthWeight < 0 ? ButtonWeightType.HEIGHT : ButtonWeightType.WEIGHT, Math.abs(widthWeight), actionHandler, buttonId, allocator);
        }
        @SuppressWarnings("unused")
        public ButtonOption(ButtonWeightType type, float widthWeight, @Nullable IButtonAllocator allocator){
            this(type, widthWeight, null, null, allocator);
        }
    }
    
    class ButtonOptionArrayList extends ArrayList<ButtonOption>{
        public void add(ButtonWeightType type, float widthWeight, @Nullable IButtonActionListenHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator){
            add(new ButtonOption(type, widthWeight, actionHandler, buttonId, allocator));
        }
        public void add(ButtonWeightType type, float widthWeight, @Nullable IButtonActionHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator){
            add(new ButtonOption(type, widthWeight, actionHandler, buttonId, allocator));
        }
        public void add(float widthWeight, @Nullable IButtonActionHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator){
            add(new ButtonOption(widthWeight, actionHandler, buttonId, allocator));
        }
        public void add(float widthWeight, @Nullable IButtonActionListenHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator){
            add(new ButtonOption(widthWeight, actionHandler, buttonId, allocator));
        }
        public void add(float widthWeight, @Nullable BooleanSupplier actionHandler, @Nullable Supplier<@Nullable String> buttonId, @Nullable IButtonAllocator allocator){
            add(widthWeight, actionHandler == null ? null : (_, _)-> actionHandler.getAsBoolean(), buttonId, allocator);
        }
        public void add(float widthWeight, @Nullable IButtonAllocator allocator){
            add(widthWeight, (IButtonActionHandler) null, null, allocator);
        }
    }
    
    void getButtonOptions(ButtonOptionArrayList res);
    
    interface IButtonAllocator{
        void create(int x, int y, int w, int h, String str, IButtonActionHandler handler, ButtonConsumer consumer, @Nullable ButtonGeneric resetButton);
    }
    //presets
    IButtonAllocator buttonGenericAllocator = (x, y, w, h, key, listener, consumer, _)->consumer.addButton(new ButtonGeneric(x, y, w, h, key), listener);
    static IButtonAllocator iconButtonAllocator(MaLiLibIcons icon, int height, LeftRight iconAlignment){
        return (x, y, w, h, key, listener, consumer, _)-> consumer.addButton(new ButtonGeneric(x, y + (h - height) / 2, w, height, key, icon).setIconAlignment(iconAlignment), listener);
    }
    static IButtonAllocator iconButtonAllocator(MaLiLibIcons icon, LeftRight iconAlignment){
        return (x, y, w, h, key, listener, consumer, _)-> consumer.addButton(new ButtonGeneric(x, y, w, h, key, icon).setIconAlignment(iconAlignment), listener);
    }
    static ButtonOption iconButtonPreset(MaLiLibIcons icon, @Nullable IButtonActionListenHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId){
        return new ButtonOption(ButtonWeightType.WIDTH, 16, actionHandler, buttonId, iconButtonAllocator(icon, 16, LeftRight.CENTER));
    }
    static ButtonOption iconButtonPreset(MaLiLibIcons icon, @Nullable IButtonActionHandler actionHandler, @Nullable Supplier<@Nullable String> buttonId){
        return new ButtonOption(ButtonWeightType.WIDTH, 16, actionHandler, buttonId, iconButtonAllocator(icon, 16, LeftRight.CENTER));
    }
    static IButtonAllocator colorEditorAllocator(IConfigColor config){
        return (x, y, _, _, _, _, consumer, _)->consumer.addWidget(new WidgetColorIndicator(x, y + 1, 19, 19, config));
    }
    static ButtonOption buttonBooleanPreset(float widthWeight, IConfigBoolean configBoolean){
        return new ButtonOption(widthWeight, null, null,
            (x, y, w, h, _, listener, consumer, _)->consumer.addButton(new ConfigButtonBoolean(x, y, w, h, configBoolean), listener)
        );
    }
    static ButtonOption textFieldPreset(float widthWeight, IStringRepresentable config){
        return new ButtonOption(widthWeight, null, null, (x, y, w, h, _, _, consumer, reset)->{
            GuiTextFieldGeneric field = new GuiTextFieldGeneric(x + 2, y + 1, w - 4, h - 3, consumer.getTextRenderer()){
                @Override public void setFocused(boolean focused) {
                    super.setFocused(focused);
                    if(!focused){
                        try{ config.setValueFromString(getValue());
                        } catch (NumberFormatException ignored){}
                        setValue(config.getStringValue());
                    }
                }
            };
            field.setMaxLength(consumer.getMaxTextFieldTextLength());
            field.setValue(config.getStringValue());
            ConfigOptionChangeListenerTextField listenerChange = new ConfigOptionChangeListenerTextField(config, field, reset){
                @Override public boolean onTextChange(GuiTextFieldGeneric textField) {
                    if(buttonReset != null) buttonReset.setEnabled(this.config.isModified(this.textField.getValue()));
                    return false;
                }
            };
            consumer.addExtraTextField(field, listenerChange);
        });
    }
    @SuppressWarnings("unused")
    static ButtonOption buttonOptionsPreset(float weight, IConfigOptionList configOptionList){
        return new ButtonOption(weight, null, null,
            (x, y, w, h, key, listener, consumer, reset)->consumer.addButton(new ConfigButtonOptionList(x, y, w, h, configOptionList), listener)
        );
    }
    static ButtonOption buttonKeybindPreset(float weight, IHotkey hotkey){
        return new ButtonOption(
            weight, null, null,
            (x, y, w, h, _, listener, consumer, _) -> {
                consumer.addButton(new ConfigButtonKeybind(x, y, w - h - 2, h, hotkey.getKeybind(), consumer.getKeybindHost()), listener);
                consumer.addWidget(new WidgetKeybindSettings(x + w - h, y, h, h, hotkey.getKeybind(), hotkey.getName(), consumer.getWidgetListConfigOptionsBase(), consumer.getKeybindHost().getDialogHandler()));
            }
        );
    }
    @SuppressWarnings("unused")
    static ButtonOption buttonStringListPreset(float weight, IConfigStringList configStringList){
        return new ButtonOption(
            weight, null, null,
            (x, y, w, h, key, listener, consumer, reset) -> consumer.addButton(new ConfigButtonStringList(
                x, y, w, h, configStringList, consumer.getKeybindHost(), consumer.getKeybindHost().getDialogHandler()), listener)
        );
    }
}
