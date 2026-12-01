package lpctools.mixin.client.tweaks.freeAFK;

import com.mojang.blaze3d.platform.InputConstants;
import lpctools.tweaks.FreeAFK;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InputConstants.class)
public class InputConstantsMixin {
	@Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
	private static void disableGrab(CallbackInfo ci) { if(FreeAFK.isInFreeAFK) ci.cancel(); }
	@Inject(method = "releaseMouse", at = @At("HEAD"), cancellable = true)
	private static void disableRelease(CallbackInfo ci) { if(FreeAFK.isInFreeAFK) ci.cancel(); }
}
