package lpctools.script.suppliers.ControlFlowIssue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.editScreen.WidthAutoAdjustButtonGeneric;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;

import static lpctools.lpcfymasaapi.LPCConfigUtils.warnFailedLoadingConfig;

public class ClickSlot extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IControlFlowIssueSupplier {
	protected final SupplierStorage<Integer> slotId = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.controlFlowIssue.clickSlot.subSuppliers.slotId.name"), "slotId");
	protected final SupplierStorage<Integer> button = ofStorage(Integer.class,
		Component.translatable("lpctools.script.suppliers.controlFlowIssue.clickSlot.subSuppliers.button.name"), "button");
	protected ContainerInput slotActionType = ContainerInput.PICKUP;
	protected @Nullable WidthAutoAdjustButtonGeneric actionTypeButton;
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(slotId, button);
	
	public static final String slotActionTypeJsonKey = "slotActionType";
	
	public ClickSlot(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override protected ArrayList<Object> buildWidgets(ArrayList<Object> res) {
		super.buildWidgets(res);
		if(actionTypeButton == null){
			var finalButton = new WidthAutoAdjustButtonGeneric(
				getDisplayWidget(), 0, 0, 20, slotActionType.name(), null);
			finalButton.setActionListener((_, mouseButton)->{
				int idx = slotActionType.id();
				var arr = ContainerInput.values();
				if(mouseButton == 0) slotActionType = (idx >= arr.length - 1) ? arr[0] : arr[idx + 1];
				else slotActionType = (idx <= 0) ? arr[arr.length - 1] : arr[idx - 1];
				finalButton.setDisplayString(slotActionType.name());
				return true;
			});
			actionTypeButton = finalButton;
		}
		res.add(actionTypeButton);
		return res;
	}
	
	@Override public @Nullable JsonElement getAsJsonElement() {
		JsonObject res = getASWTDSSAsJsonElement(this);
		res.addProperty(slotActionTypeJsonKey, slotActionType.name());
		return res;
	}
	
	@Override public void setValueFromJsonElement(@Nullable JsonElement element) {
		if(element == null) return;
		if (!(element instanceof JsonObject object)) {
			warnFailedLoadingConfig(className, element);
			return;
		}
		if(object.get(slotActionTypeJsonKey) instanceof JsonElement element1){
			if(element1 instanceof JsonPrimitive primitive){
				try {
					slotActionType = ContainerInput.valueOf(ContainerInput.class, primitive.getAsString());
				} catch (IllegalArgumentException ignored){
					warnFailedLoadingConfig("ClickSlot.slotActionType", primitive);
				}
			}
			else warnFailedLoadingConfig("ClickSlot.slotActionType", element1);
		}
		setASWTDSSValueFromJsonObject(this, object);
	}
	
	@Override public @NotNull ScriptNotNullSupplier<ControlFlowIssue>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledSlotIdSupplier = slotId.get().compileCheckedNotNull(environment);
		var compiledButtonSupplier = button.get().compileCheckedNotNull(environment);
		return map->{
			var client = Minecraft.getInstance();
			var player = client.player;
			var itm = client.gameMode;
			if (itm != null && player != null)
				itm.handleContainerInput(player.containerMenu.containerId,
					compiledSlotIdSupplier.scriptApply(map),
					compiledButtonSupplier.scriptApply(map),
					slotActionType,
					player);
			return ControlFlowIssue.NO_ISSUE;
		};
	}
}
