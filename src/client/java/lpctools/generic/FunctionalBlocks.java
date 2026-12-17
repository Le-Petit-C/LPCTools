package lpctools.generic;

import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.BlockListConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigReadable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

public class FunctionalBlocks extends BlockListConfig {
	public static final ImmutableList<Block> scannedFunctionalBlocks;
	// 通过参数类型定位基类方法，避免在混淆/重映射环境中硬编码的方法名失效
	private static final Method USE_ITEM_ON = findBaseMethod(
		ItemStack.class, BlockState.class, Level.class, BlockPos.class, Player.class, InteractionHand.class, BlockHitResult.class);
	private static final Method USE_WITHOUT_ITEM = findBaseMethod(
		BlockState.class, Level.class, BlockPos.class, Player.class, BlockHitResult.class);

	FunctionalBlocks(@NotNull ILPCConfigReadable parent, String nameKey) {
		super(parent, nameKey, scannedFunctionalBlocks, null);
	}
	static {
		Object2BooleanOpenHashMap<Class<?>> cache = new Object2BooleanOpenHashMap<>();
		var builder = ImmutableList.<Block>builder();
		BuiltInRegistries.BLOCK.forEach(block -> {
			if(overridesUseMethod(block.getClass(), cache)) builder.add(block);
		});
		scannedFunctionalBlocks = builder.build();
	}

	// 沿继承链检查是否重写了 useItemOn / useWithoutItem（任意一层声明即为有功能）
	private static boolean overridesUseMethod(Class<?> blockClass, Object2BooleanOpenHashMap<Class<?>> cache) {
		if(cache.containsKey(blockClass)) return cache.getBoolean(blockClass);
		boolean res;
		if(blockClass == BlockBehaviour.class) res = false;
		else if(overrides(blockClass, USE_ITEM_ON) || overrides(blockClass, USE_WITHOUT_ITEM))
			res = true;
		else res = overridesUseMethod(blockClass.getSuperclass(), cache);
		cache.put(blockClass, res);
		return res;
	}

	private static Method findBaseMethod(Class<?>... paramTypes) {
		Method found = null;
		for(Method method : BlockBehaviour.class.getDeclaredMethods()) {
			if(Modifier.isStatic(method.getModifiers())) continue;
			if(method.getReturnType() != InteractionResult.class) continue;
			if(!Arrays.equals(method.getParameterTypes(), paramTypes)) continue;
			if(found != null)
				throw new IllegalStateException("Ambiguous BlockBehaviour method for parameter types: " + Arrays.toString(paramTypes));
			found = method;
		}
		if(found == null)
			throw new IllegalStateException("Unable to find BlockBehaviour method for parameter types: " + Arrays.toString(paramTypes));
		return found;
	}

	private static boolean overrides(Class<?> clazz, Method baseMethod) {
		try {
			clazz.getDeclaredMethod(baseMethod.getName(), baseMethod.getParameterTypes());
			return true;
		} catch(NoSuchMethodException ignored) {}
		return false;
	}
}
