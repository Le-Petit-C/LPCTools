package lpctools.lpcfymasaapi.screen;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
	private int x0, y0, gridWidth, gridHeight;

	/** 一个可点击的条目：画什么、点了做什么（悬停文本由 {@link BlockStateSelection#buildHoverStrings()} 给出） */
	private record Entry(BlockStateSelection shown, Runnable chosen) {}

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
		switch(mode) {
			case TAGS -> {
				for(TagKey<Block> tag : tags) {
					Identifier id = tag.location();
					String display = "#" + id;
					if(!matches(display, id)) continue;
					BlockStateSelection shown = BlockStateSelection.ofTag(tag);
					entries.add(new Entry(shown, () -> choose(shown)));
				}
			}
			case BLOCKS -> {
				for(Block block : blocks) {
					Identifier id = BuiltInRegistries.BLOCK.getKey(block);
					String display = block.getName().getString();
					if(!matches(display, id)) continue;
					BlockStateSelection shown = BlockStateSelection.ofBlock(block);
					boolean singleState = block.getStateDefinition().getPossibleStates().size() == 1;
					entries.add(new Entry(shown, singleState ? () -> choose(shown) : () -> openStates(block)));
				}
			}
			case STATES -> {
				Block owner = stateOwner;
				if(owner == null) return;
				Identifier id = BuiltInRegistries.BLOCK.getKey(owner);
				String display = owner.getName().getString();
				var states = owner.getStateDefinition().getPossibleStates();
				if(matches(display, id)) {
					BlockStateSelection shown = BlockStateSelection.ofBlock(owner);
					entries.add(new Entry(shown, () -> choose(shown)));
				}
				for(BlockState state : states) {
					String stateDisplay = BlockStateParser.serialize(state);
					if(!matches(stateDisplay, id)) continue;
					BlockStateSelection shown = BlockStateSelection.ofState(state);
					entries.add(new Entry(shown, () -> choose(shown)));
				}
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

	private void choose(BlockStateSelection selection) {
		callback.accept(selection);
		closeGui(true);
	}

	private void openStates(Block block) {
		mode = Mode.STATES;
		stateOwner = block;
		searchText = "";
		if(searchBar != null) searchBar.setValue("");
		shift = 0;
		refreshEntries();
		needInitGui = true;
	}

	private void setMode(Mode newMode) {
		mode = newMode;
		stateOwner = null;
		shift = 0;
		refreshEntries();
		needInitGui = true;
	}

	@Override public void initGui() {
		super.initGui();
		// 格子步长是 w/h，但每格按钮实际只有 w-2 / h-2 宽高，
		// 所以整块的真实跨度是 w*width-2 / h*height-2，按这个居中才不会偏半格
		gridWidth = w * width - 2;
		gridHeight = h * height - 2;
		y0 = (getScreenHeight() - gridHeight) / 2;
		x0 = (getScreenWidth() - gridWidth) / 2;
		int topY = y0 - 4 - 15;
		if(searchBar == null) searchBar = new GuiTextFieldGeneric(0, 0, gridWidth, 15, getFont());
		searchBar.setPosition(x0, topY);
		addTextField(searchBar, textField -> {
			if (textField != null)
				searchText = textField.getValue();
			shift = 0;
			refreshEntries();
			needInitGui = true;
			return true;
		});

		// 模式切换：标签 / 方块（+ 状态层里的返回）
		int buttonX = x0;
		int buttonY = topY - modeButtonHeight - 4;
		if(!tags.isEmpty()) {
			var tagButton = addButton(new ButtonGeneric(buttonX, buttonY, modeButtonWidth, modeButtonHeight, "标签"),
				(_, _) -> setMode(Mode.TAGS));
			if(mode == Mode.TAGS) tagButton.setEnabled(false);
			buttonX += modeButtonWidth + 2;
		}
		var blockButton = addButton(new ButtonGeneric(buttonX, buttonY, modeButtonWidth, modeButtonHeight, "方块"),
			(_, _) -> setMode(Mode.BLOCKS));
		if(mode == Mode.BLOCKS || mode == Mode.STATES) blockButton.setEnabled(false);
		if(mode == Mode.STATES) {
			addButton(new ButtonGeneric(buttonX + modeButtonWidth + 2, buttonY, modeButtonWidth, modeButtonHeight, "返回"),
				(_, _) -> setMode(Mode.BLOCKS));
		}

		// 条目网格
		int y = y0;
		break1:
		for(int a = 0; a < height; ++a) {
			int x = x0;
			for(int b = 0; b < width; ++b) {
				int index = (a + shift) * width + b;
				if(index >= entries.size()) break break1;
				Entry entry = entries.get(index);
				addButton(new BlockStateSelectionButton(entry.shown(), x, y, w - 2, h - 2, entry.shown().buildHoverStrings()),
					(_, _) -> entry.chosen().run());
				x += w;
			}
			y += h;
		}
	}

	@Override public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		int lastShift = shift;
		shift -= (int) Math.signum(verticalAmount);
		int maxShift = ((entries.size() + width - 1) / width) - height;
		if(shift > maxShift) shift = maxShift;
		if(shift < 0) shift = 0;
		if(shift != lastShift) needInitGui = true;
		return true;
	}

	@Override public void extractRenderState(@NonNull GuiGraphicsExtractor drawContext, int mouseX, int mouseY, float partialTicks) {
		if(needInitGui) {
			initGui();
			needInitGui = false;
		}
		Screen parent = getParent();
		if(parent != null) parent.extractRenderState(drawContext, 0, 0, partialTicks);
		super.extractRenderState(drawContext, mouseX, mouseY, partialTicks);
	}

	@Override public boolean isPauseScreen() {
		var parent = getParent();
		if(parent != null) return parent.isPauseScreen();
		else return super.isPauseScreen();
	}
}
