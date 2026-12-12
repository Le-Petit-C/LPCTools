package lpctools.mixin.client.tweaks.freeAFK;

import lpctools.tweaks.FreeAFK;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.List;

/**
 * 鼠标物理输入的入口（26.2：GLFW 回调 → {@code minecraft.execute} → 这些方法）。
 * <ul>
 *     <li>{@code onMove} 把绝对坐标差累积成视角转动</li>
 *     <li>{@code onButton} 写 {@code isLeftPressed}/KeyMapping，还会在无界面时自动 {@code grabMouse()}</li>
 *     <li>{@code onScroll} 直接切快捷栏格子</li>
 *     <li>{@code onDrop} 把拖入的文件交给界面</li>
 * </ul>
 * FreeAFK 期间全部吞掉，物理松手也不会解除游戏里的按住状态（可以靠"按住键再进 AFK"模拟长按）。
 * 唯一放行的是"鼠标按在本窗口上"：那是返回游戏的动作，按下即退出并吞掉这次点击。
 * <p>
 * 按钮编号是 GLFW 的 0=左、1=右、2=中（{@code MouseHandler.onButton} 里就是这么比的）。
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow @Final private Minecraft minecraft;

	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void lpctools$freeAFKButton(long handle, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
		if(!FreeAFK.isInFreeAFK) return;
		if(handle != minecraft.getWindow().handle()) return;
		if(action == 1) FreeAFK.onReturnClick(minecraft);
		ci.cancel();
	}

	@Inject(method = "onMove", at = @At("HEAD"), cancellable = true)
	private void lpctools$freeAFKMove(long handle, double xpos, double ypos, CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void lpctools$freeAFKScroll(long handle, double xoffset, double yoffset, CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}

	@Inject(method = "onDrop", at = @At("HEAD"), cancellable = true)
	private void lpctools$freeAFKDrop(long handle, List<Path> files, int failedCount, CallbackInfo ci) {
		if(FreeAFK.isInFreeAFK) ci.cancel();
	}
}
