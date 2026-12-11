package lpctools;

import com.mojang.brigadier.StringReader;
import lpctools.util.ItemUtils;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 校验 {@link ItemUtils#toItemArgument} 生成的物品参数能否被原版 {@link ItemParser} 解析，<br>
 * 并且解析出的组件与原始组件一致（用重新编码成NBT后的SNBT做结构比较）。<br>
 * 不真的构造 ItemStack：26.3 的物品默认组件要在数据包重载后才绑定，裸 Bootstrap 下拿不到。<br>
 * 需要 Bootstrap 原版注册表，故不写成普通单元测试，手动以 main 运行。
 */
public class ItemGiveArgumentTest {
	public static void main(String[] args) throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
		int failed = 0;
		
		failed += check(ops, "无组件+数量", Items.STONE, 64, DataComponentPatch.EMPTY);
		failed += check(ops, "无组件", Items.DIAMOND, 1, DataComponentPatch.EMPTY);
		
		DataComponentPatch named = DataComponentPatch.builder()
			.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur, \"the\" king"))
			.set(DataComponents.DAMAGE, 5)
			.build();
		failed += check(ops, "自定义名(含引号与逗号)+耐久", Items.DIAMOND_SWORD, 1, named);
		
		ItemContainerContents contents = ItemContainerContents.CODEC.parse(ops, TagParser.create(ops).parseFully(
				"[{slot:0,item:{id:\"minecraft:diamond\",count:5}},{slot:2,item:{id:\"minecraft:golden_apple\",count:2}}]"))
			.getOrThrow();
		DataComponentPatch container = DataComponentPatch.builder().set(DataComponents.CONTAINER, contents).build();
		failed += check(ops, "带容器内容", Items.CHEST, 3, container);
		
		DataComponentPatch removed = DataComponentPatch.builder().remove(DataComponents.MAX_DAMAGE).build();
		failed += check(ops, "被移除的组件", Items.DIAMOND_SWORD, 1, removed);
		
		System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
		if(failed != 0) System.exit(1);
	}
	
	private static int check(RegistryOps<Tag> ops, String name, Item item, int count, DataComponentPatch patch) throws Exception {
		RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		String argument = ItemUtils.toItemArgument(item, count, patch, registries);
		StringBuilder error = new StringBuilder();
		if(argument == null) error.append("序列化为null");
		else {
			String single = ItemUtils.toItemArgument(item, 1, patch, registries);
			try {
				ItemInput input = new ItemParser(registries).parse(new StringReader(single));
				if(input.item().value() != item) error.append("物品不一致；");
				String expected = encode(patch, ops);
				String actual = encode(input.components(), ops);
				if(!expected.equals(actual)) error.append("组件不一致：\n    原始 ").append(expected).append("\n    解析 ").append(actual);
			} catch (Exception e) {
				error.append("解析失败：").append(e).append("\n    参数：").append(single);
			}
			if(count > 1 && !argument.endsWith(" " + count)) error.append("数量没有附加在末尾");
		}
		boolean pass = error.isEmpty();
		System.out.println((pass ? "[OK]   " : "[FAIL] ") + name + " -> " + argument);
		if(!pass) System.out.println("    " + error);
		return pass ? 0 : 1;
	}
	
	private static String encode(DataComponentPatch patch, RegistryOps<Tag> ops) {
		return DataComponentPatch.CODEC.encodeStart(ops, patch).result()
			.map(Tag::toString).orElse("<无法编码>");
	}
}
