package lpctools.mixin.client.tweaks.freeAFK;

import lpctools.tweaks.FreeAFK;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 键盘物理输入的入口（26.2：GLFW 回调 → {@code minecraft.execute} → 这些方法）。
 * 原版在 {@code keyPress} 里写 KeyMapping、处理 Esc 暂停/F3 调试键，malilib 的热键也挂在这个方法上。
 * <p>
 * FreeAFK 期间把按键、字符、输入法预编辑全部吞掉（包括按键抬起和界面里的输入），
 * 这样物理松手不会解除游戏里的按住状态。
 * FreeAFK 自己进入时发出的"释放热键按键"在置位之前调用，所以不会被这里拦掉。
 */
@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void lpctools$freeAFKKeyPress(long handle, int action, KeyEvent event, CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}

	@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
	private void lpctools$freeAFKCharTyped(long handle, CharacterEvent event, CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}

	@Inject(method = "preeditCallback", at = @At("HEAD"), cancellable = true)
	private void lpctools$freeAFKPreedit(long handle, PreeditEvent event, CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}
}
