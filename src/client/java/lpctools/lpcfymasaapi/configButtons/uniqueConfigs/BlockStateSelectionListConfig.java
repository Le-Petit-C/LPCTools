package lpctools.lpcfymasaapi.configButtons.uniqueConfigs;

import com.google.common.collect.ImmutableSet;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigReadable;
import lpctools.lpcfymasaapi.interfaces.ILPCValueChangeCallback;
import lpctools.lpcfymasaapi.screen.BlockStateSelection;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class BlockStateSelectionListConfig extends ConfigListConfig<BlockStateSelectionConfig>
		implements Registries.ClientTagsUpdated, QuietAutoCloseable {
	private ImmutableSet<BlockState> states = ImmutableSet.of();
	// 标签更新事件在客户端线程触发，读在渲染线程，保持 volatile
	private volatile boolean needUpdate = true;

	public BlockStateSelectionListConfig(@NotNull ILPCConfigReadable parent, String nameKey, @Nullable Iterable<? extends BlockStateSelection> defaultValue, @Nullable ILPCValueChangeCallback callback) {
		super(parent, nameKey, config->new BlockStateSelectionConfig(config, "state", BlockStateSelection.ofNull(), config::onValueChanged), callback);
		Registries.CLIENT_TAGS_UPDATED.register(this);
		if (defaultValue != null) {
			setBlockStates(defaultValue);
			setCurrentAsDefault(false);
		}
	}

	public BlockStateSelectionListConfig(@NotNull ILPCConfigReadable parent, String nameKey, @Nullable Iterable<? extends BlockStateSelection> defaultValue) {
		this(parent, nameKey, defaultValue, null);
	}
	
	public boolean contains(BlockState state){
		tryUpdate();
		return states.contains(state);
	}
	
	public ImmutableSet<BlockState> getBlockStates(){
		tryUpdate();
		return states;
	}
	
	public void setBlockStates(Iterable<? extends BlockStateSelection> selections) {
		subConfigs.clear();
		for(var selection : selections) allocateAndAddConfig().setSelection(selection);
		onValueChanged();
	}
	
	public void tryUpdate(){
		if(!needUpdate) return;
		needUpdate = false;
		ImmutableSet.Builder<BlockState> builder = ImmutableSet.builder();
		for(var config : iterateConfigs())
			config.getSelection().forAllStates(builder::add);
		states = builder.build();
	}

	/** 标签被重新绑定（换世界、单人 /reload、多人服务端重发 tags）后并集要重算 */
	@Override public void onClientTagsUpdated() {
		needUpdate = true;
		onValueChanged();
	}
	
	@Override public void onValueChanged() {
		needUpdate = true;
		super.onValueChanged();
	}

	@Override public void close() {
		Registries.CLIENT_TAGS_UPDATED.unregister(this);
		try {
			super.close();
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
