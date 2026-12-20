package lpctools.mixin.client.accessors;

import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemStack.class)
public interface ItemStackAccessor {
	@Invoker("<init>") static ItemStack lpctools$createItemStack(ItemLike itemLike, int i, PatchedDataComponentMap patchedDataComponentMap) { throw new AssertionError(); }
}
