package lpctools.mixin.client.accessors;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
	@Accessor boolean getMouseGrabbed();
	@Invoker("onButton") void invokeOnButton(long handle, MouseButtonInfo buttonInfo, int action);
}
