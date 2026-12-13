package lpctools.mixin.client.accessors.implementations;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import lpctools.mixinInterfaces.IStateHolderAccessor;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.Map;

@Mixin(StateHolder.class)
public class StateHolderMixin<O, S> implements IStateHolderAccessor<O, S> {
	@Shadow private Map<Property<?>, S[]> neighbours;

	@Shadow
	@Final
	private Reference2ObjectArrayMap<Property<?>, Comparable<?>> values;

	@Override @Unique public S lpcTools$setValueInternalEx(Property<?> property, int valueIndex) {
		return neighbours.get(property)[valueIndex];
	}
}
