package lpctools.script.suppliers.BlockState;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class BlockStateInWorld extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IBlockStateSupplier {
	protected final SupplierStorage<BlockPos> blockPos = ofStorage(BlockPos.class,
		Component.translatable("lpctools.script.suppliers.blockState.blockStateInWorld.subSuppliers.blockPos.name"), "blockPos");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(blockPos);
	
	public BlockStateInWorld(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<BlockState>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var blockPosSupplier = blockPos.get().compileCheckedNotNull(environment);
		return map->{
			var world = Minecraft.getInstance().level;
			if(world != null) {
				var pos = blockPosSupplier.scriptApply(map);
				return world.getBlockState(pos);
			}
			else return Blocks.VOID_AIR.defaultBlockState();
		};
	}
}
