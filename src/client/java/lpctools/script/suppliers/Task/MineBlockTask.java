package lpctools.script.suppliers.Task;

import lpctools.script.*;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import lpctools.util.inGame.InGameFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

@SuppressWarnings("rawtypes")
public class MineBlockTask extends AbstractSupplierWithTypeDeterminedSubSuppliers implements ITaskSupplier {
	protected final SupplierStorage<BlockPos> blockPos = ofStorage(BlockPos.class,
		Component.translatable("lpctools.script.suppliers.task.mineBlock.subSuppliers.blockPos.name"), "blockPos");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(blockPos);

	public MineBlockTask(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<CompletableFuture>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledBlockPosSupplier = blockPos.get().compileCheckedNotNull(environment);
		return map->{
			var future = InGameFuture.breakBlock(compiledBlockPosSupplier.scriptApply(map));
			ScriptConfigs.addTask(future);
			return future;
		};
	}
}
