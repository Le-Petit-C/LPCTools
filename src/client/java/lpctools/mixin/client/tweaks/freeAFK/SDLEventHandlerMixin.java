package lpctools.mixin.client.tweaks.freeAFK;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.SDLEventHandler;
import com.mojang.blaze3d.platform.Window;
import lpctools.tweaks.FreeAFK;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDLEvents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 在 SDL 事件泵这一层把物理输入全部丢掉。这是“输入”唯一的入口，所以模组内部通过
 * {@code KeyMapping}、发包、直接调用游戏接口做的自动化完全不经过这里，不受影响。
 * <p>
 * 两条原则（都来自 FreeAFK 的语义：游戏要一直以为玩家还在按着原来的键、窗口还有焦点）：
 * <ol>
 *     <li><b>输入一个都不放行</b>，包括按键抬起、鼠标抬起，也包括界面里的输入。挂机时物理松手
 *     不会解除游戏里的按住状态，玩家可以靠“按住键再进 FreeAFK”模拟长按；界面也不会被物理键鼠操作。</li>
 *     <li><b>窗口事件照常处理，但焦点事件不交出去</b>。窗口事件（尺寸/最小化/关闭请求/全屏）必须处理，
 *     否则挂机时关不掉窗口、拖完大小后画面停在旧尺寸；焦点事件(526/527)丢掉才能让
 *     {@code Window.isFocused()} 一直为 true——游戏不会认为自己失焦，也就不走暂停/降帧那条路。</li>
 * </ol>
 * 唯一放行的输入是“鼠标按在本窗口上”：那是返回游戏的动作（界面里也生效），按下即退出并吞掉整次点击。
 * <p>
 * 事件类型（SDL3）：768/769 键按下/抬起，1024 鼠标移动，1025/1026 鼠标按下/抬起，1027 滚轮，
 * 526/527 窗口获得/失去焦点。
 */
@Mixin(SDLEventHandler.class)
public class SDLEventHandlerMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private Window window;
	
	@WrapOperation(method = "pollEvents",
		at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLEvents;SDL_PollEvent(Lorg/lwjgl/sdl/SDL_Event;)Z"))
	boolean wrapPollEvent(SDL_Event event, Operation<Boolean> original) {
		if(!FreeAFK.isInFreeAFK) return original.call(event);
		while(original.call(event)) {
			int type = event.type();
			// 768 以下全是窗口/显示事件（SDL: 窗口 0x200~0x20F、显示 0x150~0x15F、QUIT 0x100）。
			// Mojang 自己也用 768 当“输入事件”区间的起点
			if(type < 768) {
				// 焦点事件不交出去：让游戏一直以为窗口还有焦点（否则会触发失焦暂停、独占全屏下还会降帧）
				if(type != 526 && type != 527) window.handleEvent(event);
				continue;
			}
			// 1025 = MOUSE_BUTTON_DOWN：点击本窗口 = 返回游戏，界面里也算；整次点击吞掉
			if(type == 1025 && SDLEvents.SDL_GetWindowFromEvent(event) == window.handle()) {
				Minecraft.getInstance().execute(()->FreeAFK.onReturnClick(minecraft));
				return false;
			}
			// 其余输入（键盘按下/抬起、鼠标移动/抬起、滚轮、文本、拖放）全部丢弃
		}
		return false;
	}
}
