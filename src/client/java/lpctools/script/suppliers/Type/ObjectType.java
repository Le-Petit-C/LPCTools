package lpctools.script.suppliers.Type;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import lpctools.script.suppliers.ScriptType;
import net.minecraft.network.chat.Component;

public class ObjectType extends AbstractSupplierWithTypeDeterminedSubSuppliers implements ITypeSupplier {
	protected final SupplierStorage<Object> object = ofStorage(Object.class,
		Component.translatable("lpctools.script.suppliers.scriptType.objectType.subSuppliers.object.name"), "object");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(object);
	
	public ObjectType(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @org.jetbrains.annotations.NotNull ScriptNotNullSupplier<ScriptType>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledObjectSupplier = object.get().compileCheckedNotNull(environment);
		return map->ScriptType.getType(compiledObjectSupplier.scriptApply(map));
	}
}
