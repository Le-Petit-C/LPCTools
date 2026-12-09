package lpctools.script.suppliers.ControlFlowIssue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fi.dy.masa.malilib.util.StringUtils;
import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.ScriptConfig;
import lpctools.script.ScriptsConfig;
import lpctools.script.editScreen.ScriptDisplayWidget;
import lpctools.script.editScreen.WidthAutoAdjustTextField;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;

import static lpctools.lpcfymasaapi.LPCConfigUtils.warnFailedLoadingConfig;

public class EnableScript extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IControlFlowIssueSupplier {
	private @NotNull String scriptId = "script";
	protected @Nullable WidthAutoAdjustTextField textField;
	protected final SupplierStorage<Boolean> enable = ofStorage(Boolean.class,
		Component.translatable("lpctools.script.suppliers.controlFlowIssue.enableScript.subSuppliers.enable.name"), enableJsonKey);
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(enable);
	public static final String scriptIdJsonKey = "scriptId";
	public static final String enableJsonKey = "enable";

	public EnableScript(IScriptWithSubScript parent) {super(parent);}
	
	public void setScriptId(@NotNull String scriptId) {
		if(!this.scriptId.equals(scriptId)){
			this.scriptId = scriptId;
			if(textField != null) textField.setValue(scriptId);
		}
	}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override protected ArrayList<Object> buildWidgets(ArrayList<Object> res) {
		if(textField == null){
			textField = new WidthAutoAdjustTextField(
				getDisplayWidget(), 100, scriptId, text->{
					setScriptId(text);
					applyToDisplayWidgetIfNotNull(ScriptDisplayWidget::markUpdateChain);
				});
		}
		res.add(textField);
		return super.buildWidgets(res);
	}
	
	@Override public @NotNull ScriptNotNullSupplier<ControlFlowIssue>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		Iterable<ScriptConfig> scripts = ScriptsConfig.instance.iterateConfigs();
		var doesEnable = enable.get().compileCheckedNotNull(environment);
		for(var script : scripts) {
			if(script.script.getId().equals(scriptId)) {
				return map -> {
					script.script.enable(doesEnable.scriptApply(map));
					return ControlFlowIssue.NO_ISSUE;
				};
			}
		}
		throw new ScriptCompileException(StringUtils.translate("lpctools.script.exception.compile.scriptNotFound", scriptId));
	}
	
	@Override public @Nullable JsonElement getAsJsonElement() {
		JsonObject res = new JsonObject();
		res.addProperty(scriptIdJsonKey, scriptId);
		enable.getAsSubJsonElement(res);
		return res;
	}
	@Override public void setValueFromJsonElement(@Nullable JsonElement element) {
		if(element == null) return;
		if(!(element instanceof JsonObject object)){
			warnFailedLoadingConfig("EnableScript", element);
			return;
		}
		if(object.get(scriptIdJsonKey) instanceof JsonElement scriptIdElement){
			if(scriptIdElement instanceof JsonPrimitive primitive)
				scriptId = primitive.getAsString();
			else warnFailedLoadingConfig("EnableScript.scriptId", scriptIdElement);
		}
		enable.setValueFromJsonElement(object.get(enableJsonKey));
	}
}
