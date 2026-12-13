package lpctools.mixinInterfaces;


import net.minecraft.world.level.block.state.properties.Property;

public interface IStateHolderAccessor<O, S> {
	S lpcTools$setValueInternalEx(Property<?> property, int valueIndex);
}
