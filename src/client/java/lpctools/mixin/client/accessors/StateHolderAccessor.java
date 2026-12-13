package lpctools.mixin.client.accessors;

import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import lpctools.mixinInterfaces.IStateHolderAccessor;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StateHolder.class)
public interface StateHolderAccessor<O, S> extends IStateHolderAccessor<O, S> {
	@Accessor Reference2ObjectArrayMap<Property<?>, Comparable<?>> getValues();
}
