package lpctools.mixin.client.accessors.implementations;

import lpctools.mixinInterfaces.IStateHolderAccessor;
import net.minecraft.world.level.block.state.StateHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(StateHolder.class)
public class StateHolderMixin<O, S> implements IStateHolderAccessor<O, S> {
	@Shadow private S[][] neighbors;

	@Override @Unique public S lpcTools$setValueInternalEx(final int propertyIndex, final int valueIndex) {
		return neighbors[propertyIndex][valueIndex];
	}
}
