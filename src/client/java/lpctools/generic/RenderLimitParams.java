package lpctools.generic;

import fi.dy.masa.malilib.config.IConfigResettable;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.ThirdListConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.UniqueDoubleConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.UniqueIntegerConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCValueChangeCallback;
import lpctools.lpcfymasaapi.render.instance.InstanceUtils;

import static lpctools.lpcfymasaapi.LPCConfigStatics.*;

public class RenderLimitParams extends ThirdListConfig implements ILPCValueChangeCallback, IConfigResettable {
	public static final RenderLimitParams instance = new RenderLimitParams();
	static { listStack.push(instance); }
	public static final UniqueIntegerConfig mergeLimitConstant = addConfigEx(p -> new UniqueIntegerConfig(p, "mergeLimitConstant", 1024, 1, 65536, instance));
	public static final UniqueIntegerConfig breakLimitConstant = addConfigEx(p -> new UniqueIntegerConfig(p, "breakLimitConstant", 2048, 1, 65536, instance));
	public static final UniqueDoubleConfig mergeLimitFactor = addConfigEx(p -> new UniqueDoubleConfig(p, "mergeLimitFactor", 32, 0, 256, instance));
	public static final UniqueDoubleConfig breakLimitFactor = addConfigEx(p -> new UniqueDoubleConfig(p, "breakLimitFactor", 64, 0, 256, instance));
	public static final UniqueDoubleConfig speedEffectFactor = addConfigEx(p -> new UniqueDoubleConfig(p, "speedEffectFactor", 0.5, 0, 64, instance));
	public static final UniqueDoubleConfig speedEaseFactor = addConfigEx(p -> new UniqueDoubleConfig(p, "speedEaseFactor", 0.25, 1.0 / 65536, 65536, instance));
	public static final UniqueDoubleConfig speedCap = addConfigEx(p -> new UniqueDoubleConfig(p, "speedCap", 16, 0, 64, instance));
	static { listStack.pop(); }
	static { InstanceUtils.updateLimitParams(); }

	private RenderLimitParams() { super(GenericConfigs.generic, "renderLimitParams", InstanceUtils::updateLimitParams); }

	@Override public void getButtonOptions(ButtonOptionArrayList res) {
		super.getButtonOptions(res);
		if(!isExpanded()) {
			ButtonOptionArrayList wrappedList = new ButtonOptionArrayList() {
				@Override public boolean add(ButtonOption buttonOption) {
					if(buttonOption.type != ButtonWeightType.WEIGHT) return false;
					return super.add(buttonOption);
				}
			};
			mergeLimitConstant.getButtonOptions(wrappedList);
			breakLimitConstant.getButtonOptions(wrappedList);
			mergeLimitFactor.getButtonOptions(wrappedList);
			breakLimitFactor.getButtonOptions(wrappedList);
			// 剩下的项目不加了，不然太多了一行挤不下
			res.addAll(wrappedList);
		}
	}

	@Override public boolean isModified() {
		for(var config : subConfigs.getConfigs())
			if(((IConfigResettable)config).isModified()) return true;
		return false;
	}

	@Override public void resetToDefault() {
		for(var config : subConfigs.getConfigs()) {
			var c = ((IConfigResettable)config);
			if(c.isModified()) c.resetToDefault();
		}
	}
}
