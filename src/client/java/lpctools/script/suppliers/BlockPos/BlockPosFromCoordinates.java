package lpctools.script.suppliers.BlockPos;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class BlockPosFromCoordinates extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IBlockPosSupplier {
	protected final SupplierStorage<Integer> x = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.blockPos.blockPosFromCoordinates.subSuppliers.x.name"), "x");
	protected final SupplierStorage<Integer> y = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.blockPos.blockPosFromCoordinates.subSuppliers.y.name"), "y");
	protected final SupplierStorage<Integer> z = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.blockPos.blockPosFromCoordinates.subSuppliers.z.name"), "z");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(x);
	
	public BlockPosFromCoordinates(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<BlockPos>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledXSupplier = x.get().compileCheckedNotNull(environment);
		var compiledYSupplier = y.get().compileCheckedNotNull(environment);
		var compiledZSupplier = z.get().compileCheckedNotNull(environment);
		return map->new BlockPos(compiledXSupplier.scriptApply(map), compiledYSupplier.scriptApply(map), compiledZSupplier.scriptApply(map));
	}
}
