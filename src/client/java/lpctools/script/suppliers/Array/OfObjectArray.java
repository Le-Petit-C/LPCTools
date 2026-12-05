package lpctools.script.suppliers.Array;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithSubScriptMutable;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static lpctools.lpcfymasaapi.LPCConfigUtils.warnFailedLoadingConfig;

public class OfObjectArray extends AbstractSupplierWithSubScriptMutable<Object[], Object> implements IArraySupplier {
	private @Nullable Iterable<?> widgets;
	protected final @Nullable Component name;

	public OfObjectArray(IScriptWithSubScript parent, @Nullable Component name) {
		super(parent);
		this.name = name;
	}
	public OfObjectArray(IScriptWithSubScript parent) {this(parent, null);}
	
	@Override public Class<Object> getArgumentClass() {return Object.class;}
	@Override public @NotNull ScriptNotNullSupplier<Object[]>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		ArrayList<ScriptNotNullSupplier<?>> compiledSubRunners = new ArrayList<>();
		for(var sub : getSubScripts()) compiledSubRunners.add(sub.compileCheckedNotNull(environment));
		return map-> {
			Object[] res = new Object[compiledSubRunners.size()];
			for(int i = 0; i < res.length; ++i)
				res[i] = compiledSubRunners.get(i).scriptApply(map);
			return res;
		};
	}
	@Override public @Nullable JsonElement getAsJsonElement() {return getSubSuppliersAsJsonArray();}
	@Override public void setValueFromJsonElement(@Nullable JsonElement element) {
		if(element == null) return;
		if(element instanceof JsonArray array) loadSubSuppliersFromJsonArray(array);
		else warnFailedLoadingConfig(getName(), element);
	}
	
	@Override public @Nullable Iterable<?> getWidgets() {
		if(widgets == null) widgets = List.of(createAddButton());
		return widgets;
	}
	@Override @Nullable public Component getName() {
		if(name != null) return name;
		else return super.getName();
	}
}
