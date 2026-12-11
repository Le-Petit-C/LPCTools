package lpctools.lpcfymasaapi.configButtons.uniqueConfigs;

import com.google.gson.JsonElement;
import fi.dy.masa.malilib.gui.button.IButtonActionListener;
import lpctools.lpcfymasaapi.configButtons.UpdateTodo;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigReadable;
import lpctools.lpcfymasaapi.interfaces.ILPCValueChangeCallback;
import lpctools.lpcfymasaapi.interfaces.SimpleDirtyImpl;
import lpctools.lpcfymasaapi.screen.*;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class BlockStateSelectionConfig extends LPCUniqueConfigBase implements SimpleDirtyImpl {
	protected BlockStateSelection selection;
	public final @NotNull BlockStateSelection defaultValue;
	final DirtyState dirty = new DirtyState();
	@Override public DirtyState getDirty() { return dirty; }
	public BlockStateSelectionConfig(@NotNull ILPCConfigReadable parent, @NotNull String nameKey, @NotNull BlockStateSelection defaultValue, @Nullable ILPCValueChangeCallback callback) {
		super(parent, nameKey, callback);
		this.selection = this.defaultValue = defaultValue;
	}
	@Override public void getButtonOptions(ButtonOptionArrayList res) {
		res.add(-1, (IButtonActionListener) null, null, (x, y, w, h, key, listener, consumer, reset)->
			consumer.addButton(new BlockStateSelectionButton(selection, x + w / 2, y + h / 2, selection.buildHoverStrings()), null));
		res.add(1, (_, _)-> chooseState(), () -> selection.name().getString(), buttonGenericAllocator);
	}
	public BlockStateSelection getSelection() { return selection; }

	public void setSelection(BlockStateSelection selection){
		this.selection = selection;
		onValueChanged();
	}

	private void chooseState(){
		BlockStateSelectionScreen screen = BlockStateSelectionScreen.ofAllBlocks(9, 6, this::setSelection);
		Minecraft client = Minecraft.getInstance();
		client.gui.setScreen(null); // TODO 检查父screen在此处removed()后再渲染会不会发生异常
		Minecraft.getInstance().setScreenAndShow(screen);
	}

	@Override public @Nullable JsonElement getAsJsonElement() {
		return selection.serializeToJson();
	}

	@Override public UpdateTodo setValueFromJsonElementEx(@NotNull JsonElement element) {
		BlockStateSelection parsed = BlockStateSelection.fromJson(element);
		if(parsed == null) return setValueFailed(element);
		var res = new UpdateTodo().valueChanged(!parsed.equals(this.selection));
		this.selection = parsed;
		return res;
	}
}
