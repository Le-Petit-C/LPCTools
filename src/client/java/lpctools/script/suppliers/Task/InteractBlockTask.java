package lpctools.script.suppliers.Task;

import lpctools.script.*;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import lpctools.util.inGame.InGameFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

@SuppressWarnings("rawtypes")
public class InteractBlockTask extends AbstractSupplierWithTypeDeterminedSubSuppliers implements ITaskSupplier {
	protected final SupplierStorage<BlockPos> blockPos = ofStorage(BlockPos.class,
		Component.translatable("lpctools.script.suppliers.task.interactBlockEx.subSuppliers.blockPos.name"), "blockPos");
	protected final SupplierStorage<Direction> direction = ofStorage(Direction.class,
		Component.translatable("lpctools.script.suppliers.task.interactBlockEx.subSuppliers.direction.name"), "direction");
	protected final SupplierStorage<Boolean> useOffhand = ofStorage(Boolean.class,
		Component.translatable("lpctools.script.suppliers.task.interactBlockEx.subSuppliers.useOffhand.name"), "useOffhand");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(blockPos, direction, useOffhand);

	public InteractBlockTask(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<CompletableFuture>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledBlockPosSupplier = blockPos.get().compileCheckedNotNull(environment);
		var compiledDirectionSupplier = direction.get().compileCheckedNotNull(environment);
		var compiledUseOffhandSupplier = useOffhand.get().compileCheckedNotNull(environment);
		return map->{
			var future = InGameFuture.interactBlock(compiledBlockPosSupplier.scriptApply(map), compiledDirectionSupplier.scriptApply(map),
				compiledUseOffhandSupplier.scriptApply(map) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
			ScriptConfigs.addTask(future);
			return future;
		};
	}
}
