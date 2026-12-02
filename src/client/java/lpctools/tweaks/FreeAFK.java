package lpctools.tweaks;

import com.mojang.blaze3d.platform.InputConstants;
import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.BooleanConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.HotkeyThirdListConfig;
import lpctools.mixin.client.accessors.MouseHandlerAccessor;
import lpctools.util.DataUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.sdl.SDLKeyboard;

import static lpctools.lpcfymasaapi.LPCConfigStatics.addBooleanConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.listStack;

/**
 * FreeAFK：把鼠标交还给系统，但游戏照常运行，就像玩家还在操作一样。
 * <p>
 * 状态机只有两个输入：热键进入、<b>点击游戏窗口</b>返回。其他事情（被踢出服务器、别的模组打开界面、
 * 切换世界……）一律不参与判定，FreeAFK 也不会因为它们被清掉。
 * <p>
 * 输入拦截发生在 SDL 事件泵（{@code SDLEventHandlerMixin}），切掉的只是操作系统送来的物理键鼠；
 * 模组内部通过 {@code KeyMapping}、发包或直接调用游戏接口做的自动化不经过那里，不受影响。
 * 界面里的物理输入同样被切掉，唯一的例外是“点击本窗口”，那就是返回游戏。
 */
public class FreeAFK {
	public static final HotkeyThirdListConfig freeAFK = new HotkeyThirdListConfig(TweakConfigs.tweaks, "freeAFK", FreeAFK::onKeyAction);
	static { listStack.push(freeAFK); }
	public static final BooleanConfig releaseKeys = addBooleanConfig("releaseKeys", true);
	static { listStack.pop(); }
	/** 是否处于 FreeAFK 状态；SDL 事件泵的 mixin 靠它决定是否吞掉物理输入 */
	public static boolean isInFreeAFK = false;

	private static boolean onKeyAction(KeyAction action, IKeybind keybind) {
		if(action != KeyAction.PRESS) return false;
		Minecraft mc = Minecraft.getInstance();
		MouseHandler mouseHandler = mc.mouseHandler;
		if(((MouseHandlerAccessor)mouseHandler).getMouseGrabbed())
			InputConstants.releaseMouse(mc.getWindow(), mouseHandler.xpos(), mouseHandler.ypos());
		isInFreeAFK = true;
		if(releaseKeys.getBooleanValue()) {
			for (int scancode : freeAFK.getKeybind().getKeys()) {
				// malilib 的鼠标键存成 value - 100（左键 -99、中键 -98、右键 -97），不能走 keyPress
				if (scancode < 0) {
					mc.mouseHandler.onButton(
						mc.getWindow().handle(),
						new MouseButtonInfo(scancode + 100, SDLKeyboard.SDL_GetModState()), 0);
				}
				else {
					int keycode = SDLKeyboard.SDL_GetKeyFromScancode(scancode, (short)0, false);
					mc.keyboardHandler.keyPress(
						mc.getWindow().handle(), 0,
						new KeyEvent(scancode, keycode, SDLKeyboard.SDL_GetModState()));
				}
			}
		}
		DataUtils.clientMessage(Component.translatable("lpctools.tweaks.freeAFK.enter"), true);
		return true;
	}
	
	/** 玩家重新点击游戏窗口：唯一会交出输入、回到游戏的动作。这一下点击本身由 SDLEventHandlerMixin 吞掉 */
	public static void onReturnClick(@NotNull Minecraft mc) {
		if(!isInFreeAFK) return;
		isInFreeAFK = false;
		MouseHandler mouseHandler = mc.mouseHandler;
		if(((MouseHandlerAccessor)mouseHandler).getMouseGrabbed()) {
			InputConstants.grabMouse(mc.getWindow(), mouseHandler.xpos(), mouseHandler.ypos());
			// warp 本身会产生一次 motion 事件，不吞掉第一帧的话视角会被这次 warp 的位移甩一下
			// （原版 MouseHandler.grabMouse 里也是 grab 之后紧接着置这个标记）
			mouseHandler.setIgnoreFirstMove();
		}
		DataUtils.clientMessage(Component.translatable("lpctools.tweaks.freeAFK.leave"), true);
	}
}
