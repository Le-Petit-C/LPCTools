package lpctools.tools.biomeBorder;

import lpctools.lpcfymasaapi.configButtons.transferredConfigs.IntegerConfig;
import lpctools.tools.ToolUtils;
import lpctools.tools.ToolWithRunnerConfig;

import static lpctools.lpcfymasaapi.LPCConfigStatics.addIntegerConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.listStack;

public class BiomeBorder {
	public static final ToolWithRunnerConfig<BiomeBorderRenderer> BBConfig
		= ToolUtils.configBuilder("BB")
		.withToolRunner(BiomeBorderRenderer::new)
		.build();
	static { listStack.push(BBConfig); }
	// TODO 群系自定义颜色
	public static final IntegerConfig renderChunkVerticalRadius = addIntegerConfig("renderChunkVerticalRadius", 4, 0, 16);
	public static final IntegerConfig renderChunkHorizontalRadius = addIntegerConfig("renderChunkHorizontalRadius", 8, 0, 64);
	public static final IntegerConfig recalculateVerticalMovement = addIntegerConfig("recalculateVerticalMovement", 2, 0, 64);
	static { listStack.pop(); }
}
