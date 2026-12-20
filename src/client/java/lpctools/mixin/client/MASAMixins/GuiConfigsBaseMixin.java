package lpctools.mixin.client.MASAMixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.widgets.WidgetDropDownList;
import fi.dy.masa.malilib.util.data.ModInfo;
import lpctools.generic.GenericConfigs;
import lpctools.mixinInterfaces.MASAMixins.GuiConfigsBaseLambdaSetParent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// GuiConfigsBase$1 是 GuiConfigsBase#buildConfigSwitcher() 中创建的匿名 WidgetDropDownList<ModInfo>。
// 匿名类没有可在编译期引用的类字面量，因此用 targets 指定其二进制类名。
// 注意：malilib 0.31.x 已删除该匿名类，这里的注入点只适用于 0.30.x（MC 26.3）。
@Mixin(GuiConfigsBase.class)
public class GuiConfigsBaseMixin {
	@Shadow protected WidgetDropDownList<ModInfo> modSwitchWidget;

	// NEW 的注入点在构造器执行之前；此时 modSwitchWidget 还没有被赋值。
	// 在方法 RETURN 时对象已经构造并赋给字段，不需要对指令做 shift。
	@Inject(method = "buildConfigSwitcher", at = @At("RETURN"))
	void lpctools$restoreConfigScreenParent(CallbackInfo ci) {
		if(modSwitchWidget instanceof GuiConfigsBaseLambdaSetParent widget)
			widget.lpctools$setParent((GuiConfigsBase)(Object)this);
	}
	@Mixin(targets = "fi.dy.masa.malilib.gui.GuiConfigsBase$1")
	public static class GuiConfigsBaseLambdaMixin implements GuiConfigsBaseLambdaSetParent {
		@Unique GuiConfigsBase parent;
		@ModifyExpressionValue(method = "setSelectedEntry(I)V", at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"))
		<T> T lpctools$restoreConfigScreenParent(T original) {
			if(GenericConfigs.malilibConfigSwitcherParentLostFix.getBooleanValue())
				((GuiBase)original).setParent(parent.getParent());
			return original;
		}
		@Override public void lpctools$setParent(GuiConfigsBase parent) {
			this.parent = parent;
		}
	}
}
