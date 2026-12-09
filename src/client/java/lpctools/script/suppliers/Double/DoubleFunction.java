package lpctools.script.suppliers.Double;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptDoubleSupplier;
import lpctools.script.suppliers.AbstractOperatorResultSupplier;
import lpctools.util.operatorUtils.Operators;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class DoubleFunction extends AbstractOperatorResultSupplier<Operators.DoubleFunction> implements IDoubleSupplier {
	protected final SupplierStorage<Double> _double = ofStorage(Double.class,
		Component.translatable("lpctools.script.suppliers.double.doubleFunction.subSuppliers.double.name"), "double");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(_double);
	
	public DoubleFunction(IScriptWithSubScript parent) {super(parent, Operators.NEGATIVE, Operators.doubleFunctionInfo, 0);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptDoubleSupplier
	compileDouble(CompileEnvironment environment) throws ScriptCompileException {
		var sign = operatorSign;
		var doubleSupplier = compileCheckedDouble(_double.get(), environment);
		return map->sign.applyDouble(doubleSupplier.scriptApplyAsDouble(map));
	}
}
