package lpctools.tools.slightXRay;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.systems.RenderSystem;
import lpctools.lpcfymasaapi.screen.BlockStateSelection;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.mutable.MutableInt;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;

public class SlightXRayData {
    public static final @NotNull HashMap<BlockState, MutableInt> XRayBlocks;
    static @Nullable ImmutableMap<BlockState, MutableInt> recordedXRayBlocks;
    
    static ImmutableMap<BlockState, MutableInt> getRecordedXRayBlocks() {
        RenderSystem.assertOnRenderThread();
        if(recordedXRayBlocks == null) recordedXRayBlocks = ImmutableMap.copyOf(XRayBlocks);
        return recordedXRayBlocks;
    }

    public static final @NotNull ImmutableList<BlockStateSelection> defaultXRaySelections = ImmutableList.of(
        BlockStateSelection.ofBlock(Blocks.DIAMOND_ORE), BlockStateSelection.ofBlock(Blocks.DEEPSLATE_DIAMOND_ORE),
        BlockStateSelection.ofBlock(Blocks.DEEPSLATE_COAL_ORE), BlockStateSelection.ofBlock(Blocks.EMERALD_ORE), BlockStateSelection.ofBlock(Blocks.DEEPSLATE_EMERALD_ORE),
        BlockStateSelection.ofBlock(Blocks.OBSIDIAN), BlockStateSelection.ofBlock(Blocks.CRYING_OBSIDIAN), BlockStateSelection.ofBlock(Blocks.ENDER_CHEST), BlockStateSelection.ofBlock(Blocks.REINFORCED_DEEPSLATE),
        BlockStateSelection.ofBlock(Blocks.BUDDING_AMETHYST), BlockStateSelection.ofBlock(Blocks.CALCITE),
        BlockStateSelection.ofBlock(Blocks.ANCIENT_DEBRIS)
    );
    static {
        XRayBlocks = new HashMap<>();
        for(BlockStateSelection selection : defaultXRaySelections)
            selection.forAllStates(state -> XRayBlocks.put(state, new MutableInt(0)));
        recordedXRayBlocks = null;
    }
}
