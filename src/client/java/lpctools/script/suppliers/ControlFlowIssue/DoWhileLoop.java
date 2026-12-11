package lpctools.script.suppliers.ControlFlowIssue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import lpctools.script.AbstractScriptWithSubScript;
import lpctools.script.CompileEnvironment;
import lpctools.script.IScript;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.Boolean.And;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static lpctools.lpcfymasaapi.LPCConfigUtils.warnFailedLoadingConfig;

public class DoWhileLoop extends AbstractScriptWithSubScript implements IControlFlowIssueSupplier {
	public final RunMultiple loopBody = new RunMultiple(this, Component.translatable("lpctools.script.suppliers.controlFlowIssue.doWhileLoop.loopBody.name"));
	public final And condition = new And(this, Component.translatable("lpctools.script.suppliers.controlFlowIssue.doWhileLoop.condition.name"));
	public static final String conditionJsonKey = "condition";
	public static final String loopBodyJsonKey = "loopBody";
	
	public DoWhileLoop(IScriptWithSubScript parent) {super(parent);}
	
	@Override public @NotNull ScriptNotNullSupplier<ControlFlowIssue>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiled = loopBody.compileCheckedNotNull(environment);
		var compiledCondition = condition.compileCheckedNotNull(environment);
		return map->{
			do {var flow = compiled.scriptApply(map);
				if (flow.shouldBreak) return flow.applied();
			} while (compiledCondition.scriptApply(map));
			return ControlFlowIssue.NO_ISSUE;
		};
	}
	
	@Override public @Nullable JsonElement getAsJsonElement() {
		JsonObject res = new JsonObject();
		res.add(loopBodyJsonKey, loopBody.getAsJsonElement());
		res.add(conditionJsonKey, condition.getAsJsonElement());
		return res;
	}
	@Override public void setValueFromJsonElement(@Nullable JsonElement element) {
		if(element == null) return;
		if(!(element instanceof JsonObject object)){
			warnFailedLoadingConfig("runIfElse", element);
			return;
		}
		loopBody.setValueFromJsonElement(object.get(loopBodyJsonKey));
		condition.setValueFromJsonElement(object.get(conditionJsonKey));
	}
	
	@Override public @NotNull List<? extends IScript> getSubScripts() {
		return List.of(condition, loopBody);
	}
}
