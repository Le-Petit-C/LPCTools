package lpctools.tools.fakeFill;

import lpctools.lpcfymasaapi.configButtons.transferredConfigs.BooleanConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.BlockConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.EntityTypeListConfig;
import lpctools.tools.ToolUtils;
import lpctools.tools.ToolWithRunnerConfig;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static lpctools.lpcfymasaapi.LPCConfigStatics.*;

/**
 * 客户端假空气填充。
 * <p>
 * 服务端反矿透有时会把地下的方块发成空气，或者故意用大片空气干扰矿透。
 * 这些空气连通块通常完全被固体方块包住，客户端却仍会为它们周围的方块生成大量不可见的面。
 * 这个工具在客户端找出完全封闭的非固体连通块，并把它们填成完整固体方块，
 * 从而让 section 重建时把这些不可见的面剔除掉；方块实体位置会保留为连通格。
 * <p>
 * 实体眼部、方块更新和跨区块边界会重新打开对应的隐藏区域，避免把真实实体或变化埋进 filler。
 * 默认只有生物实体会触发暴露，且 {@link #noExposeEntityList} 中的实体类型不会触发暴露。
 */
public class FakeFill {
    public static final ToolWithRunnerConfig<FakeFillRunner> FFConfig =
        ToolUtils.configBuilder("FF").withToolRunner(FakeFillRunner::new).build();
    static {listStack.push(FFConfig);}

    public static final BlockConfig fillerBlock = addConfig(
        new BlockConfig(FFConfig, "fillerBlock", Blocks.STONE, FakeFill::onFillerChanged));
    public static final BooleanConfig exposeOnlyLivingEntities = addBooleanConfig("exposeOnlyLivingEntities", true);
    public static final EntityTypeListConfig noExposeEntityList = addConfig(
        new EntityTypeListConfig(FFConfig, "noExposeEntityList", List.of(EntityTypes.VEX), null));

    static {listStack.pop();}

    static boolean invalidFillerWarned = false;

    private static void onFillerChanged() {
        invalidFillerWarned = false;
    }
}
