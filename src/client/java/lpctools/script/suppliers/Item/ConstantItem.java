package lpctools.script.suppliers.Item;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import lpctools.lpcfymasaapi.screen.ChooseItemScreen;
import lpctools.lpcfymasaapi.screen.ItemButton;
import lpctools.script.AbstractScript;
import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.editScreen.WidthAutoAdjustButtonGeneric;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.util.DataUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static lpctools.lpcfymasaapi.LPCConfigUtils.warnFailedLoadingConfig;

public class ConstantItem extends AbstractScript implements IItemSupplier {
	private @NotNull Item item = Items.AIR;
	private @Nullable ItemButton itemButton;
	private @Nullable WidthAutoAdjustButtonGeneric selectButton;
	public ConstantItem(IScriptWithSubScript parent) {super(parent);}
	@Override public @NotNull ScriptNotNullSupplier<Item>
	compileNotNull(CompileEnvironment environment) {
		var item = this.item;
		return _->item;
	}
	
	@Override public @Nullable JsonElement getAsJsonElement() {return new JsonPrimitive(DataUtils.getItemId(item));}
	@Override public void setValueFromJsonElement(@Nullable JsonElement element) {
		if (element == null) return;
		if(element instanceof JsonPrimitive primitive &&
			DataUtils.getItemFromId(primitive.getAsString(), false) instanceof Item i)
			item = i;
		else warnFailedLoadingConfig("ConstantItem", element);
	}
	@Override public @Nullable Iterable<?> getWidgets() {return List.of(getItemButton(), getSelectButton());}
	
	public void setItem(Item item){
		this.item = item;
		getItemButton().setItem(item);
		getSelectButton().setDisplayString(DataUtils.getItemId(item));
	}
	
	private @NotNull ItemButton getItemButton(){
		if(itemButton == null) itemButton = new ItemButton(item.asItem(), 0, 0, List.of());
		return itemButton;
	}
	
	private @NotNull WidthAutoAdjustButtonGeneric getSelectButton(){
		if(selectButton == null) {
			selectButton = new WidthAutoAdjustButtonGeneric(
				getDisplayWidget(), 0, 0, 20, DataUtils.getItemId(item), null);
			selectButton.setActionListener(
				(_, _)->{
					ChooseItemScreen screen = ChooseItemScreen.ofAllItems(9, 6, this::setItem);
					var client = Minecraft.getInstance();
					screen.setParent(client.gui.screen());
					client.gui.setScreen(null);// TODO check
					Minecraft.getInstance().setScreenAndShow(screen);
					return true;
				}
			);
		}
		return selectButton;
	}
}
