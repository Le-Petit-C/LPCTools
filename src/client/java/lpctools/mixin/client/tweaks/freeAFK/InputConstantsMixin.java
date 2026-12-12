package lpctools.mixin.client.tweaks.freeAFK;

import com.mojang.blaze3d.platform.InputConstants;
import lpctools.tweaks.FreeAFK;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.2 的光标抓取/释放统一走 {@code InputConstants.grabOrReleaseMouse}（GLFW 的 cursor mode）。
 * FreeAFK 期间把它整个挡掉：这样 {@code MouseHandler.grabMouse/releaseMouse}、窗口尺寸变化等任何路径
 * 都不能把光标抢回去或者把它 warp 到窗口中心，光标始终保持放出的状态。
 * <p>
 * FreeAFK 自己的两次调用都在标志位切换的"外侧"（进入时先释放再置位，返回时先清位再抓取），所以不受影响。
 */
@Mixin(InputConstants.class)
public class InputConstantsMixin {
	@Inject(method = "grabOrReleaseMouse", at = @At("HEAD"), cancellable = true)
	private static void lpctools$blockCursorModeInFreeAFK(CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}
}
