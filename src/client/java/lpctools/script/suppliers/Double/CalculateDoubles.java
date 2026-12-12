package lpctools.script.suppliers.Double;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptDoubleSupplier;
import lpctools.script.suppliers.AbstractOperatorResultSupplier;
import lpctools.util.operatorUtils.Operators;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class CalculateDoubles extends AbstractOperatorResultSupplier<Operators.DoubleCalculateSign> implements IDoubleSupplier {
	protected final SupplierStorage<Double> double1 = ofStorage(Double.class,
		Component.translatable("lpctools.script.suppliers.double.calculateDoubles.subSuppliers.double1.name"), "double1");
	protected final SupplierStorage<Double> double2 = ofStorage(Double.class,
		Component.translatable("lpctools.script.suppliers.double.calculateDoubles.subSuppliers.double2.name"), "double2");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(double1, double2);
	
	public CalculateDoubles(IScriptWithSubScript parent) {super(parent, Operators.ADD, Operators.doubleCalculateSignInfo, 1);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptDoubleSupplier
	compileDouble(CompileEnvironment environment) throws ScriptCompileException {
		var double1Supplier = compileCheckedDouble(double1.get(), environment);
		var sign = operatorSign;
		var double2Supplier = compileCheckedDouble(double2.get(), environment);
		return map->sign.calculateDoubles(double1Supplier.scriptApplyAsDouble(map), double2Supplier.scriptApplyAsDouble(map));
	}
}
