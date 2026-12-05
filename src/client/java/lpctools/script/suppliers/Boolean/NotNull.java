package lpctools.script.suppliers.Boolean;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptBooleanSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import net.minecraft.network.chat.Component;

public class NotNull extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IBooleanSupplier {
	protected final SupplierStorage<Object> objectStorage = ofStorage(Object.class,
		Component.translatable("lpctools.script.suppliers.boolean.notNull.subSuppliers.object.name"), "objectStorage");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(objectStorage);
	
	public NotNull(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @org.jetbrains.annotations.NotNull ScriptBooleanSupplier
	compileBoolean(CompileEnvironment environment) throws ScriptCompileException {
		var compiledSupplier = objectStorage.get().compile(environment);
		return map->compiledSupplier.scriptApply(map) != null;
	}
}
