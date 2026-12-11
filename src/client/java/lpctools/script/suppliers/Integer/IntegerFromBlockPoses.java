package lpctools.script.suppliers.Integer;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptIntegerSupplier;
import lpctools.script.suppliers.AbstractOperatorResultSupplier;
import lpctools.util.operatorUtils.Operators;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class IntegerFromBlockPoses extends AbstractOperatorResultSupplier<Operators.IntegerFromBlockPosesSign> implements IIntegerSupplier {
	protected final SupplierStorage<BlockPos> pos1 = ofStorage(BlockPos.class,
		Component.translatable("lpctools.script.suppliers.integer.integerFromBlockPoses.subSuppliers.pos1.name"), "pos1");
	protected final SupplierStorage<BlockPos> pos2 = ofStorage(BlockPos.class,
		Component.translatable("lpctools.script.suppliers.integer.integerFromBlockPoses.subSuppliers.pos2.name"), "pos2");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(pos1, pos2);
	
	public IntegerFromBlockPoses(IScriptWithSubScript parent) {super(parent, Operators.DOT, Operators.intFromBlockPosesSignInfo, 1);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptIntegerSupplier
	compileInteger(CompileEnvironment environment) throws ScriptCompileException {
		var pos1Supplier = pos1.get().compileCheckedNotNull(environment);
		var sign = operatorSign;
		var pos2Supplier = pos2.get().compileCheckedNotNull(environment);
		return map->sign.intFromBlockPoses(pos1Supplier.scriptApply(map), pos2Supplier.scriptApply(map));
	}
}
