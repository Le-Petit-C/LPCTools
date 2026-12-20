package lpctools.tools.breakRestriction;

import com.google.common.collect.ImmutableList;
import lpctools.compact.derived.ShapeList;
import lpctools.lpcfymasaapi.screen.BlockStateSelection;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.NotNull;

public class BreakRestrictionData {
    public static @NotNull ShapeList shapeList = BreakRestriction.rangeLimit.buildShapeList();
    public static final ImmutableList<BlockStateSelection> defaultBlockWhitelist;
    public static final ImmutableList<BlockStateSelection> defaultBlockBlacklist;
    static{
        defaultBlockWhitelist = ImmutableList.of(
            BlockStateSelection.ofBlock(Blocks.AMETHYST_BLOCK),
            BlockStateSelection.ofBlock(Blocks.SMALL_AMETHYST_BUD),
            BlockStateSelection.ofBlock(Blocks.MEDIUM_AMETHYST_BUD),
            BlockStateSelection.ofBlock(Blocks.LARGE_AMETHYST_BUD),
            BlockStateSelection.ofBlock(Blocks.AMETHYST_CLUSTER),
            BlockStateSelection.ofBlock(Blocks.CALCITE)
        );
        defaultBlockBlacklist = ImmutableList.of(
            BlockStateSelection.ofBlock(Blocks.BUDDING_AMETHYST)
        );
    }
}
