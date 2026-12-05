package lpctools.script.suppliers.Task;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.ScriptConfigs;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import lpctools.script.suppliers.ScriptUtils;
import lpctools.util.DirectionVectorPredicator;
import lpctools.util.inGame.InGameFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

@SuppressWarnings("rawtypes")
public class PlaceBlockTask extends AbstractSupplierWithTypeDeterminedSubSuppliers implements ITaskSupplier {
	protected final SupplierStorage<BlockPos> blockPos = ofStorage(BlockPos.class,
		Component.translatable("lpctools.script.suppliers.task.placeBlock.subSuppliers.blockPos.name"), "blockPos");
	protected final SupplierStorage<Block> blockToPlace = ofStorage(Block.class,
		Component.translatable("lpctools.script.suppliers.task.placeBlock.subSuppliers.blockToPlace.name"), "blockToPlace");
	protected final SupplierStorage<Object[]> possibleInteractDirections = ofStorage(Object[].class,
		Component.translatable("lpctools.script.suppliers.task.placeBlock.subSuppliers.possibleInteractDirections.name"), "possibleInteractDirections");
	protected final SupplierStorage<Object[]> possiblePlayerFacingDirections = ofStorage(Object[].class,
		Component.translatable("lpctools.script.suppliers.task.placeBlock.subSuppliers.possiblePlayerFacingDirections.name"), "possiblePlayerFacingDirections");
	protected final SupplierStorage<Object[]> possiblePlayerFacingDirectionsHorizontal = ofStorage(Object[].class,
		Component.translatable("lpctools.script.suppliers.task.placeBlock.subSuppliers.possiblePlayerFacingDirectionsHorizontal.name"), "possiblePlayerFacingDirectionsHorizontal");
	protected final SupplierStorage<Boolean> useOffhand = ofStorage(Boolean.class,
		Component.translatable("lpctools.script.suppliers.task.placeBlock.subSuppliers.useOffhand.name"), "useOffhand");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(blockPos, blockToPlace,
		possibleInteractDirections, possiblePlayerFacingDirections, possiblePlayerFacingDirectionsHorizontal, useOffhand);

	public PlaceBlockTask(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<CompletableFuture>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledBlockPosSupplier = blockPos.get().compileCheckedNotNull(environment);
		var compiledBlockSupplier = blockToPlace.get().compileCheckedNotNull(environment);
		var compiledDirectionSupplier = possibleInteractDirections.get().compile(environment);
		var compiledPossiblePlayerFacingDirections = possiblePlayerFacingDirections.get().compile(environment);
		var compiledPossiblePlayerFacingDirectionsHorizontal = possiblePlayerFacingDirectionsHorizontal.get().compile(environment);
		var compiledUseOffhandSupplier = useOffhand.get().compileCheckedNotNull(environment);
		return map->{
			Object[] possibleInteractDirectionsArray = compiledDirectionSupplier.scriptApply(map);
			Object[] possiblePlayerFacingDirectionsArray = compiledPossiblePlayerFacingDirections.scriptApply(map);
			Object[] possiblePlayerFacingDirectionsArrayHorizontal = compiledPossiblePlayerFacingDirectionsHorizontal.scriptApply(map);
			Predicate<Direction> possibleInteractDirections;
			DirectionVectorPredicator possiblePlayerDirectionNormal;
			DirectionVectorPredicator possiblePlayerDirectionHorizontal;
			DirectionVectorPredicator possiblePlayerDirection;
			possibleInteractDirections = ScriptUtils.directionContains(this, possibleInteractDirectionsArray);
			possiblePlayerDirectionNormal = ScriptUtils.directionVectorContains(this, possiblePlayerFacingDirectionsArray);
			possiblePlayerDirectionHorizontal = ScriptUtils.directionVectorContainsHorizontal(this, possiblePlayerFacingDirectionsArrayHorizontal);
			possiblePlayerDirection = (x, y, z) -> possiblePlayerDirectionNormal.test(x, y, z) || possiblePlayerDirectionHorizontal.test(x, y, z);
			var future = InGameFuture.placeBlock(compiledBlockPosSupplier.scriptApply(map), compiledBlockSupplier.scriptApply(map),
				compiledUseOffhandSupplier.scriptApply(map) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, false,
				possibleInteractDirections, possiblePlayerDirection);
			ScriptConfigs.addTask(future);
			return future;
		};
	}
}
