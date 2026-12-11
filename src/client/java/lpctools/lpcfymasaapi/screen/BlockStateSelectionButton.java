package lpctools.lpcfymasaapi.screen;

import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.render.GuiContext;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 一个方块状态图标按钮：图标固定 16×16 居中，按钮本身多大由调用方决定 */
public class BlockStateSelectionButton extends ButtonBase {
	/** 图标边长 */
	public static final int iconSize = 16;

	public BlockStateSelection selection;

	/** 以左上角定位、可自定义尺寸（选择界面里的网格格子） */
	public BlockStateSelectionButton(BlockStateSelection selection, int x, int y, int width, int height, @Nullable List<String> hoverStrings) {
		super(x, y, width, height);
		this.selection = selection;
		// buildHoverStrings 允许返回 null（空选择就没有悬停文本），这里不能直接丢给 setHoverStrings
		if(hoverStrings != null) setHoverStrings(hoverStrings);
	}

	/** 以中心点定位的 16×16 版本（配置行里用） */
	public BlockStateSelectionButton(BlockStateSelection selection, int x, int y, @Nullable List<String> hoverStrings) {
		this(selection, x - iconSize / 2, y - iconSize / 2, iconSize, iconSize, hoverStrings);
	}

	@Override public void render(GuiContext context, int mouseX, int mouseY, boolean selected) {
		super.render(context, mouseX, mouseY, selected);
		hovered = isMouseOver(mouseX, mouseY);
		if(hovered && enabled) context.fill(x, y, x + width, y + height, 0x3fffffff);
		selection.render(context, x + (width - iconSize) / 2, y + (height - iconSize) / 2);
	}

	public void setSelection(BlockStateSelection selection) { this.selection = selection; }
}
