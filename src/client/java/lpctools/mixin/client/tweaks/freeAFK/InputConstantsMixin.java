package lpctools.mixin.client.tweaks.freeAFK;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import lpctools.tweaks.FreeAFK;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(InputConstants.class)
public class InputConstantsMixin {
	@WrapMethod(method = "grabMouse")
	private static void disableGrab(Window window, double xpos, double ypos, Operation<Void> original) {
		if(!FreeAFK.isInFreeAFK) original.call(window, xpos, ypos);
	}
	@WrapMethod(method = "releaseMouse")
	private static void disableRelease(Window window, double xpos, double ypos, Operation<Void> original) {
		if(!FreeAFK.isInFreeAFK) original.call(window, xpos, ypos);
	}
}
