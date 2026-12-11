package lpctools.mixin.client.tweaks.freeAFK;

import com.mojang.blaze3d.platform.Window;
import lpctools.tweaks.FreeAFK;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.2 的焦点事件来自 GLFW 的 window focus 回调，最终落到 {@code Window.onFocus}。
 * FreeAFK 期间不再更新 {@code focused}，让游戏一直以为窗口还有焦点：
 * 否则失焦 500ms 后 {@code Minecraft.pauseIfInactive()} 会打开暂停界面
 * （releaseAll + {@code screen != null} + 单人暂停），FreeAFK 就白做了。
 * <p>
 * 单人和多人行为一致：AFK 期间窗口切出去，游戏仍然按"有焦点"继续跑。
 */
@Mixin(Window.class)
public class WindowMixin {
	@Inject(method = "onFocus", at = @At("HEAD"), cancellable = true)
	private void lpctools$keepFocusStateInFreeAFK(long handle, boolean focused, CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}
}
