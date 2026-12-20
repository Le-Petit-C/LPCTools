package lpctools.lpcfymasaapi.screen;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import fi.dy.masa.malilib.render.GuiContext;
import lpctools.util.RenderUtils;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 方块状态的“选择结果”，三种粒度：方块标签 / 方块 / 具体方块状态。
 *
 * <p>选择器（{@link BlockStateSelectionScreen}）、配置项和图标都直接用这个类型：
 * {@code test(state)} 判断是否命中、{@code forAllStates(...)} 枚举、{@code render(...)} 画图标。
 * 序列化依赖具体是哪种粒度，所以这里用 sealed 接口而不是带一个裸 {@code Predicate} 的 record——
 * 否则没法知道谓词是从标签、方块还是状态来的。</p>
 *
 * <p>文本形式（也是 JSON 里的内容）：</p>
 * <ul>
 *     <li>标签：{@code #minecraft:logs}</li>
 *     <li>方块：{@code minecraft:oak_log}（匹配它的所有状态）</li>
 *     <li>状态：{@code minecraft:oak_log[axis=y]}</li>
 * </ul>
 */
public interface BlockStateSelection extends Predicate<BlockState> {
	/** 画这个选择对应的图标（16×16 图标框的左上角） */
	void render(GuiContext context, int x, int y);

	/**
	 * 遍历这个选择涵盖的所有方块状态。
	 *
	 * <p>做成遍历而不是返回集合，是为了不物化中间结果：标签可以直接顺着标签成员的
	 * {@code getPossibleStates()} 迭代，方块可以只交出自己的状态表。</p>
	 *
	 * <p>注意：标签的成员来自当前世界（取不到时退回 {@link BuiltInRegistries#BLOCK}）。</p>
	 */
	void forAllStates(Consumer<BlockState> consumer);

	/** 按钮上显示的名字；标签没有翻译名，退回 {@code #id} */
	Component name();

	/** 规范文本形式，见类注释 */
	String serializeToString();

	default JsonElement serializeToJson() { return new JsonPrimitive(serializeToString()); }

	/** 图标按钮的悬停文本：名字 + 规范文本 */
	default @Nullable List<String> buildHoverStrings() {
		return List.of(name().getString(), serializeToString());
	}

	static BlockStateSelection ofState(BlockState state) { return new StateSelection(state); }
	static BlockStateSelection ofBlock(Block block) { return new BlockSelection(block); }
	static PropertiedBlockSelection ofPropertiedBlock(Block block, ImmutableMap<Property<?>, Object> requiredProperties) {
		return new PropertiedBlockSelection(block, requiredProperties);
	}
	static BlockStateSelection ofTag(TagKey<Block> tag) { return new TagSelection(tag); }

	/** “空选择”：不匹配任何方块状态。给新增配置当占位值用，避免默认值意外命中方块（比如空气）。 */
	static BlockStateSelection ofNull() { return new NullSelection(); }

	/** 空选择在文本/JSON 里的表示 */
	String NULL_TOKEN = "null";

	/** 解析失败（拼错 id / 属性不存在 / 不是字符串）一律返回 null，方便配置读取时容错 */
	static @Nullable BlockStateSelection deserialize(@Nullable String text) {
		if(text == null) return null;
		String str = text.trim();
		if(str.isEmpty()) return null;
		if(str.equals(NULL_TOKEN)) return ofNull();
		if(str.startsWith("#")) {
			Identifier id = Identifier.tryParse(str.substring(1).trim());
			return id == null ? null : ofTag(TagKey.create(Registries.BLOCK, id));
		}
		int bracket = str.indexOf('[');
		if(bracket < 0) {
			Identifier id = Identifier.tryParse(str);
			if(id == null) return null;
			Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id);
			return block.map(BlockStateSelection::ofBlock).orElse(null);
		}
		// id[prop=value,...]：可能只写了一部分属性（其余不限），也可能写全了（就是一个具体状态）
		if(!str.endsWith("]")) return null;
		Identifier id = Identifier.tryParse(str.substring(0, bracket).trim());
		if(id == null) return null;
		Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
		if(block == null) return null;
		String inner = str.substring(bracket + 1, str.length() - 1).trim();
		if(inner.isEmpty()) return ofBlock(block);
		ImmutableMap.Builder<Property<?>, Object> properties = ImmutableMap.builder();
		for(String pair : inner.split(",")) {
			String trimmed = pair.trim();
			if(trimmed.isEmpty()) continue;
			int equal = trimmed.indexOf('=');
			if(equal <= 0) return null;
			// 不能用 BlockStateParser：它会把没写的属性用默认值补齐，
			// 而我们这里没写的属性应该保持“不限”的语义
			Property<?> property = block.getStateDefinition().getProperty(trimmed.substring(0, equal).trim());
			if(property == null) return null;
			Object value = propertyValue(property, trimmed.substring(equal + 1).trim());
			if(value == null) return null;
			properties.put(property, value);
		}
		// 写全了属性就退化成具体状态；一个状态都不匹配时退化成空选择
		return ofPropertiedBlock(block, properties.build()).trimmed();
	}

	/** 用属性自己的解析器取值，值名对不上时返回 null */
	private static @Nullable Object propertyValue(Property<?> property, String name) {
		return property.getValue(name).orElse(null);
	}

	static @Nullable BlockStateSelection fromJson(@Nullable JsonElement element) {
		if(element == null || !element.isJsonPrimitive()) return null;
		JsonPrimitive primitive = element.getAsJsonPrimitive();
		return primitive.isString() ? deserialize(primitive.getAsString()) : null;
	}

	/** 单个具体状态；比较用引用相等（方块状态是常量对象） */
	record StateSelection(BlockState state) implements BlockStateSelection {
		@Override public boolean test(BlockState s) { return s == state; }
		@Override public void forAllStates(Consumer<BlockState> consumer) { consumer.accept(state); }
		@Override public Component name() { return state.getBlock().getName(); }
		@Override public String serializeToString() { return BlockStateParser.serialize(state); }
		@Override public void render(GuiContext context, int x, int y) { RenderUtils.renderBlockState(context, state, x, y); }
		@Override public List<String> buildHoverStrings() {
			ArrayList<String> res = new ArrayList<>();
			res.add(name().getString());
			String[] splits = serializeToString().split("[\\[,\\]]");
			for (int i = 0, splitsLength = splits.length; i < splitsLength; i++) {
				String str = splits[i];
				if(str.isEmpty()) continue;
				if (i == 0) res.add(str + "[");
				else res.add("    " + str + (i == splits.length - 1 ? "" : ","));
			}
			if(res.size() == 2) res.add(res.removeLast() + "]");
			else res.add("]");
			return res;
		}
	}

	/** 某个方块的所有状态 */
	record BlockSelection(Block block) implements BlockStateSelection {
		@Override public boolean test(BlockState s) { return s.getBlock() == block; }
		@Override public void forAllStates(Consumer<BlockState> consumer) {
			for(BlockState state : block.getStateDefinition().getPossibleStates()) consumer.accept(state);
		}
		@Override public Component name() { return block.getName(); }
		@Override public String serializeToString() { return BuiltInRegistries.BLOCK.getKey(block).toString(); }
		@Override public void render(GuiContext context, int x, int y) { RenderUtils.renderBlockState(context, block.defaultBlockState(), x, y); }
	}

	/** 某个方块标签下的所有状态；图标按当前标签成员轮播，成员变了会自动跟着变 */
	record TagSelection(TagKey<Block> tag) implements BlockStateSelection {
		@Override public boolean test(BlockState s) { return s.is(tag); }
		@Override public void forAllStates(Consumer<BlockState> consumer) { TagStates.forEach(tag, consumer); }
		@Override public Component name() { return Component.literal(serializeToString()); }
		@Override public String serializeToString() { return "#" + tag.location(); }
		@Override public void render(GuiContext context, int x, int y) {
			// 现查而不是构造时快照：配置可能在标题界面就加载，那时标签还没绑定
			List<BlockState> icons = TagStates.iconStates(tag);
			if(icons.isEmpty()) return;
			// 成员多时趋近 250ms（不闪），成员少时略放慢
			int n = icons.size();
			double interval = 250 * (1 + (1 + 3) * 7.0 / (n + 3));
			RenderUtils.renderBlockState(context, icons.get(Math.floorMod(Math.round(System.currentTimeMillis() / interval), n)), x, y);
		}

		@Override public List<String> buildHoverStrings() {
			ArrayList<String> res = new ArrayList<>();
			res.add(Component.translatable("lpcfymasaapi.screen.blockStateSelection.tagIncludes", serializeToString()).getString());
			for(var block : BuiltInRegistries.BLOCK.getTagOrEmpty(tag))
				res.add(block.value().getName().getString());
			return res;
		}
	}

	/**
	 * 某个方块的满足给定条件的状态
	 */
	record PropertiedBlockSelection(Block block, ImmutableMap<Property<?>, Object> requiredProperties, BlockState symbol) implements BlockStateSelection {
		public PropertiedBlockSelection(Block block, ImmutableMap<Property<?>, Object> requiredProperties) {
			this(block, requiredProperties, getSymbol(block, requiredProperties));
		}

		@Override public boolean test(BlockState s) {
			if (s.getBlock() != block) return false;
			for (var entry : requiredProperties.entrySet()) {
				if (!Objects.equals(entry.getValue(), s.getValue(entry.getKey())))
					return false;
			}
			return true;
		}

		@Override public void forAllStates(Consumer<BlockState> consumer) {
			List<Property<?>> properties;
			Collection<Property<?>> collection = symbol.getProperties();
			if(collection instanceof List<Property<?>> list) properties = list;
			else properties = ImmutableList.copyOf(collection);
			forAllStatesRecurse(properties, symbol, 0, consumer);
		}

		@Override public Component name() {
			return block.getName();
		}

		@Override public String serializeToString() {
			// 和悬停文本同源：splitId 的片段直接拼起来（忽略每行的缩进）
			StringBuilder result = new StringBuilder();
			splitId((_, suffix) -> result.append(suffix));
			return result.toString();
		}

		@Override public void render(GuiContext context, int x, int y) { RenderUtils.renderBlockState(context, symbol, x, y); }

		@Override public List<String> buildHoverStrings() {
			ArrayList<String> res = new ArrayList<>();
			res.add(name().getString());
			splitId((prefix, suffix) -> res.add(prefix + suffix));
			return res;
		}

		@Override public boolean equals(Object o) {
			return o instanceof PropertiedBlockSelection other
				&& block == other.block
				&& requiredProperties.equals(other.requiredProperties);
		}

		public BlockStateSelection trimmed() {
			if(requiredProperties.isEmpty()) return BlockStateSelection.ofBlock(block);
			BlockState possible = null;
			for (var state : block.getStateDefinition().getPossibleStates()) {
				if (test(state)) {
					if (possible != null) return this;
					else possible = state;
				}
			}
			if (possible == null) return BlockStateSelection.ofNull();
			else return BlockStateSelection.ofState(possible);
		}

		private void forAllStatesRecurse(List<Property<?>> properties, BlockState state, int depth, Consumer<BlockState> consumer) {
			if(depth == properties.size()) consumer.accept(state);
			else {
				Property<?> property = properties.get(depth);
				if(requiredProperties.containsKey(property)) forAllStatesRecurse(properties, state, depth + 1, consumer);
				else forAllStatesRecurse_setValueLoop(properties, property, state, depth + 1, consumer);
			}
		}

		// 直接循环会报错，<?>泛型无法和<?>泛型匹配。这样子套一层才能不报错。
		private <T extends Comparable<T>> void forAllStatesRecurse_setValueLoop
			(List<Property<?>> properties, Property<T> property, BlockState state, int depthPlus, Consumer<BlockState> consumer) {
			for(var value : property.getPossibleValues()) forAllStatesRecurse(properties, state.setValue(property, value), depthPlus, consumer);
		}

		/**
		 * 依次交给 consumer：方块 id（或 id[）、每条“property=value”（带缩进前缀和逗号）、]
		 * <p>consumer 第一个参数是前导空格，只有“property=value”项目才有</p>
		 */
		private void splitId(BiConsumer<String, String> consumer) {
			String blockId = BuiltInRegistries.BLOCK.getKey(block).toString();
			if(requiredProperties.isEmpty()) {
				consumer.accept("", blockId);
				return;
			}
			consumer.accept("", blockId + "[");
			for (var iterator = requiredProperties.entrySet().iterator(); iterator.hasNext(); ) {
				var entry = iterator.next();
				consumer.accept("    ", entry.getKey().getName() + "=" + valueName(entry.getKey(), entry.getValue())
					+ (iterator.hasNext() ? ",": ""));
			}
			consumer.accept("", "]");
		}

		/**
		 * 属性值的规范名：不能用 toString()，枚举的 toString 可能和属性名不一致
		 */
		@SuppressWarnings({"unchecked", "rawtypes"})
		private static String valueName(Property property, Object value) {
			return property.getName((Comparable) value);
		}

		private static BlockState getSymbol(Block block, ImmutableMap<Property<?>, Object> requiredProperties) {
			BlockState symbol = block.defaultBlockState();
			class Helper {
				static <T extends Comparable<T>> BlockState setProperty(BlockState state, Map.Entry<Property<T>, T> entry) {
					return state.setValue(entry.getKey(), entry.getValue());
				}
			}
			for (var p : requiredProperties.entrySet()) {
				if (!symbol.hasProperty(p.getKey()))
					return Blocks.AIR.defaultBlockState();
				//noinspection unchecked, rawtypes
				symbol = Helper.setProperty(symbol, (Map.Entry) p);
			}
			return symbol;
		}
	}

	/** 空选择：什么都不匹配、也不画图标；序列化成固定的 {@code null} 以便往返 */
	record NullSelection() implements BlockStateSelection {
		@Override public boolean test(BlockState s) { return false; }
		@Override public void forAllStates(Consumer<BlockState> consumer) {}
		@Override public Component name() { return Component.literal(NULL_TOKEN); }
		@Override public String serializeToString() { return NULL_TOKEN; }
		@Override public @Nullable List<String> buildHoverStrings() { return null; }
		@Override public void render(GuiContext context, int x, int y) {}
	}
}

/** 标签成员状态的访问；方块注册表在 STATIC 层，运行时不增删，只有标签成员会随世界/数据包重绑 */
final class TagStates {
	private static final Map<TagKey<Block>, Entry> iconCache = new HashMap<>();

	/** 缓存项记下绑定时的 HolderSet 实例：标签重绑会换新实例，据此判断缓存是否过期 */
	private record Entry(HolderSet.Named<Block> tagSet, List<BlockState> samples) {}

	/** 标签的全部成员状态：不物化，直接遍历给调用方 */
	static void forEach(TagKey<Block> tag, Consumer<BlockState> consumer) {
		BuiltInRegistries.BLOCK.get(tag).ifPresent(tagSet -> {
			for(Holder<Block> holder : tagSet)
				for(BlockState state : holder.value().getStateDefinition().getPossibleStates())
					consumer.accept(state);
		});
	}

	/**
	 * 图标轮播用的成员状态（全部成员，只物化这一次）。
	 *
	 * <p>为此要把标签的每个成员的默认状态存成一个列表：标签成员数量级在几千以内，
	 * 而且按标签绑定缓存，代价可以忽略。</p>
	 */
	static List<BlockState> iconStates(TagKey<Block> tag) {
		HolderSet.Named<Block> tagSet = BuiltInRegistries.BLOCK.get(tag).orElse(null);
		if(tagSet == null) return List.of();
		Entry cached = iconCache.get(tag);
		// 标签重绑会换一个新的 HolderSet.Named，按实例身份比较即可
		if(cached != null && cached.tagSet() == tagSet) return cached.samples();
		List<BlockState> states = allDefaultStates(tagSet);
		iconCache.put(tag, new Entry(tagSet, states));
		return states;
	}

	private static List<BlockState> allDefaultStates(HolderSet.Named<Block> tagSet) {
		ArrayList<BlockState> states = new ArrayList<>();
		for(Holder<Block> holder : tagSet)
			states.add(holder.value().defaultBlockState());
		return List.copyOf(states);
	}
}
