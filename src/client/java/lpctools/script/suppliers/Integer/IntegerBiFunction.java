package lpctools.script.suppliers.Integer;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptIntegerSupplier;
import lpctools.script.suppliers.AbstractOperatorResultSupplier;
import lpctools.util.operatorUtils.Operators;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class IntegerBiFunction extends AbstractOperatorResultSupplier<Operators.IntegerBiFunction> implements IIntegerSupplier {
	protected final SupplierStorage<Integer> integer1 = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.integer.integerBiFunction.subSuppliers.integer1.name"), "integer1");
	protected final SupplierStorage<Integer> integer2 = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.integer.integerBiFunction.subSuppliers.integer2.name"), "integer2");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(integer1, integer2);
	
	public IntegerBiFunction(IScriptWithSubScript parent) {super(parent, Operators.GCD, Operators.integerBiFunctionInfo, 0);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptIntegerSupplier
	compileInteger(CompileEnvironment environment) throws ScriptCompileException {
		var sign = operatorSign;
		var integer1Supplier = compileCheckedInteger(integer1.get(), environment);
		var integer2Supplier = compileCheckedInteger(integer2.get(), environment);
		return map->sign.apply2Integers(integer1Supplier.scriptApplyAsInt(map), integer2Supplier.scriptApplyAsInt(map));
	}
}
