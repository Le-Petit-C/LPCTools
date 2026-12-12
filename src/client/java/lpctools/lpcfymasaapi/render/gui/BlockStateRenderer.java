package lpctools.lpcfymasaapi.render.gui;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import lpctools.util.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.joml.Quaternionf;
import org.jspecify.annotations.NonNull;

import static lpctools.util.RenderUtils.*;

public class BlockStateRenderer {
	public static BlockStateRenderer instance = new BlockStateRenderer();

	/** 每个图标都被当成"世界原点上的一个方块"，这个假世界里只有这一格有东西 */
	private static final BlockPos ICON_POS = BlockPos.ZERO;
	/** GUI 里没有 biome，水的着色用默认水色；流体的贴图是灰度的，不染就是白的 */
	private static final int DEFAULT_WATER_COLOR = 0xFF3F76E4;

	public void renderBlockState(GuiGraphicsExtractor renderContext, BlockState state, int x, int y, int w, int h) {
		TextureUV uv = getBlockStateTextureUV(state);
		renderContext.blit(textureAtlasView, RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST),
			x, y, x + w, y + h, uv.u0, uv.u1, uv.v0, uv.v1);
	}

	private static final int timeOutLimit = 1000;
	private final PoseStack poseStack = new PoseStack();
	private final Projection projection = new Projection();
	private final ProjectionMatrixBuffer projectionMatrixBuffer = new ProjectionMatrixBuffer("LPCTools block icons");
	private final BlockModelRenderState renderState = new BlockModelRenderState();
	private final BlockModelResolver blockModelResolver = new BlockModelResolver(Minecraft.getInstance().getModelManager());
	private final Object2ObjectLinkedOpenHashMap<BlockState, TextureUV> textureMap = new Object2ObjectLinkedOpenHashMap<>();

	private int size = 0, scale = 1, used = 0;
	private GpuTexture textureAtlas = null;
	private GpuTexture depthTexture = null;
	private GpuTextureView textureAtlasView = null;
	private GpuTextureView depthTextureView = null;

	private BlockStateRenderer() {}

	private static final class TextureUV {
		final float u0, u1, v0, v1;
		final int cellX, cellY;     // 新增
		long lastUsed;

		private TextureUV(float u0, float u1, float v0, float v1, int cellX, int cellY) {
			this.u0 = u0;
			this.u1 = u1;
			this.v0 = v0;
			this.v1 = v1;
			this.cellX = cellX;
			this.cellY = cellY;
		}

		private void setUsed() { lastUsed = System.currentTimeMillis(); }
	}

	private TextureUV getBlockStateTextureUV(BlockState state) {
		Minecraft mc = Minecraft.getInstance();
		int scale = mc.getWindow().calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode());
		if(scale != this.scale) {
			this.scale = scale;
			size = 0;
			recreateTexture();
		}
		TextureUV res = textureMap.getAndMoveToLast(state);
		if(res == null) {
			res = getEmptyUV();
			bakeBlockStateTexture(res, state);
			textureMap.put(state, res);
		}
		res.setUsed();
		return res;
	}

	private TextureUV getEmptyUV() {
		var firstEntry = textureMap.firstEntry();
		if(firstEntry != null && System.currentTimeMillis() - firstEntry.getValue().lastUsed > timeOutLimit)
			return textureMap.remove(firstEntry.getKey());
		else if(used < size * size) {
			float side = 1.0f / size;
			int i = used++;
			int cellX = i % size, cellY = i / size;
			float u = cellX * side;
			float v0 = 1.0F - cellY * side;   // 上边（v=1 是 GL 顶部）
			float v1 = v0 - side;             // 下边
			return new TextureUV(u, u + side, v0, v1, cellX, cellY);
		}
		else {
			size = Math.max(size * 2, 4);
			recreateTexture();
			return getEmptyUV();
		}
	}

	private void recreateTexture() {
		textureMap.clear();
		used = 0;
		var _textureAtlasView = textureAtlasView;
		var _textureAtlas = textureAtlas;
		var _depthTextureView = depthTextureView;
		var _depthTexture = depthTexture;
		Minecraft.getInstance().schedule(()->{
			RenderUtils.closeQuiet(_textureAtlasView);
			RenderUtils.closeQuiet(_textureAtlas);
			RenderUtils.closeQuiet(_depthTextureView);
			RenderUtils.closeQuiet(_depthTexture);
		});
		int px = size * SLOT_PX * scale;
		GpuDevice device = RenderSystem.getDevice();
		textureAtlas = px == 0 ? null : device.createTexture("LPCTools BlockState Texture Atlas",
			GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
			TextureFormat.RGBA8, px, px, 1, 1);
		textureAtlasView = textureAtlas == null ? null : device.createTextureView(textureAtlas);
		depthTexture = px == 0 ? null : device.createTexture(() -> "LPCTools block icons depth", 9, TextureFormat.DEPTH32, px, px, 1, 1);
		depthTextureView = depthTexture == null ? null : device.createTextureView(depthTexture);
		// 26.1.2 的深度清屏值是 1.0（标准深度，近平面为 0），不是 26.2+ 的 0.0
		if(px != 0) device.createCommandEncoder().clearColorAndDepthTextures(textureAtlas, GuiRenderer.CLEAR_COLOR, depthTexture, 1.0);
	}

	private void bakeBlockStateTexture(TextureUV uv, BlockState state) {
		final int slotPx = SLOT_PX * scale;
		final int texSize = size * slotPx;
		final int left = uv.cellX * slotPx;
		final int top  = uv.cellY * slotPx;
		// GL 的 y 是从下往上数的，清屏/scissor 都要用这个坐标
		final int gpuY = texSize - (top + slotPx);

		// 1) 方块模型（内部已 clear()；自发光方块的 blockLightCoords 也在这里记下）
		blockModelResolver.update(renderState, state, BlockDisplayContext.create());
		// 水/岩浆这种方块模型是空的，但流体非空；水浸方块（楼梯/台阶/海带……）两者都有，必须都画
		FluidState fluid = state.getFluidState();
		// 注意：即使两边都空（空气、屏障、结构空位）也不能提前 return。下面那次子矩形清屏是把
		// 这一格旧像素擦掉的唯一手段——LRU 回收来的格子还留着上一个方块的图，跳过就会串图。

		// 2) 26.1.2 没有"带 RenderArea + clear 的 RenderPass"，只能先用 encoder 把这一格清干净
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
			textureAtlas, GuiRenderer.CLEAR_COLOR, depthTexture, 1.0, left, gpuY, slotPx, slotPx);

		// 3) 摆位，并把渲染输出重定向到图集的这一格（26.2 的"渲染到纹理"走 RenderSystem 的 override）
		poseStack.pushPose();
		poseStack.translate(left + slotPx / 2.0F, top + slotPx / 2.0F, 0.0F);
		float pScale = 0.625f * slotPx;
		poseStack.scale(pScale, -pScale, pScale);
		Quaternionf rotation = new Quaternionf().rotationXYZ((float) Math.toRadians(30), (float) Math.toRadians(225), 0);
		poseStack.mulPose(rotation);
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		RenderSystem.outputColorTextureOverride = textureAtlasView;
		RenderSystem.outputDepthTextureOverride = depthTextureView;
		projection.setupOrtho(-1000.0F, 1000.0F, texSize, texSize, true);
		RenderSystem.setProjectionMatrix(projectionMatrixBuffer.getBuffer(projection), ProjectionType.ORTHOGRAPHIC);
		RenderSystem.enableScissorForRenderTypeDraws(left, gpuY, slotPx, slotPx);
		Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.ITEMS_3D);
		// 26.1.2 的 feature 管道没有独立的 SubmitNodeStorage：节点要提交给 dispatcher 自己的那个，
		// 再由无参的 renderAllFeatures() 一次性画出来
		var dispatcher = Minecraft.getInstance().gameRenderer.getFeatureRenderDispatcher();
		SubmitNodeCollector collector = dispatcher.getSubmitNodeStorage();
		renderState.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		if(!fluid.isEmpty()) submitFluid(poseStack, collector, state, fluid);

		// 4) 26.1.2 的 renderAllFeatures 是实例方法且无参，渲染目标由上面的 override 决定
		dispatcher.renderAllFeatures();
		Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
		RenderSystem.disableScissorForRenderTypeDraws();
		RenderSystem.outputColorTextureOverride = null;
		RenderSystem.outputDepthTextureOverride = null;
		poseStack.popPose();
	}

	/**
	 * 把流体几何塞进同一个 submit 缓冲区。走的是 vanilla 自己铺流体面的那套：
	 * {@link FluidRenderer#tesselate} 会按"方块本体的遮挡形状"决定哪些面要画，
	 * 所以水浸方块只会剩下该露水的那部分。
	 * <p>
	 * 26.2 的 {@link FluidRenderer.Output} 只要求提供一个按 {@link ChunkSectionLayer} 取
	 * {@link VertexConsumer} 的工厂，顶点由 FluidRenderer 自己铺（局部 0..1 坐标、直接写进
	 * buffer、不带 pose），所以这里套一层把 pose 乘进去的装饰器。
	 */
	private void submitFluid(PoseStack poseStack, SubmitNodeCollector collector, BlockState state, FluidState fluid) {
		FluidStateModelSet fluidModels = Minecraft.getInstance().getModelManager().getFluidStateModelSet();
		FluidModel model = fluidModels.get(fluid);
		// 一个流体只会在一个 layer 里出四边形（水 = translucent，岩浆 = solid），整块用一个 RenderType 就够
		RenderType renderType = model.layer() == ChunkSectionLayer.TRANSLUCENT
			? Sheets.translucentBlockItemSheet() : Sheets.cutoutBlockItemSheet();
		BlockAndTintGetter iconLevel = new IconLevel(state, fluid);
		FluidRenderer fluidRenderer = new FluidRenderer(fluidModels);
		// 注意：submitCustomGeometry 只是记下 pose 快照 + 这个 lambda，等 renderAllFeatures 时才铺顶点。
		// 所以 lambda 里不能读任何"下一次 bake 会被改掉"的字段；state / fluid / iconLevel 都是按值捕获的。
		collector.submitCustomGeometry(poseStack, renderType, (pose, buffer) ->
			fluidRenderer.tesselate(iconLevel, ICON_POS, _ -> new PosedVertexConsumer(buffer, pose), state, fluid));
	}

	/**
	 * 给 FluidRenderer 用的 {@link VertexConsumer} 装饰器。
	 * 26.2 的 FluidRenderer 走的是
	 * {@code addVertex(x, y, z, color, u, v, overlay, light, nx, ny, nz)} 这个默认实现，
	 * 它内部的 {@code this.addVertex(x, y, z)} / {@code this.setXxx(...)} 都会落到这个包装上，
	 * 因此这里只要把位置和法线乘上 pose 再转发即可。
	 */
	private record PosedVertexConsumer(VertexConsumer delegate, PoseStack.Pose pose) implements VertexConsumer {
		@Override public @NonNull VertexConsumer addVertex(float x, float y, float z) {
			delegate.addVertex(pose, x, y, z);   // 默认实现会先把 pose 乘进去再转发
			return this;
		}
		@Override public @NonNull VertexConsumer setColor(int r, int g, int b, int a) { delegate.setColor(r, g, b, a); return this; }
		@Override public @NonNull VertexConsumer setColor(int color) { delegate.setColor(color); return this; }
		@Override public @NonNull VertexConsumer setUv(float u, float v) { delegate.setUv(u, v); return this; }
		@Override public @NonNull VertexConsumer setUv1(int u, int v) { delegate.setUv1(u, v); return this; }
		@Override public @NonNull VertexConsumer setUv2(int u, int v) { delegate.setUv2(u, v); return this; }
		@Override public @NonNull VertexConsumer setNormal(float x, float y, float z) { delegate.setNormal(pose, x, y, z); return this; }
		@Override public @NonNull VertexConsumer setLineWidth(float width) { delegate.setLineWidth(width); return this; }
	}

	/**
	 * 渲染单个图标用的"假世界"：只有 {@link #ICON_POS} 那一格有方块和流体，四周全是空气。
	 * 邻居是空气，所以孤立水源会自然形成 8/9 高的液面和四个侧面（和游戏里单个水方块一致）。
	 */
	private record IconLevel(BlockState state, FluidState fluid) implements BlockAndTintGetter {
		@Override public @NonNull BlockState getBlockState(@NonNull BlockPos pos) {
			return ICON_POS.equals(pos) ? state : Blocks.AIR.defaultBlockState();
		}
		@Override public @NonNull FluidState getFluidState(@NonNull BlockPos pos) {
			return ICON_POS.equals(pos) ? fluid : Fluids.EMPTY.defaultFluidState();
		}
		@Override public BlockEntity getBlockEntity(@NonNull BlockPos pos) { return null; }
		@Override public @NonNull CardinalLighting cardinalLighting() { return CardinalLighting.DEFAULT; }
		@Override public @NonNull LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }
		/**
		 * EMPTY 的光照引擎返回 0，不覆写的话流体（以及流体面上的明暗）会全黑
		 */
		@Override public int getBrightness(@NonNull LightLayer layer, @NonNull BlockPos pos) { return 15; }
		/**
		 * 流体的 tint 走 BiomeColors.getAverageWaterColor -> 这里；返回 -1 会得到白色（= 没染色）的水
		 */
		@Override public int getBlockTint(@NonNull BlockPos pos, @NonNull ColorResolver resolver)
		{ return resolver == BiomeColors.WATER_COLOR_RESOLVER ? DEFAULT_WATER_COLOR : -1; }
		@Override public int getHeight() { return 384; }
		@Override public int getMinY() { return -64; }
	}
}
