package lpctools.tweaks;

import fi.dy.masa.malilib.hotkeys.IKeybind;
import fi.dy.masa.malilib.hotkeys.KeyAction;
import fi.dy.masa.malilib.hotkeys.KeybindSettings;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.HotkeyConfig;
import lpctools.mixin.client.accessors.AbstractContainerScreenAccessor;
import lpctools.util.DataUtils;
import lpctools.util.ItemUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class CopyHoveredItem {
	/** GUI上下文的热键：只在打开了界面时生效。按下后把光标悬停槽位中的物品复制成give指令放到剪贴板 */
	public static final HotkeyConfig copyHoveredItem = new HotkeyConfig(
		TweakConfigs.tweaks, "copyHoveredItem", KeybindSettings.GUI, null, CopyHoveredItem::copyHoveredItemCallback);
	
	/** 提示信息用聊天消息而非actionbar：按下这个热键时界面是打开的，actionbar会被界面挡住看不见 */
	private static void message(String suffixKey, Object... args) {
		DataUtils.clientMessage(Component.translatable("lpctools.tweaks.copyHoveredItem." + suffixKey, args), false);
	}
	
	private static boolean copyHoveredItemCallback(KeyAction keyAction, IKeybind iKeybind) {
		Minecraft mc = Minecraft.getInstance();
		if(!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			message("noContainerScreen");
			return true;
		}
		// hoveredSlot在渲染时更新，刚打开界面的那一瞬间可能还是空的，此时按“光标下没有物品”处理
		SlotWidget slot = ((AbstractContainerScreenAccessor)screen).invokeGetHoveredSlot();
		if(slot == null || !slot.slot().hasItem()) {
			message("noItem");
			return true;
		}
		ItemStack stack = slot.slot().getItem();
		if(mc.level == null) return true;
		String itemArgument = ItemUtils.toGiveArgument(stack, mc.level.registryAccess());
		if(itemArgument == null) {
			message("encodeFailed");
			return true;
		}
		String command = "/give @s " + itemArgument;
		mc.keyboardHandler.setClipboard(command);
		message("copied", stack.getHoverName(), stack.getCount());
		return true;
	}
}
