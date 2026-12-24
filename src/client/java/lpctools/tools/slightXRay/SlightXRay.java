package lpctools.tools.slightXRay;

import java.awt.Color;

import org.apache.commons.lang3.mutable.MutableInt;

import com.mojang.blaze3d.platform.NativeImage;

import fi.dy.masa.malilib.util.data.Color4f;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import static lpctools.lpcfymasaapi.LPCConfigStatics.addBooleanConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.addColorConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.addConfigEx;
import static lpctools.lpcfymasaapi.LPCConfigStatics.addConfigListOptionListConfigEx;
import static lpctools.lpcfymasaapi.LPCConfigStatics.addDoubleConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.addIntegerConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.addRangeLimitConfig;
import static lpctools.lpcfymasaapi.LPCConfigStatics.listStack;
import lpctools.lpcfymasaapi.configButtons.derivedConfigs.ConfigListOptionListConfigEx;
import lpctools.lpcfymasaapi.configButtons.derivedConfigs.RangeLimitConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.BooleanConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.ColorConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.DoubleConfig;
import lpctools.lpcfymasaapi.configButtons.transferredConfigs.IntegerConfig;
import lpctools.lpcfymasaapi.interfaces.ILPCConfigList;
import lpctools.lpcfymasaapi.screen.BlockStateSelection;
import lpctools.mixin.client.accessors.SpriteContentsAccessor;
import lpctools.tools.ToolUtils;
import lpctools.tools.ToolWithRunnerConfig;
import static lpctools.tools.slightXRay.SlightXRayData.XRayBlocks;
import static lpctools.tools.slightXRay.SlightXRayData.defaultXRaySelections;
import static lpctools.tools.slightXRay.SlightXRayData.recordedXRayBlocks;
import lpctools.util.DataUtils;
import lpctools.util.MathUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.level.block.state.BlockState;

// TODO
//  bug:开着SlightXRay同时渲染范围限制有效，此时进入世界时会有一些期望的范围外的方块被标注
//  暂时不知道如何修复
public class SlightXRay{
    public static final ToolWithRunnerConfig<SlightXRayRunner> SXConfig = ToolUtils.configBuilder("SX").withToolRunner(SlightXRayRunner::new).build();
    static {listStack.push(SXConfig);}
    public static final ColoredBlockStateListConfig XRayBlocksConfig = addConfigEx(l->new ColoredBlockStateListConfig(l, "XRayBlocks"));
    public static final ConfigListOptionListConfigEx<DefaultColorMethod> defaultColorMethod = addConfigListOptionListConfigEx("defaultColorMethod", XRayBlocksConfig::updateDefaultColor);
    public static final ILPCConfigList byTextureColor = defaultColorMethod.addList("byTextureColor", new DefaultColorMethod() {
        @Override public int getStateColor(BlockState state) { return getColorByTextureColor(state); }
        @Override public int getSelectionColor(BlockStateSelection selection) { return getColorByTextureColor(selection); }
    });
    public static final IntegerConfig defaultAlpha = addIntegerConfig(byTextureColor, "defaultAlpha", 127, 0, 255, XRayBlocksConfig::updateDefaultColor);
    public static final DoubleConfig saturationDelta = addDoubleConfig(byTextureColor, "saturationDelta", 1, -5, 5, XRayBlocksConfig::updateDefaultColor);
    public static final DoubleConfig brightnessDelta = addDoubleConfig(byTextureColor, "brightnessDelta", 1, -5, 5, XRayBlocksConfig::updateDefaultColor);
    public static final ILPCConfigList byDefaultColor = defaultColorMethod.addList("byDefaultColor", new DefaultColorMethod() {
        @Override public int getStateColor(BlockState state) { return getColorByDefaultColor(); }
        @Override public int getSelectionColor(BlockStateSelection selection) { return getColorByDefaultColor(); }
    });
    public static final ColorConfig defaultColor = addColorConfig(byDefaultColor, "defaultColor", new Color4f(0.5f, 0.5f, 1.0f, 0.5f), XRayBlocksConfig::updateDefaultColor);
    public static final BooleanConfig useCullFace = addBooleanConfig("useCullFace", true, SXConfig.runnerApplyCallback(SlightXRayRunner::updateUseCullFace));
    public static final BooleanConfig fluidsAsOccluder = addBooleanConfig("fluidsAsOccluder", false, SXConfig.runnerApplyCallback(SlightXRayRunner::resetData));
    public static final RangeLimitConfig displayRange = addRangeLimitConfig();
    static {displayRange.setValueChangeCallback(SXConfig.runnerApplyCallback(SlightXRayRunner::updateRangeLimit));}
    static {listStack.pop();}
    static {
        defaultXRaySelections.forEach(selection->XRayBlocksConfig.allocateAndAddConfig().setSelection(selection));
        XRayBlocksConfig.setCurrentAsDefault(false);
    }

    public interface DefaultColorMethod {
        int getStateColor(BlockState state);
        int getSelectionColor(BlockStateSelection selection);
    }
    
    private static boolean needRefreshXRayBlocks = true;
    
    public static void markNeedRefreshXRayBlocks(){ needRefreshXRayBlocks = true; }

    private static int getColorByTextureColor(BlockState state) {
        int alphaMask = defaultAlpha.getAsInt() << 24;
        try{ // TODO: 延迟获取颜色（应该等到材质包加载完成之后。。。），否则会引发一大堆NullPointerException
            BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
            float r = 0, g = 0, b = 0;
            float t = 0;
            TextureAtlasSprite particleSprite = model.particleMaterial().sprite();
            for(NativeImage image : ((SpriteContentsAccessor)particleSprite.contents()).getByMipLevel()){
                for(int color : image.getPixels()){
                    float k = (color >>> 24) / 255.0f;
                    r += (color & 0xff) * k;
                    g += ((color >>> 8) & 0xff) * k;
                    b += ((color >>> 16) & 0xff) * k;
                    t += k;
                }
            }

            if(t == 0) return alphaMask;
            int ri = Math.round(r / t);
            int gi = Math.round(g / t);
            int bi = Math.round(b / t);
            float[] hsb = Color.RGBtoHSB(ri, gi, bi, new float[3]);
            hsb[1] = (float) Math.tanh(MathUtils.atanh(hsb[1] * 2 - 1) + saturationDelta.getAsDouble()) * 0.5f + 0.5f;
            hsb[2] = (float) Math.tanh(MathUtils.atanh(hsb[2] * 2 - 1) + brightnessDelta.getAsDouble()) * 0.5f + 0.5f;
            return (Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0x00ffffff) | alphaMask;
        }
        catch (Exception e){return alphaMask;}
    }
    
    private static int getColorByTextureColor(BlockStateSelection block) {
        int alphaMask = defaultAlpha.getAsInt() << 24;
        try{ // TODO: 延迟获取颜色（应该等到材质包加载完成之后。。。），否则会引发一大堆NullPointerException
            BlockStateModelSet modelSet = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
            float[] colorVal = new float[4];
            block.forAllStates(state -> {
                BlockStateModel model = modelSet.get(state);
                TextureAtlasSprite particleSprite = model.particleMaterial().sprite();
                for(NativeImage image : ((SpriteContentsAccessor)particleSprite.contents()).getByMipLevel()){
                    for(int color : image.getPixels()){
                        float k = (color >>> 24) / 255.0f;
                        colorVal[0] += (color & 0xff) * k;
                        colorVal[1] += ((color >>> 8) & 0xff) * k;
                        colorVal[2] += ((color >>> 16) & 0xff) * k;
                        colorVal[3] += k;
                    }
                }
            });

            if(colorVal[3] == 0) return alphaMask;
            int ri = Math.round(colorVal[0] / colorVal[3]);
            int gi = Math.round(colorVal[1] / colorVal[3]);
            int bi = Math.round(colorVal[2] / colorVal[3]);
            float[] hsb = Color.RGBtoHSB(ri, gi, bi, new float[3]);
            hsb[1] = (float) Math.tanh(MathUtils.atanh(hsb[1] * 2 - 1) + saturationDelta.getAsDouble()) * 0.5f + 0.5f;
            hsb[2] = (float) Math.tanh(MathUtils.atanh(hsb[2] * 2 - 1) + brightnessDelta.getAsDouble()) * 0.5f + 0.5f;
            return (Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0x00ffffff) | alphaMask;
        }
        catch (Exception e){return alphaMask;}
    }
    private static int getColorByDefaultColor(){return DataUtils.swapRedBlue(defaultColor.getIntegerValue());}

    public static void tryRefreshXRayBlocks(){
        if(!needRefreshXRayBlocks) return;
        needRefreshXRayBlocks = false;
        Object2IntOpenHashMap<BlockState> newStates = new Object2IntOpenHashMap<>();
        XRayBlocksConfig.iterateConfigs().forEach(c->{
            var selection = c.getSelection();
            selection.forAllStates(state -> newStates.put(state, DataUtils.swapRedBlue(c.getStateColor(state).getIntValue())));
        });
        if(XRayBlocks.keySet().equals(newStates.keySet())) {
            for(var state : newStates.object2IntEntrySet())
                XRayBlocks.get(state.getKey()).setValue(state.getIntValue());
            SXConfig.applyToRunnerIfPresent(SlightXRayRunner::refreshColor);
        }
        else {
            XRayBlocks.clear();
            for(var entry : newStates.object2IntEntrySet())
                XRayBlocks.put(entry.getKey(), new MutableInt(entry.getIntValue()));
            recordedXRayBlocks = null;
            SXConfig.applyToRunnerIfPresent(SlightXRayRunner::resetData);
        }
    }
}
