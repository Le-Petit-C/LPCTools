package lpctools.mixin.client.accessors;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	/** 光标当前悬停的槽位，每帧渲染时更新；没有悬停任何槽位时为null */
	@Accessor("hoveredSlot") Slot lpctools$getHoveredSlot();
}
