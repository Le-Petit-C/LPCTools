package lpctools.tools.breakRestriction;

import lpctools.lpcfymasaapi.configButtons.derivedConfigs.ConfigListOptionListConfigEx;
import lpctools.lpcfymasaapi.configButtons.derivedConfigs.RangeLimitConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.BlockStateSelectionListConfig;
import lpctools.lpcfymasaapi.configButtons.uniqueConfigs.BooleanHotkeyThirdListConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigList;
import lpctools.tools.ToolUtils;
import lpctools.util.javaex.ToBooleanFunction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import static lpctools.lpcfymasaapi.LPCConfigStatics.*;
import static lpctools.tools.breakRestriction.BreakRestrictionData.*;

public class BreakRestriction {
    public static final BooleanHotkeyThirdListConfig BRConfig = ToolUtils.configBuilder("BR").build();
    static {listStack.push(BRConfig);}
    public static final RangeLimitConfig rangeLimit = addConfig(new RangeLimitConfig(BRConfig, "BR"){
        @Override public @NotNull String getFullNameTranslationKey() {
            return getFullPath() + ".name";
        }
        @Override public @NotNull String getFullCommentTranslationKey() {
            return getFullPath()  + ".comment";
        }
    });
    static {rangeLimit.setValueChangeCallback(() -> shapeList = rangeLimit.buildShapeList());}
    public static final ConfigListOptionListConfigEx<ToBooleanFunction<BlockState>> blockTestMethod = addConfigListOptionListConfigEx("blockTestMethod");
    @SuppressWarnings("unused")
    public static final ILPCConfigList blockTestMethod_none = blockTestMethod.addList("none", state->true);
    public static final ILPCConfigList blockTestMethod_whitelist = blockTestMethod.addList("whitelist", BreakRestriction::blockTestByWhitelist);
    public static final BlockStateSelectionListConfig blockTestWhiteList = blockTestMethod_whitelist.addConfig(new BlockStateSelectionListConfig(blockTestMethod_whitelist, "whitelist", defaultBlockWhitelist));
    public static final ILPCConfigList blockTestMethod_blacklist = blockTestMethod.addList("blacklist", BreakRestriction::blockTestByBlacklist);
    public static final BlockStateSelectionListConfig blockTestBlackList = blockTestMethod_blacklist.addConfig(new BlockStateSelectionListConfig(blockTestMethod_blacklist, "blacklist", defaultBlockBlacklist));
    static {listStack.pop();}
    
    private static boolean blockTestByWhitelist(BlockState state){ return blockTestWhiteList.contains(state); }
    private static boolean blockTestByBlacklist(BlockState state){ return !blockTestBlackList.contains(state); }
}
