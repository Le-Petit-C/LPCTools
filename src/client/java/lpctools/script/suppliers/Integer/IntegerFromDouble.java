package lpctools.script.suppliers.Integer;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptIntegerSupplier;
import lpctools.script.suppliers.AbstractOperatorResultSupplier;
import lpctools.util.operatorUtils.Operators;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class IntegerFromDouble extends AbstractOperatorResultSupplier<Operators.Double2IntFunction> implements IIntegerSupplier {
	protected final SupplierStorage<Double> _double = ofStorage(Double.class,
		Component.translatable("lpctools.script.suppliers.integer.integerFromDouble.subSuppliers.double.name"), "double");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(_double);
	
	public IntegerFromDouble(IScriptWithSubScript parent) {super(parent, Operators.FLOOR, Operators.double2IntFunctionInfo, 0);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptIntegerSupplier
	compileInteger(CompileEnvironment environment) throws ScriptCompileException {
		var sign = operatorSign;
		var doubleSupplier = compileCheckedDouble(_double.get(), environment);
		return map->sign.intFromDouble(doubleSupplier.scriptApplyAsDouble(map));
	}
}
