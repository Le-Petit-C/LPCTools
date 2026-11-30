package lpctools.mixin.client.tweaks.freeAFK;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import lpctools.tweaks.FreeAFK;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@WrapOperation(method = "grabMouse", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/InputConstants;grabMouse(Lcom/mojang/blaze3d/platform/Window;DD)V"))
	void disableGrab(Window window, double xpos, double ypos, Operation<Void> original) {
		if(!FreeAFK.isInFreeAFK) original.call(window, xpos, ypos);
	}
	@WrapOperation(method = "releaseMouse", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/InputConstants;releaseMouse(Lcom/mojang/blaze3d/platform/Window;DD)V"))
	void disableRelease(Window window, double xpos, double ypos, Operation<Void> original) {
		if(!FreeAFK.isInFreeAFK) original.call(window, xpos, ypos);
	}
}
