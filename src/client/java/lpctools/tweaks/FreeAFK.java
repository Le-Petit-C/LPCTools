package lpctools.tweaks;

import com.mojang.blaze3d.platform.InputConstants;
import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.BooleanConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.HotkeyThirdListConfig;
import lpctools.mixin.client.accessors.KeyboardHandlerAccessor;
import lpctools.mixin.client.accessors.MouseHandlerAccessor;
import lpctools.util.DataUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import static lpctools.lpcfymasaapi.LPCConfigStatics.addBooleanConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.listStack;

/**
 * FreeAFK：把鼠标交还给系统，但游戏照常运行，就像玩家还在操作一样。
 * <p>
 * 状态机只有两个输入：热键进入、<b>点击游戏窗口</b>返回。其他事情（被踢出服务器、别的模组打开界面、
 * 切换世界……）一律不参与判定，FreeAFK 也不会因为它们被清掉。
 * <p>
 * 输入拦截发生在 {@code MouseHandler}/{@code KeyboardHandler} 的方法入口（26.2 是 GLFW 回调 →
 * {@code minecraft.execute} → 这些方法），窗口焦点在 {@code Window.onFocus} 吞掉，光标模式在
 * {@code InputConstants.grabOrReleaseMouse} 挡住。切掉的只是操作系统送来的物理输入，
 * 模组内部通过 {@code KeyMapping}、发包或直接调用游戏接口做的自动化不经过那里，不受影响。
 * <p>
 * 鼠标在 AFK 期间保持 {@code mouseGrabbed = true} 而光标实际是放出的，所以按原版那几条
 * {@code isMouseGrabbed()} 判断的行为（例如 {@code continueAttack}）和正常游玩时一致。
 */
public class FreeAFK {
	public static final HotkeyThirdListConfig freeAFK = new HotkeyThirdListConfig(TweakConfigs.tweaks, "freeAFK", FreeAFK::onKeyAction);
	static { listStack.push(freeAFK); }
	public static final BooleanConfig releaseKeys = addBooleanConfig("releaseKeys", true);
	static { listStack.pop(); }
	/** 是否处于 FreeAFK 状态；所有输入拦截 mixin 都靠它决定是否放行 */
	public static boolean isInFreeAFK = false;

	private static boolean onKeyAction(KeyAction action, IKeybind keybind) {
		if(action != KeyAction.PRESS) return false;
		Minecraft mc = Minecraft.getInstance();
		MouseHandler mouseHandler = mc.mouseHandler;
		MouseHandlerAccessor mouseAccessor = (MouseHandlerAccessor)mouseHandler;
		// 这两步必须在置位之前：输入拦截器都是按 isInFreeAFK 判定的，置位后它们就发不出去了
		if(mouseAccessor.getMouseGrabbed())
			InputConstants.grabOrReleaseMouse(mc.getWindow(), InputConstants.CURSOR_NORMAL, mouseHandler.xpos(), mouseHandler.ypos());
		if(releaseKeys.getBooleanValue()) {
			KeyboardHandlerAccessor keyboardAccessor = (KeyboardHandlerAccessor)mc.keyboardHandler;
			for(int key : freeAFK.getKeybind().getKeys()) {
				// 鼠标键：malilib 存成 value - 100（0 左键、1 右键、2 中键）
				if(key < 0)
					mouseAccessor.invokeOnButton(mc.getWindow().handle(), new MouseButtonInfo(key + 100, 0), 0);
				// 键盘键：26.2 用的是 GLFW keysym，scancode 只是为了事件完整
				else
					keyboardAccessor.invokeKeyPress(mc.getWindow().handle(), 0,
						new KeyEvent(key, GLFW.glfwGetKeyScancode(key), 0));
			}
		}
		isInFreeAFK = true;
		DataUtils.clientMessage(Component.translatable("lpctools.tweaks.freeAFK.enter"), true);
		return true;
	}

	/** 玩家重新点击游戏窗口：唯一会交出输入、回到游戏的动作。这一下点击本身由 MouseHandlerMixin 吞掉 */
	public static void onReturnClick(@NotNull Minecraft mc) {
		if(!isInFreeAFK) return;
		isInFreeAFK = false;
		MouseHandler mouseHandler = mc.mouseHandler;
		if(((MouseHandlerAccessor)mouseHandler).getMouseGrabbed()) {
			InputConstants.grabOrReleaseMouse(mc.getWindow(), InputConstants.CURSOR_DISABLED, mouseHandler.xpos(), mouseHandler.ypos());
			// warp 本身会产生一次 motion 事件，不吞掉第一帧的话视角会被这次 warp 的位移甩一下
			// （原版 MouseHandler.grabMouse 里也是抓取之后紧接着置这个标记）
			mouseHandler.setIgnoreFirstMove();
		}
		DataUtils.clientMessage(Component.translatable("lpctools.tweaks.freeAFK.leave"), true);
	}
}
