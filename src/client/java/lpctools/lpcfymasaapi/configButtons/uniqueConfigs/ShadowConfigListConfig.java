package lpctools.lpcfymasaapi.configButtons.uniqueConfigs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import lpctools.lpcfymasaapi.LPCConfigList;
import lpctools.lpcfymasaapi.configButtons.UpdateTodo;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigReadable;
import org.jetbrains.annotations.NotNull;

import static lpctools.lpcfymasaapi.LPCConfigStatics.addConfigEx;
import static lpctools.lpcfymasaapi.LPCConfigUtils.warnFailedLoadingConfig;

public class ShadowConfigListConfig extends ThirdListConfig {
	@Override public @NotNull JsonObject getAsJsonElement() {
		JsonObject object = new JsonObject();
		object.addProperty(expandedJsonId, expanded);
		return object;
	}

	@Override public UpdateTodo setValueFromJsonElementEx(@NotNull JsonElement element) {
		UpdateTodo todo = new UpdateTodo();
		if(element instanceof JsonObject object){
			if(object.get(expandedJsonId) instanceof JsonPrimitive primitive){
				todo.valueChanged(expanded != primitive.getAsBoolean());
				expanded = primitive.getAsBoolean();
			}
		}
		else warnFailedLoadingConfig(this, element);
		return todo;
	}

	public ShadowConfigListConfig(ILPCConfigReadable parent, String nameKey, LPCConfigList storedConfigs) {
		super(parent, storedConfigs, nameKey, null);
	}

	@Override public @NotNull StringBuilder getFullPath() { return subConfigs.getFullPath(); }

	public static class ShadowConfigListTemplate extends LPCConfigList {
		public ShadowConfigListTemplate(ILPCConfigReadable parent, String nameKey) { super(parent, nameKey); }
		public ShadowConfigListConfig createShadowList() {
			return addConfigEx(p -> new ShadowConfigListConfig(p, getNameKey(), this));
		}
	}
}
