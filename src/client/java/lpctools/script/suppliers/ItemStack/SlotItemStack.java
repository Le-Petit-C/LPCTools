package lpctools.script.suppliers.ItemStack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.editScreen.WidthAutoAdjustButtonGeneric;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import lpctools.script.utils.StackGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;

import static lpctools.lpcfymasaapi.LPCConfigUtils.warnFailedLoadingConfig;

public class SlotItemStack extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IItemStackSupplier{
	protected final SupplierStorage<Entity> entity = ofStorage(Entity.class,
		Component.translatable("lpctools.script.suppliers.itemStack.slotItemStack.subSuppliers.entity.name"), "entity");
	protected @NotNull StackGetter getter = StackGetter.values()[0];
	protected @Nullable WidthAutoAdjustButtonGeneric cycleButton;
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(entity);
	public static final String getterJsonKey = "getter";
	
	public SlotItemStack(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override protected ArrayList<Object> buildWidgets(ArrayList<Object> res) {
		super.buildWidgets(res);
		if(cycleButton == null) {
			cycleButton = new WidthAutoAdjustButtonGeneric(getDisplayWidget(), 0, 0, 20, getter.name.getString(), null);
			cycleButton.setActionListener((_, mouseButton)->{
				boolean forward;
				switch (mouseButton) {
					case InputConstants.MOUSE_BUTTON_LEFT -> forward = true;
					case InputConstants.MOUSE_BUTTON_RIGHT -> forward = false;
					default -> { return true; }
				}
				getter = getter.cycle(forward);
				cycleButton.setDisplayString(getter.name.getString());
				return true;
			});
		}
		res.add(cycleButton);
		return res;
	}
	
	@Override public @Nullable JsonElement getAsJsonElement() {
		var object = getASWTDSSAsJsonElement(this);
		object.addProperty(getterJsonKey, getter.id);
		return object;
	}
	
	@Override public void setValueFromJsonElement(@Nullable JsonElement element) {
		if(element == null) return;
		if (!(element instanceof JsonObject object)) {
			warnFailedLoadingConfig(className, element);
			return;
		}
		setASWTDSSValueFromJsonObject(this, object);
		if(object.get(getterJsonKey) instanceof JsonElement element1){
			if(element1 instanceof JsonPrimitive primitive &&
				StackGetter.fromId(primitive.getAsString()) instanceof StackGetter stackGetter)
				getter = stackGetter;
			else warnFailedLoadingConfig(className + '.' + getterJsonKey, element1);
		}
	}
	
	@Override public @NotNull ScriptNotNullSupplier<ItemStack>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledEntitySupplier = entity.get().compileCheckedNotNull(environment);
		return map->{
			if(compiledEntitySupplier.scriptApply(map) instanceof LivingEntity livingEntity)
				return getter.getEntityStack(livingEntity);
			else return ItemStack.EMPTY;
		};
	}
}
