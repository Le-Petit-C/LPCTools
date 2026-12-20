package lpctools.mixin.client.accessors;

import net.minecraft.core.Holder;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemStack.class)
public interface ItemStackAccessor {
	@Invoker("<init>") static ItemStack lpctools$createItemStack(final Holder<Item> item, final int count, final PatchedDataComponentMap components) { throw new AssertionError(); }
}
