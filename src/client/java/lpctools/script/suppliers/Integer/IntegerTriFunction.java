package lpctools.script.suppliers.Integer;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptIntegerSupplier;
import lpctools.script.suppliers.AbstractOperatorResultSupplier;
import lpctools.util.operatorUtils.Operators;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class IntegerTriFunction extends AbstractOperatorResultSupplier<Operators.IntegerTriFunction> implements IIntegerSupplier {
	protected final SupplierStorage<Integer> integer1 = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.integer.integerTriFunction.subSuppliers.integer1.name"), "integer1");
	protected final SupplierStorage<Integer> integer2 = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.integer.integerTriFunction.subSuppliers.integer2.name"), "integer2");
	protected final SupplierStorage<Integer> integer3 = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.integer.integerTriFunction.subSuppliers.integer3.name"), "integer3");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(integer1, integer2);
	
	public IntegerTriFunction(IScriptWithSubScript parent) {super(parent, Operators.MOD_POW, Operators.integerTriFunctionInfo, 0);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptIntegerSupplier
	compileInteger(CompileEnvironment environment) throws ScriptCompileException {
		var sign = operatorSign;
		var integer1Supplier = compileCheckedInteger(integer1.get(), environment);
		var integer2Supplier = compileCheckedInteger(integer2.get(), environment);
		var integer3Supplier = compileCheckedInteger(integer3.get(), environment);
		return map->sign.apply3Integers(integer1Supplier.scriptApplyAsInt(map), integer2Supplier.scriptApplyAsInt(map), integer3Supplier.scriptApplyAsInt(map));
	}
}
