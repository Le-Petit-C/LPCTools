package lpctools.generic.async;

import fi.dy.masa.malilib.config.IConfigResettable;
import lpctools.generic.GenericConfigs;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.ThirdListConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.UniqueIntegerConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCValueChangeCallback;

import static lpctools.lpcfymasaapi.LPCConfigStatics.addConfigEx;
import static lpctools.lpcfymasaapi.LPCConfigStatics.listStack;

public class AsyncLimitParams extends ThirdListConfig implements ILPCValueChangeCallback, IConfigResettable {
	public static final AsyncLimitParams instance = new AsyncLimitParams();
	public static final UniqueIntegerConfig maxVertexRebuild;
	public static final UniqueIntegerConfig maxIndexResort;
	public static final UniqueIntegerConfig maxToolAsyncTask;
	static {
		int executorCount = Runtime.getRuntime().availableProcessors();
		listStack.push(instance);
		maxVertexRebuild = addConfigEx(p -> new UniqueIntegerConfig(p, "maxVertexRebuild", executorCount, Math.max(executorCount / 2, 1), Integer.MAX_VALUE, instance));
		maxIndexResort = addConfigEx(p -> new UniqueIntegerConfig(p, "maxIndexResort", Math.max(executorCount / 2, 1), Math.max(executorCount / 2, 1), Integer.MAX_VALUE, instance));
		maxToolAsyncTask = addConfigEx(p -> new UniqueIntegerConfig(p, "maxToolAsyncTask", Math.max(executorCount / 2, 1), 1, Integer.MAX_VALUE, instance));
		listStack.pop();
		updateLimitParams();
	}

	private AsyncLimitParams() { super(GenericConfigs.generic, "asyncLimitParams", AsyncLimitParams::updateLimitParams); }

	@Override public void getButtonOptions(ButtonOptionArrayList res) {
		super.getButtonOptions(res);
		if(!isExpanded()) {
			ButtonOptionArrayList wrappedList = new ButtonOptionArrayList() {
				@Override public boolean add(ButtonOption buttonOption) {
					if(buttonOption.type != ButtonWeightType.WEIGHT) return false;
					return super.add(buttonOption);
				}
			};
			maxVertexRebuild.getButtonOptions(wrappedList);
			maxIndexResort.getButtonOptions(wrappedList);
			maxToolAsyncTask.getButtonOptions(wrappedList);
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

	private static boolean isUpdating = false;

	static void updateLimitParams() {
		if(isUpdating) return;
		isUpdating = true;
		try {
			maxIndexResort.setMinIntegerValue(maxToolAsyncTask.getIntegerValue());
			maxVertexRebuild.setMinIntegerValue(maxIndexResort.getIntegerValue());
			TaskPriority.updateLimitParams();
		} finally {
			isUpdating = false;
		}
	}
}
