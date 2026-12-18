package lpctools.mixin.client.MASAMixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiListBase;
import fi.dy.masa.malilib.gui.widgets.WidgetConfigOption;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import lpctools.generic.GenericConfigs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiConfigsBase.class)
public abstract class GuiConfigsBaseMixin extends GuiListBase<GuiConfigsBase.ConfigOptionWrapper, WidgetConfigOption, WidgetListConfigOptions> {
	protected GuiConfigsBaseMixin(int listX, int listY) { super(listX, listY); }
	@ModifyExpressionValue(method = "lambda$buildConfigSwitcher$1", at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"))
	<T> T lpctools$wrapConfigScreenBuild(T original) {
		if(GenericConfigs.malilibConfigSwitcherParentLostFix.getBooleanValue())
			((GuiBase)original).setParent(getParent());
		return original;
	}
}
