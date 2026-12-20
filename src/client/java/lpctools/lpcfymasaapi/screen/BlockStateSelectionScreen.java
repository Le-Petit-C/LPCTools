package lpctools.lpcfymasaapi.screen;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.Property;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 方块状态选择界面：可以在「方块标签 / 方块 / 具体方块状态」三种粒度里选，
 * 选完通过 {@link BlockStateSelection} 返回（可直接序列化）。
 *
 * <p>三种粒度的导航：默认列出所有方块；点一个多状态方块进入它的状态列表（第一项是“全部状态”），
 * 标签则单独一层。标签随数据包加载，没进世界时整个标签层不可用。</p>
 */
public class BlockStateSelectionScreen extends GuiBase {
	// width/height 分别指代选择窗口中可选条目的列数和行数（与 ChooseItemScreen 一致）
	public final int width, height;
	public static final int w = 22, h = 22;
	private static final int modeButtonWidth = 48, modeButtonHeight = 16;

	private final List<Block> blocks;
	private final List<TagKey<Block>> tags;
	private final Consumer<BlockStateSelection> callback;
	private final ArrayList<Entry> entries = new ArrayList<>();

	private enum Mode { TAGS, BLOCKS, STATES }
	private Mode mode = Mode.BLOCKS;
	private @Nullable Block stateOwner;
	private String searchText = "";
	private int shift = 0;
	private boolean needInitGui = true;
	private @Nullable GuiTextFieldGeneric searchBar;
	// 布局结果，供背景板使用（initGui 里算）
	private int x0, y0;
	private @NotNull ImmutableMap<Property<?>, Object> selectedProperties = ImmutableMap.of();
	private @NotNull ImmutableList<ImmutablePair<Property<?>, ImmutableList<BlockStateSelection.PropertiedBlockSelection>>>
		stateSelections = ImmutableList.of();

	private ImmutableMap<Property<?>, Object> modifiedPropertyMap(Block owner, BiFunction<Property<?>, @Nullable Object, @Nullable Object> modifier) {
		var builder = ImmutableMap.<Property<?>, Object>builder();
		// 保持 property 的原版顺序
		for(var property : owner.getStateDefinition().getProperties()) {
			var oldVal = selectedProperties.getOrDefault(property, null);
			var newVal = modifier.apply(property, oldVal);
			if(newVal != null) builder.put(property, newVal);
		}
		return builder.build();
	}

	/** 一个可点击的条目：画什么、点了做什么（悬停文本由 {@link BlockStateSelection#buildHoverStrings()} 给出） */
	private record Entry(BlockStateSelection shown, BooleanSupplier chosen) {}

	public BlockStateSelectionScreen(@Nullable Screen parent, List<Block> blocks, @Nullable List<TagKey<Block>> tags,
	                                 int width, int height, Consumer<BlockStateSelection> callback) {
		this.blocks = List.copyOf(blocks);
		this.tags = tags == null ? List.of() : List.copyOf(tags);
		this.width = width;
		this.height = height;
		this.callback = callback;
		setParent(parent);
		refreshEntries();
	}

	public static BlockStateSelectionScreen ofBlocks(@Nullable Screen parent, List<Block> blocks, int width, int height,
	                                                 Consumer<BlockStateSelection> callback) {
		return new BlockStateSelectionScreen(parent, blocks, List.of(), width, height, callback);
	}

	public static BlockStateSelectionScreen ofAllBlocks(@Nullable Screen parent, int width, int height,
	                                                    Consumer<BlockStateSelection> callback) {
		return new BlockStateSelectionScreen(parent, allBlocks(), gatherTags(), width, height, callback);
	}

	public static BlockStateSelectionScreen ofAllBlocks(int width, int height, Consumer<BlockStateSelection> callback) {
		return ofAllBlocks(Minecraft.getInstance().gui.screen(), width, height, callback);
	}

	private static List<Block> allBlocks() {
		ArrayList<Block> list = new ArrayList<>();
		BuiltInRegistries.BLOCK.stream()
			.filter(block -> block != Blocks.AIR)
			.sorted(Comparator.comparing(block -> BuiltInRegistries.BLOCK.getKey(block).toString()))
			.forEach(list::add);
		return list;
	}

	private static List<TagKey<Block>> gatherTags() {
		return BuiltInRegistries.BLOCK.listTags()
			.map(HolderSet.Named::key)
			.sorted(Comparator.comparing(tag -> tag.location().toString()))
			.toList();
	}

	private void refreshEntries() {
		entries.clear();
		stateSelections = ImmutableList.of();
		switch(mode) {
			case TAGS -> {
				for(TagKey<Block> tag : tags) {
					Identifier id = tag.location();
					String display = "#" + id;
					if (matches(display, id)) {
						BlockStateSelection shown = BlockStateSelection.ofTag(tag);
						entries.add(new Entry(shown, () -> choose(shown)));
					}
				}
			}
			case BLOCKS -> {
				for(Block block : blocks) {
					Identifier id = BuiltInRegistries.BLOCK.getKey(block);
					String display = block.getName().getString();
					if (matches(display, id)) {
						BlockStateSelection shown = BlockStateSelection.ofBlock(block);
						boolean singleState = block.getStateDefinition().getPossibleStates().size() == 1;
						entries.add(new Entry(shown, singleState ? () -> choose(shown) : () -> openStates(block)));
					}
				}
			}
			case STATES -> {
				Block owner = stateOwner;
				if(owner == null) return;
				var builder = ImmutableList.<ImmutablePair<Property<?>, ImmutableList<BlockStateSelection.PropertiedBlockSelection>>>builder();
				for(var property : owner.getStateDefinition().getProperties()) {
					var listBuilder = ImmutableList.<BlockStateSelection.PropertiedBlockSelection>builder();
					listBuilder.add(BlockStateSelection.ofPropertiedBlock(owner, modifiedPropertyMap(owner, (p, o) -> p == property ? null : o)));
					for(var v : property.getPossibleValues())
						listBuilder.add(BlockStateSelection.ofPropertiedBlock(owner, modifiedPropertyMap(owner, (p, o) -> p == property ? v : o)));
					builder.add(ImmutablePair.of(property, listBuilder.build()));
				}
				stateSelections = builder.build();
			}
		}
	}

	private boolean matches(String display, Identifier id) {
		if(searchText.isEmpty()) return true;
		if(display.contains(searchText)) return true;
		Identifier testId = Identifier.tryParse(searchText);
		return testId != null
			&& id.getNamespace().contains(testId.getNamespace())
			&& id.getPath().contains(testId.getPath());
	}

	private boolean choose(BlockStateSelection selection) {
		callback.accept(selection);
		closeGui(true);
		return true;
	}

	private boolean openStates(Block block) {
		mode = Mode.STATES;
		stateOwner = block;
		shift = 0;
		refreshEntries();
		needInitGui = true;
		return true;
	}

	private boolean setMode(Mode newMode) {
		mode = newMode;
		stateOwner = null;
		shift = 0;
		refreshEntries();
		needInitGui = true;
		return true;
	}

	@Override public void initGui() {
		boolean isSearchBarFocused = searchBar != null && searchBar.isFocused();
		super.initGui();
		int _width = width;
		if(mode == Mode.STATES) {
			for(var p : stateSelections)
				_width = Math.max(_width, p.right.size());
		}
		int gridWidth = w * _width - 2;
		int gridHeight = h * height - 2;
		y0 = (getScreenHeight() - gridHeight) / 2;
		x0 = (getScreenWidth() - gridWidth) / 2;
		int topY = y0 - 4 - 15;
		if(mode != Mode.STATES) {
			if(searchBar == null) searchBar = new GuiTextFieldGeneric(0, 0, gridWidth, 15, getFont());
			searchBar.setPosition(x0, topY);
			searchBar.setFocused(isSearchBarFocused);
			addTextField(searchBar, textField -> {
				if (textField != null)
					searchText = textField.getValue();
				shift = 0;
				refreshEntries();
				needInitGui = true;
				return true;
			});
		}

		// 模式切换：标签 / 方块（+ 状态层里的返回）
		int buttonX = x0;
		int buttonY = topY - modeButtonHeight - 4;
		var blockButton = addButton(new ButtonGeneric(buttonX, buttonY, modeButtonWidth, modeButtonHeight, Component.translatable("lpcfymasaapi.screen.blockStateSelection.blocks").getString()),
			(_, _) -> setMode(Mode.BLOCKS));
		var tagButton = addButton(new ButtonGeneric(buttonX += modeButtonWidth + 2, buttonY, modeButtonWidth, modeButtonHeight, Component.translatable("lpcfymasaapi.screen.blockStateSelection.tags").getString()),
			(_, _) -> setMode(Mode.TAGS));
		if(mode == Mode.BLOCKS || mode == Mode.STATES) blockButton.setEnabled(false);
		if(mode == Mode.STATES) {
			addButton(new ButtonGeneric(buttonX += modeButtonWidth + 2, buttonY, modeButtonWidth, modeButtonHeight, Component.translatable("lpcfymasaapi.screen.blockStateSelection.back").getString()),
				(_, _) -> setMode(Mode.BLOCKS));
			addButton(new ButtonGeneric(buttonX + modeButtonWidth + 2, buttonY, modeButtonWidth, modeButtonHeight, Component.translatable("lpcfymasaapi.screen.blockStateSelection.confirm").getString()),
				(_, _) -> choose(BlockStateSelection.ofPropertiedBlock(stateOwner, selectedProperties).trimmed()));
		}
		if(mode == Mode.TAGS) {
			tagButton.setEnabled(false);
			String barStr = searchBar.getValue();
			String tagStr = barStr.startsWith("#") ? barStr.substring(1) : barStr;
			if(!tagStr.isEmpty()) {
				Identifier id = Identifier.tryParse(tagStr.trim());
				if(id != null) {
					addButton(new ButtonGeneric(buttonX + modeButtonWidth + 2, buttonY, modeButtonWidth, modeButtonHeight, Component.translatable("lpcfymasaapi.screen.blockStateSelection.confirm").getString()),
						(_, _) -> choose(BlockStateSelection.ofTag(TagKey.create(Registries.BLOCK, id))));
				}
			}
		}

		// 条目网格
		int y = y0;
		if(mode != Mode.STATES) {
			break1:
			for(int a = 0; a < height; ++a) {
				int x = x0;
				for(int b = 0; b < width; ++b) {
					int index = (a + shift) * width + b;
					if(index >= entries.size()) break break1;
					Entry entry = entries.get(index);
					addButton(new BlockStateSelectionButton(entry.shown(), x, y, w - 2, h - 2, entry.shown().buildHoverStrings()),
						(_, _) -> entry.chosen().getAsBoolean());
					x += w;
				}
				y += h;
			}
		}
		else {
			for(int a = 0, aMax = Math.min(height, stateSelections.size() - shift); a < aMax; ++a) {
				int x = x0;
				for(var selection : stateSelections.get(a).right) {
					addButton(new BlockStateSelectionButton(selection, x, y, w - 2, h - 2, selection.buildHoverStrings()), (_, _) -> {
						selectedProperties = selection.requiredProperties();
						refreshEntries();
						needInitGui = true;
						return true;
					});
					x += w;
				}
				y += h;
			}
		}
	}

	@Override public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		int lastShift = shift;
		shift -= (int) Math.signum(verticalAmount);
		int maxShift;
		if(mode != Mode.STATES) maxShift = ((entries.size() + width - 1) / width) - height;
		else maxShift = stateSelections.size() - height;
		if(shift > maxShift) shift = maxShift;
		if(shift < 0) shift = 0;
		if(shift != lastShift) needInitGui = true;
		return true;
	}

	@Override public void extractRenderState(@NonNull GuiGraphicsExtractor drawContext) {
		if(needInitGui) {
			initGui();
			needInitGui = false;
		}
		Screen parent = getParent();
		if(parent != null) drawContext.extractWithoutMouse(()->parent.extractRenderState(drawContext));
		super.extractRenderState(drawContext);
		int y = y0;
		for(int i = 0, iMax = Math.min(height, stateSelections.size() - shift); i < iMax; ++i) {
			int x = x0;
			var property = stateSelections.get(i).left;
			Object val = selectedProperties.getOrDefault(property, null);
			for(var selection : stateSelections.get(i).right) {
				if(Objects.equals(selection.requiredProperties().get(property), val)) {
					int H = h - 2, W = w - 2;
					drawContext.fill(x, y, x + W, y + 1, 0xffffffff);
					drawContext.fill(x, y + H - 1, x + W, y + H, 0xffffffff);
					drawContext.fill(x, y + 1, x + 1, y + H - 1, 0xffffffff);
					drawContext.fill(x + W - 1, y + 1, x + W, y + H - 1, 0xffffffff);
				}
				x += w;
			}
			y += h;
		}
	}

	@Override public boolean isPauseScreen() {
		var parent = getParent();
		if(parent != null) return parent.isPauseScreen();
		else return super.isPauseScreen();
	}
}
